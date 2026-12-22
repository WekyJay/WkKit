package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.edit.EditKit;
import cn.wekyjay.www.wkkit.tool.KitCache;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/** Nonblocking preflight while old listeners are STILL registered. Never schedules on a disabled owner. */
public final class HotReload implements Listener, AutoCloseable {
    private final WkKit plugin;
    private PlugManBridge bridge;
    private PlugManCommands commands;
    private final ThreadLocal<Boolean> delegating=new ThreadLocal<>();
    private volatile boolean preparing, permitted;
    private long deadline;
    private CommandSender requester;
    private Command command;
    private ReloadRequest request;

    public HotReload(WkKit plugin) { this.plugin=plugin; }
    public boolean preparing() { return preparing; }
    public void install() {
        var plugman=Bukkit.getPluginManager().getPlugin("PlugManX");
        if(plugman==null || !plugman.isEnabled()) return;
        bridge=new PlugManBridge(plugin,() -> permitted);
        bridge.install();
        commands=new PlugManCommands();
        commands.install(plugman,(sender,line) -> !Boolean.TRUE.equals(delegating.get()) && intercept(sender,line));
        plugin.getLogger().info("已接入PlugMan安全热重载：先收尾领奖与关闭礼包界面，再执行卸载。");
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void player(PlayerCommandPreprocessEvent e) {
        if(intercept(e.getPlayer(),e.getMessage())) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void console(ServerCommandEvent e) {
        if(e instanceof RemoteServerCommandEvent) return;
        if(intercept(e.getSender(),e.getCommand())) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void remote(RemoteServerCommandEvent e) {
        if(intercept(e.getSender(),e.getCommand())) e.setCancelled(true);
    }
    private boolean intercept(CommandSender sender,String line) {
        var parsed=ReloadRequest.parse(line); if(parsed==null) return false;
        var cmd=Bukkit.getCommandMap().getCommand(parsed.label());
        if(!(cmd instanceof PluginIdentifiableCommand owned) || !owned.getPlugin().getName().equalsIgnoreCase("PlugManX")) return false;
        if(!cmd.testPermissionSilent(sender) || !sender.hasPermission("plugman."+parsed.action())) return false;
        // Event cancellation happens now; all mutable coordinator state lives on global.
        TaskScheduler.runTask(() -> begin(sender,cmd,parsed));
        return true;
    }
    private void begin(CommandSender sender,Command cmd,ReloadRequest parsed) {
        if(preparing) { tell(sender,"§eJiuJiuTool 正在收尾重载，请勿重复执行。"); return; }
        if(!plugin.kitReady() || !plugin.operations().quiesce()) {
            tell(sender,"§e礼包正在初始化或维护，本次未卸载，请稍后重试。"); return;
        }
        requester=sender; command=cmd; request=parsed;
        preparing=true; deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
        tell(sender,"§eJiuJiuTool 正在保存领奖结果并关闭礼包界面，随后自动执行 "+parsed.action()+"。");
        drain();
    }
    private boolean expired() {
        if(System.nanoTime()<deadline) return false;
        abort("15秒内未能安全收尾，本次未卸载，礼包服务已恢复；请核查 /kit pending。"); return true;
    }
    private void drain() {
        if(!preparing || expired()) return;
        if(plugin.operations().pendingCount()!=0) { TaskScheduler.runTaskLater(this::drain,1); return; }
        // Invalidate deferred editor callbacks before owner-thread closure.
        EditKit.PAGE_REQUESTS.clear(); EditorInput.close();
        var players=java.util.List.copyOf(Bukkit.getOnlinePlayers());
        AtomicInteger remaining=new AtomicInteger(players.size());
        for(Player player:players) {
            Runnable done=remaining::decrementAndGet;
            TaskScheduler.player(player,() -> {
                try {
                    if(SessionListener.managed(player.getOpenInventory().getTopInventory())) player.closeInventory();
                } finally { done.run(); }
            },1,done);
        }
        awaitClosed(remaining);
    }
    private void awaitClosed(AtomicInteger remaining) {
        if(!preparing || expired()) return;
        if(remaining.get()!=0) { TaskScheduler.runTaskLater(() -> awaitClosed(remaining),1); return; }
        // FIFO IO barrier includes editor saves and admin mail. No tick thread waits for IO.
        try {
            TaskScheduler.runTaskAsynchronously(() -> {
                try {
                    KitCache.getCache().saveCache();
                    TaskScheduler.runTask(this::delegate);
                } catch(Exception e) { TaskScheduler.runTask(() -> abort("重载前保存失败，本次未卸载："+e.getMessage())); }
            });
        } catch(RuntimeException e) { abort("重载队列繁忙，本次未卸载，请稍后重试。"); }
    }
    private void delegate() {
        if(!preparing || expired()) return;
        if(!TaskScheduler.ioIdle()) { TaskScheduler.runTaskLater(this::delegate,1); return; }
        permitted=true;
        var target=command; var sender=requester; var parsed=request;
        requester=null;command=null;request=null;
        plugin.getLogger().info("热重载收尾完成：玩家操作=0，IO已落盘，礼包界面已关闭；执行 "+parsed.action());
        try {
            // Direct execution preserves PlugMan permission/ignore/dependency rules without replaying the event.
            delegating.set(true);
            target.execute(sender,parsed.label(),parsed.arguments());
        } catch(Throwable e) { plugin.getLogger().log(Level.SEVERE,"PlugMan执行失败",e); }
        finally {
            delegating.remove();
            if(plugin.isEnabled() && preparing) abort("PlugMan未卸载插件，礼包服务已恢复。");
        }
    }
    private void abort(String message) {
        var sender=requester; requester=null;command=null;request=null;
        permitted=false;preparing=false;
        if(plugin.operations()!=null) plugin.operations().resume();
        if(sender!=null) tell(sender,"§e"+message); else plugin.getLogger().warning(message);
    }
    private static void tell(CommandSender sender,String message) {
        if(sender instanceof Player p) TaskScheduler.player(p,() -> p.sendMessage(message),1);
        else sender.sendMessage(message);
    }
    @Override public void close() {
        preparing=false;permitted=false;requester=null;command=null;request=null;
        if(commands!=null) {commands.close();commands=null;}
        if(bridge!=null) {bridge.close();bridge=null;}
    }
}
