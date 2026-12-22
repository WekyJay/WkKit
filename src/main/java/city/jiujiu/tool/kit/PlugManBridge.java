package city.jiujiu.tool.kit;

import bukkit.com.rylinaux.plugman.api.GentleUnload;
import bukkit.com.rylinaux.plugman.api.PlugManAPI;
import org.bukkit.plugin.Plugin;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Optional PlugManX 3.2.1 contract. The dependency is never bundled. */
final class PlugManBridge implements AutoCloseable {
    private final Plugin plugin;
    private final GentleUnload hook;
    private Map<Plugin,GentleUnload> registrations;
    PlugManBridge(Plugin plugin, BooleanSupplier ready) { this.plugin=plugin; hook=ready::getAsBoolean; }
    @SuppressWarnings("unchecked") void install() {
        // 3.2.1 has no remove API; its getter returns a COPY. Resolve cleanup before adding.
        try {
            var field=PlugManAPI.class.getDeclaredField("gentleUnloads");
            field.setAccessible(true);
            registrations=(Map<Plugin,GentleUnload>)field.get(null);
        } catch(ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("无法核对PlugMan卸载钩子的清理方式",e);
        }
        if(!PlugManAPI.pleaseAddMeToGentleUnload(plugin,hook)) throw new IllegalStateException("同实例已注册PlugMan卸载钩子");
    }
    @Override public void close() {
        if(registrations!=null) { registrations.remove(plugin,hook); registrations=null; }
    }
}
