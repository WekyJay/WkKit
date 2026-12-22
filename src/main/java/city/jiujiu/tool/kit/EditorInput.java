package city.jiujiu.tool.kit;
import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.kit.*;
import cn.wekyjay.www.wkkit.tool.CronManager;
import com.github.benmanes.caffeine.cache.*;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import java.util.*;
import java.time.Duration;
/** Owner-thread chat editor; avoids Bukkit Conversation's legacy scheduler. */
public final class EditorInput implements Listener {
    private record Session(String kit,String flag,boolean remove,String kind,int stage) {}
    private static final Cache<UUID,Session> SESSIONS=Caffeine.newBuilder().maximumSize(256).expireAfterWrite(Duration.ofSeconds(60)).build();
    public static void clear(UUID id) {SESSIONS.invalidate(id);}
    public static void close() {SESSIONS.invalidateAll();}
    public static void flag(Player p,String kit,String flag,boolean remove) {SESSIONS.put(p.getUniqueId(),new Session(kit,flag,remove,"flag",0));p.sendMessage(remove ? "§e移除“"+EditorText.name(flag)+"”？输入“确认”或“取消”（60秒）" : "§a请输入“"+EditorText.name(flag)+"”的新值；输入“取消”退出（60秒）。§7"+EditorText.hint(flag));}
    public static void delete(Player p,String kit) {SESSIONS.put(p.getUniqueId(),new Session(kit,"",false,"delete",0));p.sendMessage("§e删除礼包 "+kit+"？输入“确认”或“取消”");}
    public static void group(Player p,String group) {SESSIONS.put(p.getUniqueId(),new Session(group,"",false,"group",0));p.sendMessage("§e删除礼包组 "+group+"？输入“确认”或“取消”");}
    @EventHandler(priority=EventPriority.LOWEST) public void chat(AsyncChatEvent e) {
        UUID id=e.getPlayer().getUniqueId();Session session=SESSIONS.getIfPresent(id);if(session==null) return;
        e.setCancelled(true);String input=PlainTextComponentSerializer.plainText().serialize(e.message());
        TaskScheduler.player(e.getPlayer(),() -> WkKit.getWkKit().forPlayer(e.getPlayer(),"editor-input",() -> {if(SESSIONS.getIfPresent(id)!=session) return; accept(e.getPlayer(),session,input);}),1);
    }
    private static void accept(Player p,Session s,String input) {
        String text=input;
        if(input.equals("取消")) {clear(p.getUniqueId());p.sendMessage("§e已取消");return;}
        if((s.remove() || !s.kind().equals("flag")) && input.equals("确认")) text="Y";
        if((s.remove() || !s.kind().equals("flag")) && input.equals("否")) text="N";
        if(!p.isOp() || !WkKit.getWkKit().kitReady() || WkKit.getWkKit().reloading()) {clear(p.getUniqueId());return;}
        if(text.equalsIgnoreCase("Cancel") || (s.remove() || !s.kind().equals("flag")) && text.equalsIgnoreCase("N") && s.stage()==0) {clear(p.getUniqueId());p.sendMessage("§e已取消");return;}
        try {
            if(s.kind().equals("delete")) {if(!text.equalsIgnoreCase("Y")) throw new IllegalArgumentException("请输入“确认”或“否”");clear(p.getUniqueId());PlayerCommands.performCommand(p,"kit delete "+s.kit());return;}
            if(s.kind().equals("group")) {
                if(!text.equalsIgnoreCase("Y") && !text.equalsIgnoreCase("N")) throw new IllegalArgumentException("请输入“确认”或“否”");
                if(s.stage()==0) {SESSIONS.put(p.getUniqueId(),new Session(s.kit(),"",false,"group",1));p.sendMessage("§e同时删除组内礼包？输入“确认”删除；输入“否”转移到默认分组；输入“取消”退出");return;}
                clear(p.getUniqueId());PlayerCommands.performCommand(p,"kit group delete "+s.kit()+(text.equalsIgnoreCase("Y") ? " true" : ""));return;
            }
            Kit kit=Kit.getKit(s.kit());if(kit==null) throw new IllegalArgumentException("礼包已不存在");
            if(s.remove() && !text.equalsIgnoreCase("Y")) throw new IllegalArgumentException("请输入“确认”或“否”");
            String v=text.replace('&','§');boolean remove=s.remove();
            switch(s.flag()) {
                case "DisplayName" -> kit.setDisplayName(remove ? "§6礼包" : v);
                case "Icon" -> {String name=remove ? "CHEST" : text.toUpperCase(Locale.ROOT);if(Material.matchMaterial(name)==null) throw new IllegalArgumentException("无效材质");kit.setIcon(name);}
                case "Permission" -> kit.setPermission(remove ? null : text);
                case "Times" -> kit.setTimes(remove ? -1 : integer(text,-1,32767));
                case "Delay" -> kit.setDelay(remove ? 0 : integer(text,0,31536000));
                case "Vault" -> kit.setVault(remove ? null : integer(text,0,100000000));
                case "DoCron" -> {if(!remove) CronManager.getNextExecution(text);kit.setDocron(remove ? null : text);}
                case "NoRefreshFirst" -> {String choice=text.equals("开启") || text.equals("是") ? "true" : text.equals("关闭") || text.equals("否") ? "false" : text;if(!remove && !choice.equalsIgnoreCase("true") && !choice.equalsIgnoreCase("false")) throw new IllegalArgumentException("请输入“开启”或“关闭”");kit.setNoRefreshFirst(!remove && Boolean.parseBoolean(choice));}
                case "Lore" -> kit.setLore(remove ? List.of() : List.of(v.split(",")));
                case "MythicMobs" -> kit.setMythicMobs(remove ? List.of() : List.of(v.split(",")));
                case "Drop" -> {if(!remove) for(String row:text.split(",")) {String[] parts=row.split("->");if(parts.length!=2 || Double.parseDouble(parts[1])<0 || Double.parseDouble(parts[1])>1) throw new IllegalArgumentException("掉落格式：实体名->0～1");}kit.setDrop(remove ? List.of() : List.of(text.split(",")));}
                case "Commands" -> kit.setCommands(remove ? List.of() : List.of(v.split(",")));
                case "Item" -> kit.setItemStack(new org.bukkit.inventory.ItemStack[0]);
                default -> throw new IllegalArgumentException("未知配置项");
            }
            kit.saveKitConfig();clear(p.getUniqueId());p.sendMessage("§a配置已更新并进入保存队列。");
        } catch(Exception ex) {String reason=ex.getMessage();if(reason==null || !reason.matches("(?s).*[\\p{IsHan}].*")) reason="格式不符合要求，请参考该属性的说明";p.sendMessage("§c输入无效："+reason+"；可重新输入或输入“取消”退出");}
    }
    private static int integer(String text,int low,int high) {int n;try {n=Integer.parseInt(text);} catch(NumberFormatException e) {throw new IllegalArgumentException("请输入整数");}if(n<low || n>high) throw new IllegalArgumentException("范围 "+low+"～"+high);return n;}
}
