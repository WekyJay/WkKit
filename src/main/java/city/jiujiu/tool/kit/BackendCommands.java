package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.config.*;
import cn.wekyjay.www.wkkit.kit.*;
import cn.wekyjay.www.wkkit.command.KitGive;
import cn.wekyjay.www.wkkit.mysql.MySQLManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** IO-heavy commands never run their storage work on a tick thread. */
public final class BackendCommands {
    private static final SecureRandom RANDOM=new SecureRandom();
    private final WkKit plugin;
    private final OperationStore store;
    private final Set<UUID> cdkPending=ConcurrentHashMap.newKeySet();
    private volatile List<String> knownPreview=List.of();
    public BackendCommands(WkKit plugin,OperationStore store) { this.plugin=plugin; this.store=store; }
    public void tell(CommandSender sender,String text) {
        if(sender instanceof Player player) TaskScheduler.player(player,() -> player.sendMessage(text),1);
        else TaskScheduler.runTask(() -> {sender.sendMessage(text);plugin.getLogger().info(org.bukkit.ChatColor.stripColor(text));});
    }
    private boolean async(CommandSender sender,Checked action) {
        try { TaskScheduler.runTaskAsynchronously(() -> { try { action.run(); } catch(MailTransactions.RedemptionRejected e) { tell(sender,"§e"+e.getMessage()); } catch(Exception e) { tell(sender,"§c操作未完成：请检查参数、容量和后台日志。"); plugin.getLogger().log(java.util.logging.Level.WARNING,"礼包后台操作未完成",e); } }); return true; }
        catch(RuntimeException e) { tell(sender,"§e礼包队列已满，请稍后重试。"); return false; }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
    public void registerKnown(String name) throws SQLException {
        if(name==null || !name.matches("[a-zA-Z0-9_]{1,32}")) return;
        try(Connection c=store.connection()) {
            String sql=MySQLManager.get().isReady() && !MySQLManager.get().isSQLite()
                ? "INSERT IGNORE INTO "+store.prefix()+"tool_known_players(name) VALUES (?)"
                : "INSERT OR IGNORE INTO "+store.prefix()+"tool_known_players(name) VALUES (?)";
            execute(c,sql,name);
        }
    }
    public void initializeKnown() throws SQLException {
        // One startup scan of offline identity metadata; never retain OfflinePlayer instances.
        try(Connection c=store.connection();PreparedStatement q=c.prepareStatement((MySQLManager.get().isSQLite() ? "INSERT OR IGNORE" : "INSERT IGNORE")+" INTO "+store.prefix()+"tool_known_players(name) VALUES (?)")) {
            c.setAutoCommit(false);int n=0;
            for(var player:Bukkit.getOfflinePlayers()) {String name=player.getName();if(name==null || !name.matches("[a-zA-Z0-9_]{1,32}")) continue;q.setString(1,name);q.addBatch();if(++n%256==0) q.executeBatch();}
            q.executeBatch();c.commit();
        }
        try(Connection c=store.connection(); Statement s=c.createStatement()) {
            List<String> names=new ArrayList<>(); s.setMaxRows(512);
            try(ResultSet r=s.executeQuery("SELECT name FROM "+store.prefix()+"tool_known_players ORDER BY name")) { while(r.next()) names.add(r.getString(1)); }
            knownPreview=List.copyOf(names);
        }
    }
    public List<String> knownPreview() { return knownPreview; }
    public boolean handle(CommandSender sender,String[] a) {
        if(a.length==0) return false;
        String sub=a[0].toLowerCase(Locale.ROOT);
        if(sub.equals("cdk")) { cdk(sender,a); return true; }
        if(!Set.of("send","give","pending","diagnostics","reload","transfer","group","delete","savecache","resolve").contains(sub)) return false;
        if(!sender.isOp()) { tell(sender,"§c仅管理员可使用此命令。"); return true; }
        try {
            switch(sub) {
                case "send" -> {
                    if(a.length<3) throw new IllegalArgumentException("用法：/kit send <礼包ID> <玩家|@All|@Online|@Me> [数量]");
                    if(Kit.getKit(a[1])==null) throw new IllegalArgumentException("礼包不存在");
                    send(sender,List.of(a[1]),a[2],a.length>3 ? number(a[3],1,10000) : 1);
                }
                case "give" -> {
                    if(a.length<3) throw new IllegalArgumentException("用法：/kit give <礼包ID> <玩家|@Me> [1|2|3|4]");
                    Kit kit=Kit.getKit(a[1]); if(kit==null) throw new IllegalArgumentException("礼包不存在");
                    String target=a[2].equalsIgnoreCase("@Me") ? sender.getName() : a[2];
                    String mode=a.length>3 ? Integer.toString(number(a[3],1,4)) : "1";
                    Player player=Bukkit.getPlayerExact(target);
                    if(player==null) send(sender,List.of(a[1]),target,1);
                    else TaskScheduler.player(player,() -> plugin.forPlayer(player,"admin-give:"+kit.getKitname(),() -> new KitGive().ExcutionMode(sender,player,kit,mode)),1);
                }
                case "resolve" -> {
                    if(a.length!=4 || !a[3].equalsIgnoreCase("confirmed")) throw new IllegalArgumentException("先核对背包、命令与经济结果，再 /kit resolve <玩家> <凭据UUID> confirmed；只解除锁，不补发");
                    if(plugin.operations().pendingCount()!=0) throw new IllegalArgumentException("仍有操作执行中，请稍后核查");
                    async(sender,() -> tell(sender,store.resolve(a[1],a[2]) ? "§a已解除该凭据锁；未重发任何奖励。" : "§e凭据不存在或玩家不匹配。"));
                }
                case "pending" -> async(sender,() -> {
                    var rows=store.pending(); tell(sender,"§e未决凭据（最多显示100条）："+rows.size()); for(String row:rows) tell(sender,"§7"+row);
                });
                case "diagnostics" -> {
                    tell(sender,"§a礼包IO排队="+TaskScheduler.queued()+"，玩家处理中="+plugin.operations().pendingCount()+"；展示缓存上限512人，日志队列上限2048条。");
                    if(a.length>1 && a[1].equalsIgnoreCase("deep")) {
                        int items=0;
                        for(Kit kit:List.copyOf(Kit.getKits())) {
                            var testSnapshots=new PlayerSnapshot();var testState=new PlayerSnapshot.State("__diagnostics__");testSnapshots.install(testState);
                            testSnapshots.setKitData(testState.player,kit.getKitname(),"true");
                            if(!Objects.equals(testSnapshots.getKitTime(testState.player,kit.getKitname()),kit.getTimes())) throw new IllegalStateException("菜单首次初始化次数错误："+kit.getKitname());
                            testSnapshots.setKitTime(testState.player,kit.getKitname(),0);testSnapshots.setKitData(testState.player,kit.getKitname(),"true");
                            if(testSnapshots.getKitTime(testState.player,kit.getKitname())!=0) throw new IllegalStateException("刷新时间覆盖已用完次数");testSnapshots.clear();
                            var wrapper=kit.getKitItem();if(!kit.getKitname().equals(cn.wekyjay.www.wkkit.tool.ItemEditer.getWkKitTagValue(wrapper))) throw new IllegalStateException("实体礼包标签错误");
                            var editor = new cn.wekyjay.www.wkkit.edit.EditKit();
                            var page = editor.editKit(kit.getKitname());
                            editor.editKitItem(kit.getKitname());
                            if (Compensation.ID.equals(kit.getKitname())) {
                                var button = page.getItem(40);
                                if (button == null || button.getType() != org.bukkit.Material.CLOCK
                                        || !Compensation.ID.equals(cn.wekyjay.www.wkkit.tool.ItemEditer.getWkKitTagValue(page.getItem(1)))) {
                                    throw new IllegalStateException("补偿重领按钮或礼包绑定错误");
                                }
                                tell(sender, "§a补偿重领按钮已核对，当前截止（北京时间）" + Compensation.format(kit.claimUntil()));
                            }
                            for(var item:kit.getItemStacks()) {if(item==null || item.getType().isAir()) throw new IllegalStateException("礼包含无效物品："+kit.getKitname());var copy=org.bukkit.inventory.ItemStack.deserializeBytes(item.serializeAsBytes());if(!copy.equals(item)) throw new IllegalStateException("物品元数据序列化不一致");items++;}
                            tell(sender,"§7检查 "+kit.getKitname()+"："+Arrays.stream(kit.getItemStacks()).map(i -> i.getType()+"x"+i.getAmount()).toList());
                        }
                        tell(sender,"§a深度文件/API检查通过："+Kit.getKits().size()+" 个礼包，"+items+" 项物品，实体标签与两种编辑页面可构建。");
                    }
                }
                case "reload" -> maintenance(sender,() -> {ConfigManager.reloadPlugin();tell(sender,"§a礼包已重载；更改存储连接需要完整重启。");});
                case "savecache" -> async(sender,() -> {cn.wekyjay.www.wkkit.tool.KitCache.getCache().saveCache();tell(sender,"§a领取日志已保存。");});
                case "delete" -> {
                    if(a.length<2) throw new IllegalArgumentException("/kit delete <礼包ID>");
                    maintenance(sender,() -> {Kit kit=Kit.getKit(a[1]);if(kit==null) throw new IllegalArgumentException("礼包不存在");
                        String file=ConfigManager.getKitconfig().getContainsFilename(a[1]);ConfigManager.getKitconfig().set(a[1],null);ConfigManager.getKitconfig().save(file);ConfigManager.reloadKit();
                        tell(sender,"§a礼包定义已删除。历史领取及未领邮件保留，避免同ID重建后重复领取。");});
                }
                case "group" -> {
                    if(a.length<2) throw new IllegalArgumentException("/kit group <create|delete|move|list|send>");
                    if(a[1].equalsIgnoreCase("send")) {
                        if(a.length<4 || !KitGroupManager.contains(a[2])) throw new IllegalArgumentException("/kit group send <存在的分组> <目标> [数量]");
                        send(sender,KitGroupManager.getGroupKits(a[2]),a[3],a.length>4 ? number(a[4],1,10000) : 1);
                    } else if(a[1].equalsIgnoreCase("list")) tell(sender,"§a礼包分组："+String.join("、",KitGroupManager.getGroups().stream().map(EditorText::group).toList()));
                    else maintenance(sender,() -> mutateGroup(sender,a));
                }
                case "transfer" -> async(sender,() -> {
                    if(a.length<2 || !a[1].equalsIgnoreCase("YAMLtoMySQL") || !MySQLManager.get().isReady()) throw new IllegalArgumentException("请先选择SQLITE或MYSQL并重启，再使用 /kit transfer YAMLtoMySQL");
                    MySQLManager.get().importLegacyYamlData(); tell(sender,"§a兼容YAML导入检查完成，已有数据库记录不覆盖。");
                });
            }
        } catch(IllegalArgumentException e) { tell(sender,"§e"+e.getMessage()); }
        return true;
    }
    public void send(CommandSender sender,List<String> kits,String target,int amount) {
        if(amount<1 || amount>10000 || kits.isEmpty() || kits.size()>4096) throw new IllegalArgumentException("发放数量或礼包组大小超出范围");
        List<String> names;
        if(target.equalsIgnoreCase("@Online")) names=Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        else if(target.equalsIgnoreCase("@Me")) {
            if(!(sender instanceof Player)) throw new IllegalArgumentException("控制台不能使用@Me"); names=List.of(sender.getName());
        } else if(target.equalsIgnoreCase("@All")) names=null;
        else { if(!target.matches("[a-zA-Z0-9_]{1,32}")) throw new IllegalArgumentException("玩家名无效"); names=List.of(target); }
        List<String> selected=List.copyOf(kits);
        async(sender,() -> {
            int recipients=credit(names,selected,amount);
            tell(sender,"§a已将 "+selected.size()+" 种礼包各 "+amount+" 份存入 "+recipients+" 位玩家邮箱，使用 /kit mail 领取。");
        });
    }
    private int credit(List<String> names,List<String> kits,int amount) throws Exception {
        if(!MySQLManager.get().isReady()) throw new SQLException("礼包数据库未就绪");
        try(Connection c=store.connection()) {
            c.setAutoCommit(false);
            try {
                int recipients;
                if(names==null) {
                    try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT COUNT(*) FROM "+store.prefix()+"tool_known_players")) { recipients=r.next() ? r.getInt(1) : 0; }
                    for(String kit:kits) {
                        try(PreparedStatement p=c.prepareStatement("SELECT COUNT(*) FROM "+store.prefix()+"maildata WHERE kitname=? AND num+?>60000")) {
                            p.setString(1,kit);p.setInt(2,amount);try(ResultSet r=p.executeQuery()){if(r.next() && r.getInt(1)>0) throw new SQLException("有玩家邮箱超过60000份上限，本批未发放");}
                        }
                        String sql="INSERT INTO "+store.prefix()+"maildata(player,kitname,num) SELECT name,?,? FROM "+store.prefix()+"tool_known_players WHERE 1=1 "+
                            (MySQLManager.get().isSQLite() ? "ON CONFLICT(player,kitname) DO UPDATE SET num=CASE WHEN num+excluded.num<=60000 THEN num+excluded.num ELSE NULL END" : "ON DUPLICATE KEY UPDATE num=CASE WHEN num+VALUES(num)<=60000 THEN num+VALUES(num) ELSE NULL END");
                        execute(c,sql,kit,amount);
                    }
                } else {
                    recipients=0;
                    for(String requested:names) {
                        String canonical;
                        try(PreparedStatement p=c.prepareStatement("SELECT name FROM "+store.prefix()+"tool_known_players WHERE name=?"+(MySQLManager.get().isSQLite() ? " COLLATE NOCASE" : ""))) {
                            p.setString(1,requested); try(ResultSet r=p.executeQuery()) { if(!r.next()) throw new SQLException("未找到已进服玩家："+requested); canonical=r.getString(1); }
                        }
                        for(String kit:kits) addMail(c,canonical,kit,amount);
                        recipients++;
                    }
                }
                c.commit(); for(String name:names==null ? knownPreview : names) ((PlayerSnapshot)WkKit.getPlayerData()).invalidateDisplay(name);return recipients;
            } catch(Exception e) { c.rollback(); throw e; }
        }
    }
    private void addMail(Connection c,String player,String kit,int amount) throws SQLException {
        MailTransactions.add(c,store.prefix(),MySQLManager.get().isSQLite(),player,kit,amount);
    }
    private void cdk(CommandSender sender,String[] a) {
        if(a.length<2) { tell(sender,"§e/kit cdk create <1～1000> <礼包ID,礼包ID> <批次>；verify <码>；exchange <码>；export <批次>"); return; }
        if(Arrays.stream(a).anyMatch(x -> x.length()>256)) {tell(sender,"§c参数过长。");return;}
        String action=a[1].toLowerCase(Locale.ROOT);
        if((action.equals("create") || action.equals("export")) && !sender.isOp()) { tell(sender,"§c仅管理员可用。"); return; }
        if(action.equals("exchange") && (!(sender instanceof Player) || !sender.hasPermission("wkkit.cdk.exchange"))) { tell(sender,"§c请在游戏内使用，且需兑换权限。"); return; }
        if(action.equals("verify") && !sender.hasPermission("wkkit.cdk.verify")) { tell(sender,"§c没有验证权限。"); return; }
        UUID id=sender instanceof Player p ? p.getUniqueId() : new UUID(0,0);
        String player=sender.getName();
        if(cdkPending.size()>=256 || !cdkPending.add(id)) { tell(sender,"§e上一条兑换码操作正在完成。"); return; }
        Set<String> registered=Set.copyOf(Kit.getKitNames());
        if(!async(sender,() -> {
            try {
                if(!MySQLManager.get().isReady()) throw new SQLException("礼包数据库未就绪");
                try(Connection c=store.connection()) {
                    switch(action) {
                        case "create" -> {
                            if(a.length<5) throw new IllegalArgumentException("/kit cdk create <数量> <礼包ID,礼包ID> <批次>");
                            int count=number(a[2],1,1000); List<String> kits=Arrays.stream(a[3].split(",")).distinct().toList();
                            if(kits.isEmpty() || !registered.containsAll(kits) || a[3].length()>100) throw new IllegalArgumentException("礼包列表无效或超过100字符");
                            if(a[4].length()>64) throw new IllegalArgumentException("批次名最多64字符");
                            c.setAutoCommit(false);
                            try(PreparedStatement p=c.prepareStatement("INSERT INTO "+store.prefix()+"cdk(cdk,kits,date,status,mark) VALUES (?,?,?,'Available',?)")) {
                                for(int i=0;i<count;i++) { p.setString(1,code());p.setString(2,String.join(",",kits));p.setString(3,LocalDateTime.now().toString());p.setString(4,a[4]);p.addBatch(); }
                                p.executeBatch();c.commit();
                            } catch(Exception e) { c.rollback(); throw e; }
                            tell(sender,"§a已生成 "+count+" 个兑换码；/kit cdk export "+a[4]);
                        }
                        case "verify" -> {
                            if(a.length<3) throw new IllegalArgumentException("/kit cdk verify <兑换码>");
                            try(PreparedStatement p=c.prepareStatement("SELECT kits,date,status,mark FROM "+store.prefix()+"cdk WHERE cdk=?")) {
                                p.setString(1,a[2]);try(ResultSet r=p.executeQuery()) { if(!r.next()) tell(sender,"§e兑换码不存在。");else tell(sender,"§a礼包="+r.getString(1)+"，批次="+r.getString(4)+"，状态="+("Available".equalsIgnoreCase(r.getString(3)) ? "可兑换" : "已使用")+"，生成="+r.getString(2)); }
                            }
                        }
                        case "exchange" -> {
                            if(a.length<3 || a[2].length()>64) throw new IllegalArgumentException("/kit cdk exchange <兑换码>");
                            c.setAutoCommit(false);
                            try {
                                MailTransactions.redeem(c,store.prefix(),MySQLManager.get().isSQLite(),a[2],player,registered);
                                c.commit();tell(sender,"§a兑换成功，奖励已安全存入邮箱，请使用 /kit mail 领取。");
                            } catch(Exception e) { c.rollback(); throw e; }
                        }
                        case "export" -> {
                            if(a.length<3) throw new IllegalArgumentException("/kit cdk export <批次>");
                            Path directory=plugin.getKitDataFolder().toPath().resolve("Export");Files.createDirectories(directory);
                            String stamp=DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
                            Path output=directory.resolve(a[2].replaceAll("[^\\p{L}\\p{N}_-]","_")+"-"+stamp+"-"+UUID.randomUUID().toString().substring(0,8)+".txt");
                            int count=0;
                            try(var writer=Files.newBufferedWriter(output,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);PreparedStatement p=c.prepareStatement("SELECT cdk FROM "+store.prefix()+"cdk WHERE mark=?")) {
                                p.setString(1,a[2]);p.setFetchSize(128);
                                try(ResultSet r=p.executeQuery()) { while(r.next()) { writer.write(r.getString(1));writer.newLine();count++; } }
                            }
                            tell(sender,"§a已导出 "+count+" 条：JiuJiuTool/kits/Export/"+output.getFileName());
                        }
                        default -> throw new IllegalArgumentException("兑换码操作：create（生成）、verify（查询）、exchange（兑换）、export（导出）");
                    }
                }
            } finally { cdkPending.remove(id); }
        })) cdkPending.remove(id);
    }
    public void reopenCompensation(Player player, Instant expected) {
        if (!player.isOp() || !plugin.kitReady() || plugin.reloading()) return;
        String operator = player.getName();
        maintenance(player, () -> {
            Kit kit = Kit.getKit(Compensation.ID);
            if (kit == null || !expected.equals(kit.claimUntil())) {
                tell(player, "§e补偿轮次已更新，请重新打开管理页。");
                return;
            }
            Instant end = store.reopenCompensation(expected, Instant.now());
            kit.applyClaimUntil(end);
            ((PlayerSnapshot) WkKit.getPlayerData()).clear();
            plugin.getLogger().info(operator + " 刷新 " + Compensation.ID + "，原截止 " + expected + "，新截止 " + end);
            TaskScheduler.player(player, () -> {
                player.sendMessage("§a补偿已刷新，每人可领一次。北京时间 §e" + Compensation.format(end) + " §a截止。");
                var top = player.getOpenInventory().getTopInventory();
                if (top.getHolder() instanceof cn.wekyjay.www.wkkit.invholder.EditKitHolder
                        && Compensation.ID.equals(cn.wekyjay.www.wkkit.tool.ItemEditer.getWkKitTagValue(top.getItem(1)))) {
                    top.setItem(40, Compensation.button(kit, false));
                }
            }, 1);
        });
    }

    private void maintenance(CommandSender sender,Checked work) {
        if(!plugin.operations().pause()) {tell(sender,"§e仍有领取或维护操作，请稍后重试。");return;}
        if(!async(sender,() -> {try {work.run();}finally {plugin.operations().resume();}})) plugin.operations().resume();
    }
    private void mutateGroup(CommandSender sender,String[] a) throws Exception {
        if(a.length<3 || !a[2].matches("[\\p{L}\\p{N}_-]{1,48}")) throw new IllegalArgumentException("组名只能使用1～48位文字、数字、下划线、短横线");
        String action=a[1].toLowerCase(Locale.ROOT),name=a[2];
        switch(action) {
            case "create" -> {if(KitGroupManager.contains(name)) throw new IllegalArgumentException("分组已存在");new KitGroupManager(name);}
            case "move" -> {
                if(a.length<4 || Kit.getKit(name)==null || !KitGroupManager.contains(a[3])) throw new IllegalArgumentException("/kit group move <礼包ID> <已存在组名>");
                KitGroupManager.toGroup(Kit.getKit(name),a[3]);
            }
            case "delete" -> {
                if(!KitGroupManager.contains(name)) throw new IllegalArgumentException("分组不存在");
                boolean contents=a.length>3 && a[3].equalsIgnoreCase("true");
                if(!contents && name.equalsIgnoreCase("Default")) throw new IllegalArgumentException("默认分组只能在明确确认删除组内礼包后删除");
                if(!contents) {if(!KitGroupManager.contains("Default")) new KitGroupManager("Default");for(String kit:List.copyOf(KitGroupManager.getGroupKits(name))) KitGroupManager.toGroup(Kit.getKit(kit),"Default");}
                cn.wekyjay.www.wkkit.mysql.KitDataStore.removeGroup(name);
            }
            default -> throw new IllegalArgumentException("分组操作：create（创建）、delete（删除）、move（移动）、list（列表）、send（发放）");
        }
        ConfigManager.reloadKit();tell(sender,"§a分组操作完成。历史玩家记录保留。");
    }
    private static String code() {
        String alphabet="ABCDEFGHIJKMNPQRSTUVWXYZ23456789";StringBuilder b=new StringBuilder();
        for(int i=0;i<12;i++) { if(i==4 || i==8) b.append('-');b.append(alphabet.charAt(RANDOM.nextInt(alphabet.length()))); }
        return b.toString();
    }
    private static int number(String value,int min,int max) {
        try { int n=Integer.parseInt(value);if(n<min || n>max) throw new NumberFormatException();return n; }
        catch(NumberFormatException e) { throw new IllegalArgumentException("数值须在 "+min+"～"+max+" 之间"); }
    }
    private static int execute(Connection c,String sql,Object...args) throws SQLException {
        try(PreparedStatement p=c.prepareStatement(sql)) { for(int i=0;i<args.length;i++) p.setObject(i+1,args[i]);return p.executeUpdate(); }
    }
    public void clear() { cdkPending.clear();knownPreview=List.of(); }
}
