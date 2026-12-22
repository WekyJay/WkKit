package city.jiujiu.tool;

import java.util.*;
import java.util.concurrent.*;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public class ToolPlugin extends JavaPlugin implements Listener {
    private record Rule(boolean enabled, String permission, long cooldown) {}
    private record Key(UUID player, String command) {}
    private final Map<Key, Long> times = new ConcurrentHashMap<>();
    private Owner owner;
    private Map<String,Rule> rules;
    private Map<String,String> messages;
    public void onEnable() {
        owner = new Owner();
        saveDefaultConfig();
        var loaded = new HashMap<String,Rule>();
        for (String name : List.of("hat","suicide")) {
            String p = name + ".";
            var cfg = getConfig();
            String permission = cfg.getString(p+"permission","");
            if (!cfg.isBoolean(p+"enabled") || !cfg.isInt(p+"cooldown-seconds") ||
                cfg.getInt(p+"cooldown-seconds") < 0 || cfg.getInt(p+"cooldown-seconds") > 86400 ||
                !permission.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("请检查 config.yml 中的 "+name+" 开关、权限及冷却秒数");
            loaded.put(name,new Rule(cfg.getBoolean(p+"enabled"),permission,cfg.getInt(p+"cooldown-seconds")));
            var registered = Objects.requireNonNull(getCommand(name));
            registered.setPermission(permission);
            registered.permissionMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(cfg.getString("messages.denied","&c权限不足")));
            registered.setTabCompleter((a,b,c,d)->List.of());
        }
        rules = Map.copyOf(loaded);
        var msg = new HashMap<String,String>();
        for (String key : List.of("player","usage","denied","disabled","dead","wait","empty","stack","bound","swapped"))
            msg.put(key, Objects.requireNonNull(getConfig().getString("messages."+key), "缺少消息 "+key));
        messages = Map.copyOf(msg);
        getServer().getPluginManager().registerEvents(this,this);
    }
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName();
        if (!(sender instanceof Player p)) tell(sender,"player","","");
        else owner.run(this,p,name,()-> {
            if (!p.isOnline()) return;
            if (args.length != 0) { tell(p,"usage",name,""); return; }
            Rule rule = rules.get(name);
            if (!rule.enabled()) { tell(p,"disabled",name,""); return; }
            if (!p.hasPermission(rule.permission())) { tell(p,"denied",name,""); return; }
            if (p.isDead() || p.getHealth() <= 0) { tell(p,"dead",name,""); return; }
            Key key = new Key(p.getUniqueId(),name);
            long now = System.nanoTime();
            Long until = times.get(key);
            if (until != null && until-now > 0) {
                tell(p,"wait",name,Long.toString(1+(until-now-1)/1_000_000_000L)); return;
            }
            if (name.equals("hat")) {
                PlayerInventory inv = p.getInventory();
                ItemStack hand = inv.getItemInMainHand(), old = inv.getHelmet();
                if (hand.getType().isAir()) { tell(p,"empty",name,""); return; }
                if (hand.getAmount()!=1) { tell(p,"stack",name,""); return; }
                if (old!=null && old.containsEnchantment(Enchantment.BINDING_CURSE)) {
                    tell(p,"bound",name,""); return;
                }
                ItemStack replaced = old==null ? null : old.clone();
                inv.setHelmet(hand.clone());
                inv.setItemInMainHand(replaced);
                tell(p,"swapped",name,"");
            } else {
                p.setHealth(0.0);
                if (!p.isOnline() || (!p.isDead() && p.getHealth()>0)) return;
            }
            if (rule.cooldown()>0) times.put(key,now+TimeUnit.SECONDS.toNanos(rule.cooldown()));
        });
        return true;
    }
    private void tell(CommandSender s,String key,String command,String seconds) {
        s.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(
            messages.get(key).replace("{command}",command).replace("{seconds}",seconds)));
    }
    @EventHandler public void quit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        for (String name : rules.keySet()) { owner.forget(id,name); times.remove(new Key(id,name)); }
    }
    public void onDisable() { if (owner != null) owner.close(); HandlerList.unregisterAll((Listener)this); times.clear(); }
}
