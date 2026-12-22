package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.WkKit;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.*;
import java.util.logging.Level;

/** One pending action per player. The DB receipt precedes any inventory/economy effects. */
public final class PlayerOperations {
    private final Set<UUID> pending=ConcurrentHashMap.newKeySet();
    private final ThreadLocal<UUID> executing=new ThreadLocal<>();
    private final PlayerSnapshot snapshots;
    private final OperationStore store;
    private final com.github.benmanes.caffeine.cache.Cache<String,Boolean> warned=com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(512).expireAfterWrite(java.time.Duration.ofMinutes(1)).build();
    private final AtomicInteger count=new AtomicInteger();
    public PlayerOperations(PlayerSnapshot snapshots,OperationStore store) { this.snapshots=snapshots; this.store=store; }
    private boolean paused;
    public synchronized boolean pause() {if(paused || count.get()!=0) return false;paused=true;return true;}
    /** Reject new actions immediately, then allow existing receipts to finish asynchronously. */
    public synchronized boolean quiesce() {if(paused) return false;paused=true;return true;}
    public synchronized void resume() {paused=false;}
    public synchronized void execute(Player player,String operation,Runnable work) {
        UUID id=player.getUniqueId(); String name=player.getName();
        var address=player.getAddress(); String ip=address==null||address.getAddress()==null ? "unknown" : address.getAddress().getHostAddress();
        if(paused) {player.sendMessage("§e礼包配置维护中，请稍后重试。");return;}
        if(id.equals(executing.get())) { work.run(); return; }
        if(!pending.add(id)) { player.sendMessage("§e上一次礼包操作正在完成，请稍候。"); return; }
        if(count.incrementAndGet()>256) { pending.remove(id); count.decrementAndGet(); player.sendMessage("§e礼包服务繁忙，请稍后重试。"); return; }
        AtomicBoolean released=new AtomicBoolean();
        AtomicBoolean finalized=new AtomicBoolean();
        Runnable release=() -> { if(released.compareAndSet(false,true)) { pending.remove(id); count.decrementAndGet(); } };
        try {
            TaskScheduler.runTaskAsynchronously(() -> {
                OperationStore.Prepared op;
                try { op=store.prepare(name,operation,id.toString(),ip); }
                catch(OperationStore.PendingOperation e) {
                    try { TaskScheduler.player(player,() -> player.sendMessage("§e上一次礼包操作尚未确认，请联系管理员核查后再领取。"),1); }
                    finally { release.run(); }
                    return;
                }
                catch(Exception e) {
                    try {
                        if(warned.asMap().putIfAbsent(name,true)==null) WkKit.getWkKit().getLogger().log(Level.WARNING,"礼包操作未开始: "+name,e);
                        TaskScheduler.player(player,() -> player.sendMessage("§c礼包服务暂时无法处理，请稍后重试。"),1);
                    } finally { release.run(); }
                    return;
                }
                Runnable retired=() -> finish(op,new PlayerSnapshot.Changes(name,Map.of(),Map.of()),true,release,finalized);
                TaskScheduler.player(player,() -> {
                    snapshots.install(op.state()); executing.set(id); PlayerCommands.begin();boolean success=false;
                    try { work.run(); success=true; }
                    catch(Throwable e) { player.sendMessage("§c本次礼包操作需要管理员核查，请勿重复领取。"); WkKit.getWkKit().getLogger().log(Level.SEVERE,"礼包执行未完成 "+op.receipt(),e); }
                    finally {
                        executing.remove(); var changes=op.state().changes(); snapshots.remove(name,op.state());
                        boolean complete=success;
                        PlayerCommands.end().orTimeout(10,java.util.concurrent.TimeUnit.SECONDS).whenComplete((ignored,error) -> finish(op,changes,complete && error==null,release,finalized));
                    }
                },1,retired);
            });
        } catch(RuntimeException e) { release.run(); player.sendMessage("§e礼包队列已满，请稍后重试。"); }
    }
    private void finish(OperationStore.Prepared op,PlayerSnapshot.Changes changes,boolean success,Runnable release,AtomicBoolean finalized) {
        if(!finalized.compareAndSet(false,true)) return;
        try {
            TaskScheduler.runTaskAsynchronously(() -> {
                try { store.finish(op,changes,success); }
                catch(Exception e) { WkKit.getWkKit().getLogger().log(Level.SEVERE,"礼包保存失败；保留未决凭据 "+op.receipt(),e); }
                finally { release.run(); }
            });
        } catch(RuntimeException e) { release.run(); /* prepared receipt intentionally survives shutdown/rejection */ }
    }
    public int pendingCount() { return count.get(); }
    public void clear() { pending.clear(); count.set(0);warned.invalidateAll(); snapshots.clear(); }
}
