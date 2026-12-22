package cn.wekyjay.www.wkkit.tool;
import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.api.*;
import city.jiujiu.tool.kit.TaskScheduler;
import org.bukkit.Bukkit;
import org.bukkit.event.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.io.IOException;
/** Bounded diagnostic log; durable claim receipts are stored separately. */
public final class KitCache implements Listener {
    private static KitCache cache;
    private final ArrayBlockingQueue<String> lines=new ArrayBlockingQueue<>(2048);
    private final AtomicLong dropped=new AtomicLong();
    private KitCache() { Bukkit.getPluginManager().registerEvents(this,WkKit.getWkKit()); TaskScheduler.runTaskTimer(() -> { try { TaskScheduler.runTaskAsynchronously(() -> { try { saveCache(); } catch(IOException e) { WkKit.getWkKit().getLogger().warning("领取日志写入失败："+e.getMessage()); } }); } catch(RuntimeException ignored) {} },200,200); }
    public static synchronized KitCache getCache() { if(cache==null) cache=new KitCache();return cache; }
    public static KitCache getInitializedCache() { return cache; }
    public void reloadCache() { /* listener is registered exactly once */ }
    private void add(String text) { if(WkKit.getWkKit().getKitConfig().getBoolean("Cache.Enable") && !lines.offer(Instant.now()+" "+text)) dropped.incrementAndGet(); }
    public synchronized void saveCache() throws IOException {
        if(!TaskScheduler.onIO() && TaskScheduler.active()) { TaskScheduler.runTaskAsynchronously(() -> { try { saveCache(); } catch(IOException e) { throw new java.io.UncheckedIOException(e); } });return; }
        if(lines.isEmpty() && dropped.get()==0) return;
        Path dir=WkKit.getWkKit().getKitDataFolder().toPath().resolve("Caches");Files.createDirectories(dir);
        try(var writer=Files.newBufferedWriter(dir.resolve(LocalDate.now()+".log"),StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND)) {
            String line;while((line=lines.peek())!=null) { writer.write(line);writer.newLine();lines.poll(); }
            long n=dropped.getAndSet(0);if(n>0) {writer.write("日志队列超限，省略 "+n+" 条展示日志；领取凭据不受影响");writer.newLine();}
        }
    }
    @EventHandler public void receive(PlayersReceiveKitEvent e) { if(!e.isCancelled()) add("ATTEMPT "+e.getPlayername()+" "+e.getType()+" "+e.getKit().getKitname()); }
    @EventHandler public void refresh(PlayersKitRefreshEvent e) { add("REFRESH "+e.getOfflinePlayer().getName()+" "+e.getKit().getKitname()); }
    public static synchronized void close() { if(cache!=null) {try {cache.saveCache();}catch(IOException ignored) {}cache.lines.clear();HandlerList.unregisterAll(cache);cache=null;} }
}
