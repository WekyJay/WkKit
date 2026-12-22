package city.jiujiu.tool.kit;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.concurrent.*;
public final class PlayerCommands {
 private static final ThreadLocal<List<CompletableFuture<Void>>> EFFECTS=new ThreadLocal<>();
 private PlayerCommands() {}
 public static void begin() {EFFECTS.set(new ArrayList<>());}
 public static CompletableFuture<Void> end() {var list=EFFECTS.get();EFFECTS.remove();return list==null ? CompletableFuture.completedFuture(null) : CompletableFuture.allOf(list.toArray(CompletableFuture[]::new));}
 private static boolean owned(Player p) {return TaskScheduler.isFolia() ? Bukkit.isOwnedByCurrentRegion(p) : Bukkit.isPrimaryThread();}
 public static void dispatchCommand(String command) {
    var done=new CompletableFuture<Void>();var list=EFFECTS.get();if(list!=null) list.add(done);
    TaskScheduler.runTask(() -> {try {if(!Bukkit.dispatchCommand(Bukkit.getConsoleSender(),command)) throw new IllegalStateException("控制台奖励命令未成功处理："+command);done.complete(null);}catch(Throwable e) {done.completeExceptionally(e);}});
 }
 public static void performCommand(Player p,String command) {
    if(owned(p)) {if(!p.performCommand(command)) throw new IllegalStateException("玩家奖励命令未成功处理："+command);}
    else TaskScheduler.player(p,() -> p.performCommand(command),1);
 }
 public static void performOpCommand(Player p,String command) {
    Runnable work=() -> {boolean previous=p.isOp();try {if(!previous) p.setOp(true);if(!p.performCommand(command)) throw new IllegalStateException("OP奖励命令未成功处理："+command);}finally {if(!previous) p.setOp(false);}};
    if(owned(p)) work.run();else TaskScheduler.player(p,work,1);
 }
}
