package city.jiujiu.tool.kit;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Scheduler boundaries; IO tasks must only carry snapshots. */
public final class TaskScheduler {
    private static volatile Plugin plugin;
    private static boolean folia;
    private static final ThreadLocal<Boolean> IO=ThreadLocal.withInitial(() -> false);
    public static boolean onIO() { return IO.get(); }
    public static void requireIO() { if(!onIO()) throw new IllegalStateException("存储访问必须在礼包IO线程"); }
    private static ThreadPoolExecutor io;
    private static final AtomicBoolean closing = new AtomicBoolean();
    private TaskScheduler() {}
    public static void init(Plugin owner) {
        plugin = owner;
        try { Class.forName("io.papermc.paper.threadedregions.RegionizedServer"); folia = true; }
        catch (ClassNotFoundException e) { folia = false; }
        closing.set(false);
        io = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(256),r -> {
            Thread t=new Thread(r,"JiuJiuTool-kits-io"); t.setDaemon(true);
            t.setContextClassLoader(Bukkit.class.getClassLoader()); return t;
        },new ThreadPoolExecutor.AbortPolicy());
    }
    public static boolean isFolia() { return folia; }
    public static boolean active() { return plugin!=null && !closing.get(); }
    public static void runTaskAsynchronously(Runnable r) {
        if (!active()) throw new RejectedExecutionException("礼包服务正在关闭");
        Plugin owner=plugin;
        io.execute(() -> { IO.set(true); try { r.run(); } catch (Throwable e) { owner.getLogger().log(java.util.logging.Level.SEVERE,"礼包异步操作失败",e); } finally { IO.remove(); } });
    }
    public static void runTask(Runnable r) {
        if (!active()) return;
        if (folia) Bukkit.getGlobalRegionScheduler().run(plugin,t -> { if (active()) r.run(); });
        else Bukkit.getScheduler().runTask(plugin,() -> { if (active()) r.run(); });
    }
    public static void runTaskLater(Runnable r,long ticks) {
        if (!active()) return;
        if (folia) Bukkit.getGlobalRegionScheduler().runDelayed(plugin,t -> { if (active()) r.run(); },Math.max(1,ticks));
        else Bukkit.getScheduler().runTaskLater(plugin,() -> { if (active()) r.run(); },Math.max(1,ticks));
    }
    public static void runTaskTimer(Runnable r,long delay,long period) {
        if (!active()) return;
        if (folia) Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin,t -> { if (active()) r.run(); },Math.max(1,delay),Math.max(1,period));
        else Bukkit.getScheduler().runTaskTimer(plugin,() -> { if (active()) r.run(); },Math.max(1,delay),Math.max(1,period));
    }
    public static void player(Player p,Runnable r,long ticks) { player(p,r,ticks,() -> {}); }
    public static void player(Player p,Runnable r,long ticks,Runnable retired) {
        if (!active()) { retired.run(); return; }
        Runnable action=() -> { if (active() && p.isOnline()) r.run(); else retired.run(); };
        if (folia) { if (p.getScheduler().runDelayed(plugin,t -> action.run(),retired,Math.max(1,ticks))==null) retired.run(); }
        else Bukkit.getScheduler().runTaskLater(plugin,action,Math.max(1,ticks));
    }
    public static int queued() { return io==null ? 0 : io.getQueue().size(); }
    public static boolean ioIdle() { return io==null || io.getActiveCount()==0 && io.getQueue().isEmpty(); }
    public static void close() {
        closing.set(true);
        if (folia) { Bukkit.getGlobalRegionScheduler().cancelTasks(plugin); Bukkit.getAsyncScheduler().cancelTasks(plugin); }
        else Bukkit.getScheduler().cancelTasks(plugin);
        if (io!=null) {
            io.shutdown();
            try { if (!io.awaitTermination(15,TimeUnit.SECONDS)) { io.shutdownNow(); plugin.getLogger().severe("礼包IO未在15秒内结束，需核查未决操作"); } }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); io.shutdownNow(); }
        }
        plugin=null;
    }
}
