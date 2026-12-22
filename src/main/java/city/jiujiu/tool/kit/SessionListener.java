package city.jiujiu.tool.kit;
import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.kit.*;
import cn.wekyjay.www.wkkit.edit.*;
import cn.wekyjay.www.wkkit.invholder.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
public final class SessionListener implements Listener {
    @EventHandler public void join(PlayerJoinEvent e) {
        Player p=e.getPlayer();String name=p.getName();
        try {TaskScheduler.runTaskAsynchronously(() -> {try {WkKit.getWkKit().backend().registerKnown(name);}catch(Exception ignored) {}});}catch(RuntimeException ignored) {}
        TaskScheduler.player(p,() -> WkKit.getWkKit().forPlayer(p,"join",() -> {
            var plugin=WkKit.getWkKit();var cfg=plugin.getKitConfig();var data=WkKit.getPlayerData();
            if(cfg.getBoolean("Setting.OnlineReminder") && data.contain_Mail(name)) p.sendMessage("§6啾啾礼包 §e邮箱有待领取礼包，输入 §f/kit mail §e查看。");
        }),40);
    }
    @EventHandler public void quit(PlayerQuitEvent e) {EditKit.PAGE_REQUESTS.remove(e.getPlayer().getUniqueId());EditorInput.clear(e.getPlayer().getUniqueId());}
    public static boolean managed(Inventory inv) {if(inv==null) return false;var h=inv.getHolder();return h!=null && h.getClass().getName().startsWith("cn.wekyjay.www.wkkit.invholder.");}
    @EventHandler(priority=EventPriority.LOWEST) public void open(InventoryOpenEvent e) {
        if(managed(e.getInventory()) && (WkKit.getWkKit().reloading() || stale(e.getInventory()))) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST) public void click(InventoryClickEvent e) {
        if(managed(e.getInventory()) && (WkKit.getWkKit().reloading() || stale(e.getInventory()))) e.setCancelled(true);
    }
    private static boolean stale(Inventory inv) {return inv.getHolder().getClass().getClassLoader()!=SessionListener.class.getClassLoader();}
    @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent e) {
        if(managed(e.getInventory()) || e.getView().getTitle().equals(EditGUI.getEditGUI().getTitile())) {
            if(WkKit.getWkKit().reloading() || managed(e.getInventory()) && stale(e.getInventory())) {e.setCancelled(true);return;}
            if(e.getInventory().getHolder() instanceof EditKitItemHolder && ((Player)e.getWhoClicked()).isOp() && e.getRawSlots().stream().allMatch(i -> i<36)) return;
            e.setCancelled(true);
        }
    }
}
