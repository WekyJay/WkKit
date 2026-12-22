package city.jiujiu.tool;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class Owner {
    private final boolean folia;
    private final Pending pending = new Pending();
    Owner() {
        folia=city.jiujiu.tool.kit.TaskScheduler.isFolia();
    }
    void run(Plugin plugin, Player player, String command, Runnable work) {
        if (folia ? Bukkit.isOwnedByCurrentRegion(player) : Bukkit.isPrimaryThread()) {
            work.run();
            return;
        }
        var key = new Pending.Key(player.getUniqueId(),command);
        Object ticket = pending.reserve(key);
        if (ticket == null) return;
        Runnable release = () -> pending.release(key,ticket);
        Runnable execute = () -> {
            try { if (pending.active(key,ticket)) work.run(); }
            finally { release.run(); }
        };
        try {
            if (folia) {
                if (player.getScheduler().run(plugin, task -> execute.run(), release)==null) release.run();
            } else Bukkit.getScheduler().runTask(plugin,execute);
        } catch (RuntimeException ex) { release.run(); throw ex; }
    }
    void forget(java.util.UUID id,String command) { pending.forget(id,command); }
    void close() { pending.close(); }
}
