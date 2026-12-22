package cn.wekyjay.www.wkkit.data;
import city.jiujiu.tool.kit.TaskScheduler;
import org.bukkit.configuration.file.FileConfiguration;
import java.io.File;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public final class YamlSaveQueue {
 private YamlSaveQueue() {}
 public static void schedule(FileConfiguration config,File file) {
    String text=config.saveToString();
    Runnable save=() -> {try {Path path=file.toPath();Files.createDirectories(path.toAbsolutePath().getParent());Path temp=Files.createTempFile(path.toAbsolutePath().getParent(),".save-",".tmp");
        try {Files.writeString(temp,text,StandardCharsets.UTF_8);try {Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e) {Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}}finally {Files.deleteIfExists(temp);}
    }catch(Exception e) {throw new IllegalStateException("配置保存失败："+file,e);}};
    if(TaskScheduler.onIO() || !TaskScheduler.active()) save.run();else TaskScheduler.runTaskAsynchronously(save);
 }
 public static void flush() { /* IO executor is drained at shutdown. */ }
}
