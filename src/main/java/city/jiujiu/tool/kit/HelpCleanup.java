package city.jiujiu.tool.kit;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.help.*;
import org.bukkit.plugin.Plugin;
import java.lang.reflect.Field;
import java.util.*;

/** Folia 26.2 help topics survive PlugMan's command-map cleanup and retain PluginCommand owners. */
public final class HelpCleanup {
    private HelpCleanup() {}
    public static void refresh(Plugin plugin) {
        Set<org.bukkit.command.Command> commands=Collections.newSetFromMap(new IdentityHashMap<>());
        for(var command:Bukkit.getCommandMap().getKnownCommands().values())
            if(command instanceof PluginIdentifiableCommand c && c.getPlugin()==plugin && commands.add(command))
                Bukkit.getHelpMap().addTopic(new GenericCommandHelpTopic(command));
    }
    public static void remove(Plugin plugin) {
        try {
            Field command=GenericCommandHelpTopic.class.getDeclaredField("command");command.setAccessible(true);
            Field topics=IndexHelpTopic.class.getDeclaredField("allTopics");topics.setAccessible(true);
            Set<HelpTopic> seen=Collections.newSetFromMap(new IdentityHashMap<>());
            prune(Bukkit.getHelpMap().getHelpTopics(),plugin.getName(),command,topics,seen);
        } catch(ReflectiveOperationException | RuntimeException e) {plugin.getLogger().warning("旧命令帮助引用未能清理："+e.getMessage());}
    }
    @SuppressWarnings("unchecked")
    private static void prune(Collection<HelpTopic> entries,String pluginName,Field command,Field topics,Set<HelpTopic> seen) throws IllegalAccessException {
        for(var entry:List.copyOf(entries)) {
            if(!seen.add(entry)) continue;
            if(entry instanceof IndexHelpTopic) prune((Collection<HelpTopic>)topics.get(entry),pluginName,command,topics,seen);
        }
        entries.removeIf(entry -> {
            if(entry instanceof GenericCommandHelpTopic) {
                try {return command.get(entry) instanceof PluginIdentifiableCommand c && c.getPlugin().getName().equals(pluginName);}
                catch(IllegalAccessException e) {throw new IllegalStateException(e);}
            }
            return entry instanceof IndexHelpTopic && (entry.getName().equals(pluginName) || entry.getName().equals("/"+pluginName));
        });
    }
}
