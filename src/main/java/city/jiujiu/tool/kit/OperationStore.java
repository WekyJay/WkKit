package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.mysql.MySQLManager;
import cn.wekyjay.www.wkkit.tool.Druid;
import java.sql.*;
import java.util.*;

/** Durable operation envelope: crash/unknown delivery is held for review, never replayed. */
public final class OperationStore {
    public record Prepared(String receipt,PlayerSnapshot.State state,String uuid,String ip,String requestedKit) {}
    public static final class PendingOperation extends SQLException {
        private PendingOperation() { super("该玩家已有未决礼包操作"); }
    }
    private final String prefix;
    @FunctionalInterface public interface Connections {Connection open() throws SQLException;}
    private final Connections connections;
    public OperationStore(String prefix) {this(prefix,() -> {if(!MySQLManager.get().isReady()) throw new SQLException("礼包数据库未就绪");return Druid.getConnection();});}
    public OperationStore(String prefix,Connections connections) {
        this.connections=connections;
        if(!prefix.matches("[a-zA-Z0-9_]{0,40}")) throw new IllegalArgumentException("非法数据库表前缀");
        this.prefix=prefix;
    }
    public String prefix() { return prefix; }
    public Connection connection() throws SQLException {return connections.open();}
    public void initialize() throws SQLException {
        try(Connection c=connection(); Statement s=c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS "+prefix+"tool_operations (player VARCHAR(50) PRIMARY KEY, receipt VARCHAR(36) NOT NULL, status VARCHAR(20) NOT NULL, started BIGINT NOT NULL, operation VARCHAR(120) NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS "+prefix+"claim_audit (receipt VARCHAR(36) NOT NULL, kit VARCHAR(128) NOT NULL, uuid VARCHAR(36) NOT NULL, player VARCHAR(50) NOT NULL, ip VARCHAR(64) NOT NULL, created BIGINT NOT NULL, status VARCHAR(20) NOT NULL, PRIMARY KEY(receipt,kit))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS "+prefix+"tool_known_players (name VARCHAR(50) PRIMARY KEY)");
            if(c.getMetaData().getDatabaseProductName().toLowerCase(java.util.Locale.ROOT).contains("sqlite")) s.executeUpdate("CREATE INDEX IF NOT EXISTS "+prefix+"known_nocase ON "+prefix+"tool_known_players(name COLLATE NOCASE)");
        }
    }
    public Prepared prepare(String player,String operation) throws SQLException {
        return prepare(player,operation,"", "unknown");
    }
    public Prepared prepare(String player,String operation,String uuid,String ip) throws SQLException {
        String requested=operation.startsWith("claim:") ? operation.substring(6) : "";
        var requestedDefinition=requested.isEmpty() ? null : cn.wekyjay.www.wkkit.kit.Kit.getKit(requested);
        if(requestedDefinition==null||!requestedDefinition.auditIp()) requested="";
        String receipt=UUID.randomUUID().toString();
        try(Connection c=connection()) {
            String database=c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT);
            boolean sqlite=database.contains("sqlite");
            c.setAutoCommit(false);
            try {
                String insert="INSERT INTO "+prefix+"tool_operations (player,receipt,status,started,operation) VALUES (?,?,'prepared',?,?)";
                try(PreparedStatement p=c.prepareStatement(insert+(sqlite ? " ON CONFLICT(player) DO NOTHING" : ""))) {
                    p.setString(1,player); p.setString(2,receipt); p.setLong(3,System.currentTimeMillis()); p.setString(4,operation.substring(0,Math.min(120,operation.length())));
                    int inserted;
                    try { inserted=p.executeUpdate(); }
                    catch(SQLException e) {
                        // The operations table has only one unique key: player.
                        if(database.equals("mysql")&&e.getErrorCode()==1062&&"23000".equals(e.getSQLState())) throw new PendingOperation();
                        throw e;
                    }
                    if(sqlite&&inserted==0) throw new PendingOperation();
                    if(inserted!=1) throw new SQLException("未能写入礼包操作凭据");
                }
                var state=read(c,player);
                if(!uuid.isEmpty()) {
                    try(var p=c.prepareStatement("SELECT DISTINCT kit FROM "+prefix+"claim_audit WHERE uuid=? AND status IN ('claimed','attempt','review')")) {
                        p.setString(1,uuid);p.setMaxRows(4096);
                        try(var r=p.executeQuery()) {while(r.next()) {
                            String key=r.getString(1);var definition=cn.wekyjay.www.wkkit.kit.Kit.getKit(key);
                            if(definition!=null&&definition.auditIp()&&Integer.valueOf(1).equals(definition.getTimes())) state.claims.put(key,new PlayerSnapshot.Claim("false",0));
                        }}
                    }
                }
                if(!requested.isEmpty()) update(c,"INSERT INTO "+prefix+"claim_audit(receipt,kit,uuid,player,ip,created,status) VALUES(?,?,?,?,?,?,'attempt')",receipt,requested,uuid,player,ip,System.currentTimeMillis());
                c.commit(); return new Prepared(receipt,state,uuid,ip,requested);
            } catch(Exception e) { c.rollback(); throw e; }
        }
    }
    public PlayerSnapshot.State read(String player) throws SQLException { try(Connection c=connection()) { return read(c,player); } }
    private PlayerSnapshot.State read(Connection c,String player) throws SQLException {
        var state=new PlayerSnapshot.State(player);
                    try(PreparedStatement p=c.prepareStatement("SELECT kitname,data,time FROM "+prefix+"player WHERE player=?")) {
                        p.setString(1,player); p.setMaxRows(4097);
                        try(ResultSet r=p.executeQuery()) { while(r.next()) { if(state.claims.size()>=4096) throw new SQLException("玩家礼包记录超过4096条，拒绝加载"); state.claims.put(r.getString(1),new PlayerSnapshot.Claim(r.getString(2),r.getInt(3))); } }
                    }
                    try(PreparedStatement p=c.prepareStatement("SELECT kitname,num FROM "+prefix+"maildata WHERE player=?")) {
                        p.setString(1,player); p.setMaxRows(4097);
                        try(ResultSet r=p.executeQuery()) { while(r.next()) { if(state.mail.size()>=4096) throw new SQLException("玩家邮箱种类超过4096条，拒绝加载"); state.mail.put(r.getString(1),r.getInt(2)); } }
                    }
        state.originalMail.putAll(state.mail);return state;
    }
    public void finish(Prepared op,PlayerSnapshot.Changes changes,boolean success) throws Exception {
        if(!op.state().player.equals(changes.player())) throw new SQLException("凭据与玩家不一致");
        try(Connection c=connection()) {
            c.setAutoCommit(false);
            try {
                int claimed=update(c,"UPDATE "+prefix+"tool_operations SET status='finishing' WHERE player=? AND receipt=? AND status='prepared'",changes.player(),op.receipt());
                if(claimed!=1) { c.rollback(); return; }
                {
                    for(var entry:changes.claims().entrySet()) {
                        String k=entry.getKey(); var value=entry.getValue();
                        if(value==null) { update(c,"DELETE FROM "+prefix+"player WHERE player=? AND kitname=?",changes.player(),k); continue; }
                        int n=update(c,"UPDATE "+prefix+"player SET data=?,time=? WHERE player=? AND kitname=?",value.data(),value.times(),changes.player(),k);
                        if(n==0) update(c,"INSERT INTO "+prefix+"player (player,kitname,data,time) VALUES (?,?,?,?)",changes.player(),k,value.data(),value.times());
                    }
                    for(var entry:changes.mail().entrySet()) {
                        String k=entry.getKey(); int value=entry.getValue();
                        if(value==0) continue;
                        if(value>60000 || value< -60000) throw new SQLException("邮箱增量超出范围");
                        int n=update(c,"UPDATE "+prefix+"maildata SET num=num+? WHERE player=? AND kitname=? AND num+?>=0 AND num+?<=60000",value,changes.player(),k,value,value);
                        if(n==0) {
                            if(value<0) throw new SQLException("邮箱余量不足，保留未决凭据");
                            update(c,"INSERT INTO "+prefix+"maildata (player,kitname,num) VALUES (?,?,?)",changes.player(),k,value);
                        }
                        update(c,"DELETE FROM "+prefix+"maildata WHERE player=? AND kitname=? AND num=0",changes.player(),k);
                    }
                }
                if(!op.requestedKit().isEmpty()) update(c,"UPDATE "+prefix+"claim_audit SET status=? WHERE receipt=? AND kit=?",success ? "rejected" : "review",op.receipt(),op.requestedKit());
                for(var e:changes.claims().entrySet()) {
                    var definition=cn.wekyjay.www.wkkit.kit.Kit.getKit(e.getKey());
                    if(definition==null||!definition.auditIp()||e.getValue()==null) continue;
                    // Only a depleted one-time kit marks this UUID claimed. No automatic IP ban.
                    if(e.getValue().times()!=0) continue;
                    String status=success ? "claimed" : "review";
                    int changed=update(c,"UPDATE "+prefix+"claim_audit SET status=? WHERE receipt=? AND kit=?",status,op.receipt(),e.getKey());
                    if(changed==0) update(c,"INSERT INTO "+prefix+"claim_audit(receipt,kit,uuid,player,ip,created,status) VALUES(?,?,?,?,?,?,?)",op.receipt(),e.getKey(),op.uuid(),changes.player(),op.ip(),System.currentTimeMillis(),status);
                }
                if(success) update(c,"DELETE FROM "+prefix+"tool_operations WHERE player=? AND receipt=?",changes.player(),op.receipt());
                else update(c,"UPDATE "+prefix+"tool_operations SET status='review' WHERE player=? AND receipt=?",changes.player(),op.receipt());
                c.commit();
            } catch(Exception e) { c.rollback(); throw e; }
        }
    }
    /** One transaction for the deadline, player allowance and UUID eligibility. */
    public java.time.Instant reopenCompensation(java.time.Instant expected, java.time.Instant now) throws Exception {
        String id = Compensation.ID;
        var end = now.plus(java.time.Duration.ofDays(3));
        try (Connection c = connection()) {
            c.setAutoCommit(false);
            try {
                String previous;
                try (var query = c.prepareStatement("SELECT config FROM " + prefix + "kit WHERE kitname=?")) {
                    query.setString(1, id);
                    try (var rows = query.executeQuery()) {
                        if (!rows.next()) throw new SQLException("补偿礼包不存在");
                        previous = rows.getString(1);
                    }
                }
                var yaml = new org.bukkit.configuration.file.YamlConfiguration();
                yaml.loadFromString(previous);
                var section = yaml.getConfigurationSection(id);
                if (section == null || !section.getBoolean("AuditIP") || section.getInt("Times") != 1
                        || section.getBoolean("NoRefreshFirst")
                        || !expected.equals(ClaimWindow.parse(section.getString("ClaimUntil")))) {
                    throw new SQLException("补偿定义已变化，请重新核对");
                }
                section.set("ClaimUntil", end.toString());
                int written = update(c, "UPDATE " + prefix + "kit SET config=? WHERE kitname=? AND config=?",
                        yaml.saveToString(), id, previous);
                if (written != 1) throw new SQLException("补偿已被其他管理员更新");
                update(c, "UPDATE " + prefix + "player SET data='true', time=1 WHERE kitname=?", id);
                // Keep attempts and disputed receipts blocking. Historical successes remain auditable.
                update(c, "UPDATE " + prefix + "claim_audit SET status='previous_claim' WHERE kit=? AND status='claimed'", id);
                c.commit();
                return end;
            } catch (Exception error) {
                c.rollback();
                throw error;
            }
        }
    }

    private static int update(Connection c,String sql,Object...args) throws SQLException {
        try(PreparedStatement p=c.prepareStatement(sql)) { for(int i=0;i<args.length;i++) p.setObject(i+1,args[i]); return p.executeUpdate(); }
    }
    public boolean resolve(String player,String receipt) throws SQLException {
        try(Connection c=connection()) {return update(c,"DELETE FROM "+prefix+"tool_operations WHERE player=? AND receipt=?",player,receipt)==1;}
    }
    public List<String> pending() throws SQLException {
        List<String> result=new ArrayList<>();
        try(Connection c=connection(); Statement s=c.createStatement()) {
            s.setMaxRows(100);
            try(ResultSet r=s.executeQuery("SELECT player,receipt,status,operation FROM "+prefix+"tool_operations ORDER BY started")) { while(r.next()) result.add(r.getString(1)+" | "+r.getString(2)+" | "+r.getString(3)+" | "+r.getString(4)); }
        }
        return result;
    }
}
