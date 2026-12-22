package city.jiujiu.tool.kit;
import java.sql.*;
import java.util.*;
/** SQL side effects shared by admin compensation and CDK redemption. Caller owns the transaction. */
public final class MailTransactions {
    private MailTransactions() {}
    /** Expected business rejection; SQL/storage failures must still reach the error log. */
    public static final class RedemptionRejected extends SQLException {
        public RedemptionRejected(String message) { super(message); }
    }
    public static void add(Connection c,String prefix,boolean sqlite,String player,String kit,int amount) throws SQLException {
        if(amount<1 || amount>60000) throw new SQLException("邮箱数量越界");
        String sql="INSERT INTO "+prefix+"maildata(player,kitname,num) VALUES (?,?,?) "+(sqlite ? "ON CONFLICT(player,kitname) DO UPDATE SET num=CASE WHEN num+excluded.num<=60000 THEN num+excluded.num ELSE NULL END" : "ON DUPLICATE KEY UPDATE num=CASE WHEN num+VALUES(num)<=60000 THEN num+VALUES(num) ELSE NULL END");
        try(PreparedStatement p=c.prepareStatement(sql)) {p.setString(1,player);p.setString(2,kit);p.setInt(3,amount);p.executeUpdate();}
    }
    public static void redeem(Connection c,String prefix,boolean sqlite,String code,String player,Set<String> registered) throws SQLException {
        String kits;
        try(PreparedStatement p=c.prepareStatement("SELECT kits FROM "+prefix+"cdk WHERE cdk=? AND status='Available'"+(sqlite ? "" : " FOR UPDATE"))) {
            p.setString(1,code);try(ResultSet r=p.executeQuery()) {if(!r.next()) throw new RedemptionRejected("兑换码不存在或已使用，请核对后再试。");kits=r.getString(1);}
        }
        var selected=Arrays.asList(kits.split(","));if(!registered.containsAll(selected)) throw new RedemptionRejected("礼包暂不可用，兑换码未核销，请联系管理员。");
        try(PreparedStatement p=c.prepareStatement("UPDATE "+prefix+"cdk SET status=? WHERE cdk=? AND status='Available'")) {p.setString(1,player);p.setString(2,code);if(p.executeUpdate()!=1) throw new RedemptionRejected("兑换码已被使用，请勿重复兑换。");}
        for(String kit:selected) add(c,prefix,sqlite,player,kit,1);
    }
}
