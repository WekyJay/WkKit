package cn.wekyjay.www.wkkit.listeners;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.command.KitInfo;
import cn.wekyjay.www.wkkit.invholder.MenuHolder;
import cn.wekyjay.www.wkkit.kit.Kit;
import cn.wekyjay.www.wkkit.kit.KitGetter;
import cn.wekyjay.www.wkkit.menu.MenuOpenner;
import cn.wekyjay.www.wkkit.tool.ItemEditer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

import static org.bukkit.event.inventory.InventoryAction.NOTHING;
import static org.bukkit.event.inventory.InventoryAction.UNKNOWN;

public class KitMenuListener implements Listener{

    public static List<String> menutitles = new java.util.concurrent.CopyOnWriteArrayList<>();
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuHolder)) return;
        e.setCancelled(true);
        if (e.getRawSlot()<0 || e.getRawSlot()>=e.getInventory().getSize()) return;
        Player actor=(Player)e.getWhoClicked();
        var top=e.getInventory();int slot=e.getRawSlot();var click=e.getClick();var action=e.getAction();
        WkKit.getWkKit().forPlayer(actor,"gui:MenuHolder",() -> {
            if(actor.getOpenInventory().getTopInventory()==top) handleClick(actor,top,slot,click,action);
        });
    }
    private void handleClick(Player p,org.bukkit.inventory.Inventory top,int slot,org.bukkit.event.inventory.ClickType click,org.bukkit.event.inventory.InventoryAction action) {


        if(top.getHolder() instanceof MenuHolder) {

            if(action.equals(NOTHING) || action.equals(UNKNOWN)) {
                return;
            }


            //如果点击是空格子就取消事件
            if(top.getItem(slot)==null) return;
            {
                if(ItemEditer.hasWkKitTag(top.getItem(slot))) {
                    String kitname = ItemEditer.getWkKitTagValue(top.getItem(slot));
                    Kit kit = Kit.getKit(kitname);if(kit==null) return;

                    // 如果是右键则预览礼包
                    if(click.isRightClick()) {
                        new KitInfo().getKitInfo(kitname, p);
                        return;
                    }

                    // 尝试领取礼包
                    MenuHolder menuholder = (MenuHolder) top.getHolder();
                    new KitGetter().getKit(kit, p, menuholder.getMenuname());
                }
            }

            //领取物品后是否关闭GUI
            if(WkKit.getWkKit().getKitConfig().getBoolean("GUI.ClickClose")) {
                p.closeInventory();
            }else {
                MenuHolder menuholder = (MenuHolder) top.getHolder();
                String menuname = menuholder.getMenuname();
                // 使用任务延迟刷新菜单，确保数据已保存且客户端状态稳定
                new MenuOpenner().openMenu(menuname,p);
            }
        }

    }
}
