package city.jiujiu.tool.kit;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.CommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.plugin.Plugin;
import java.util.*;
import java.util.function.BiPredicate;

/** Adapts both Bukkit and Paper BasicCommand registrations, restoring original callbacks on close.
 * No classes/bytecode/JARs are modified. Brigadier changes use its public addChild/builder API.
 */
final class PlugManCommands implements AutoCloseable {
    private record Binding(CommandNode<CommandSourceStack> parent,CommandNode<CommandSourceStack> node,
                           Command<CommandSourceStack> original,Command<CommandSourceStack> wrapper) {}
    private final List<Binding> bindings=new ArrayList<>();
    private PluginCommand bukkit;
    private CommandExecutor original,wrapper;
    private final Set<CommandNode<CommandSourceStack>> seen=Collections.newSetFromMap(new IdentityHashMap<>());

    void install(Plugin plugin,BiPredicate<CommandSender,String> intercept) {
        try {
            Set<org.bukkit.command.Command> commands=Collections.newSetFromMap(new IdentityHashMap<>());
            commands.addAll(Bukkit.getCommandMap().getKnownCommands().values());
            for(var command:commands) {
                if(!(command instanceof PluginIdentifiableCommand owned) || owned.getPlugin()!=plugin) continue;
                if(!command.getName().equalsIgnoreCase("plugman") && !command.getName().equalsIgnoreCase("plm")) continue;
                if(command instanceof PluginCommand pc) {
                    bukkit=pc;original=pc.getExecutor();
                    wrapper=(sender,cmd,label,args) -> intercept.test(sender,label+" "+String.join(" ",args)) || original.onCommand(sender,cmd,label,args);
                    pc.setExecutor(wrapper);
                } else {
                    // Paper 26.2 wraps BasicCommand in PluginVanillaCommandWrapper. Its node is PUBLIC.
                    // Read only this verified public field; never reflectively invoke schedulers or mutate final fields.
                    @SuppressWarnings("unchecked") var node=(CommandNode<CommandSourceStack>)command.getClass().getField("vanillaCommand").get(command);
                    visit(node,intercept);
                }
            }
            if(bukkit==null && bindings.isEmpty()) throw new IllegalStateException("未找到已核对的PlugMan命令入口");
        } catch(ReflectiveOperationException | RuntimeException e) {
            close();throw new IllegalStateException("无法适配PlugMan命令入口",e);
        } finally {seen.clear();}
    }
    private void visit(CommandNode<CommandSourceStack> parent,BiPredicate<CommandSender,String> intercept) {
        if(!seen.add(parent)) return;
        for(var node:List.copyOf(parent.getChildren())) {
            var delegate=node.getCommand();
            if(delegate!=null) {
                Command<CommandSourceStack> hook=ctx -> intercept.test(ctx.getSource().getSender(),ctx.getInput()) ? 1 : delegate.run(ctx);
                parent.addChild(node.createBuilder().executes(hook).build());
                bindings.add(new Binding(parent,node,delegate,hook));
            }
            visit(node,intercept);
        }
    }
    @Override public void close() {
        if(bukkit!=null && bukkit.getExecutor()==wrapper) bukkit.setExecutor(original);
        bukkit=null;wrapper=null;
        for(var b:bindings) if(b.node().getCommand()==b.wrapper()) b.parent().addChild(b.node().createBuilder().executes(b.original()).build());
        bindings.clear();seen.clear();
    }
}
