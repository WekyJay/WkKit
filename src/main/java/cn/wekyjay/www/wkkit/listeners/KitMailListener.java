package cn.wekyjay.www.wkkit.listeners;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.api.PlayersReceiveKitEvent;
import cn.wekyjay.www.wkkit.api.ReceiveType;
import cn.wekyjay.www.wkkit.command.KitMail;
import cn.wekyjay.www.wkkit.config.LangConfigLoader;
import cn.wekyjay.www.wkkit.invholder.MailHolder;
import cn.wekyjay.www.wkkit.kit.Kit;
import cn.wekyjay.www.wkkit.tool.ItemEditer;
import cn.wekyjay.www.wkkit.tool.WKTool;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

import static org.bukkit.event.inventory.InventoryAction.NOTHING;
import static org.bukkit.event.inventory.InventoryAction.UNKNOWN;

public class KitMailListener implements Listener {
    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        String firstPageTitle = WKTool.replacePlaceholder("page", "1", LangConfigLoader.getString("GUI_PAGETITLE"));
        String title = WKTool.getEventInvTitle(event);
        if (title.equals(LangConfigLoader.getString("KITMAIL_TITLE"))
                || title.equals(LangConfigLoader.getString("KITMAIL_TITLE") + " - " + firstPageTitle)) {
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MailHolder)) return;
        event.setCancelled(true);
        if (event.getRawSlot()<0 || event.getRawSlot()>=event.getInventory().getSize()) return;
        Player actor=(Player)event.getWhoClicked();
        var top=event.getInventory();int slot=event.getRawSlot();var action=event.getAction();
        WkKit.getWkKit().forPlayer(actor,"gui:MailHolder",() -> {
            if(actor.getOpenInventory().getTopInventory()==top) handleClick(actor,top,slot,action);
        });
    }
    private void handleClick(Player player,org.bukkit.inventory.Inventory top,int slot,org.bukkit.event.inventory.InventoryAction action) {

        if (!(top.getHolder() instanceof MailHolder)) {
            return;
        }


        if (action == NOTHING || action == UNKNOWN) return;


        String playerName = player.getName();
        ItemStack clicked = top.getItem(slot);

        if (slot > 8 && slot < 45
                && clicked != null && ItemEditer.hasWkKitTag(clicked)) {
            String kitName = ItemEditer.getWkKitTagValue(clicked);
            boolean fullyClaimed = claimMailStack(player, playerName, kitName, clicked);
            if (!fullyClaimed) sendInventorySpaceMessage(player);
            refreshMailbox(player);
            return;
        }

        if (slot == 52) {
            boolean fullyClaimed = true;
            for (ItemStack item : top.getContents()) {
                if (item != null && ItemEditer.hasWkKitTag(item)) {
                    String kitName = ItemEditer.getWkKitTagValue(item);
                    if (!claimMailStack(player, playerName, kitName, item)) fullyClaimed = false;
                }
            }
            if (!fullyClaimed) sendInventorySpaceMessage(player);
            refreshMailbox(player);
            return;
        }

        if ((slot == 48 || slot == 50) && clicked != null && clicked.hasItemMeta()) {
            String displayName = clicked.getItemMeta().getDisplayName();
            int page = ((MailHolder) top.getHolder()).getPage();
            if (displayName.equals(LangConfigLoader.getString("NEXT_PAGE"))) page++;
            else if (displayName.equals(LangConfigLoader.getString("PREVIOUS_PAGE"))) page--;
            else return;
            new KitMail().openKitMail(player, Math.max(1, page));
        }
    }

    /** Deliver one displayed stack and subtract only the amount accepted by the inventory. */
    private boolean claimMailStack(Player player, String playerName, String kitName, ItemStack mailStack) {
        Kit kit = Kit.getKit(kitName);
        if (kit == null) return false;

        PlayersReceiveKitEvent receiveEvent = new PlayersReceiveKitEvent(player, kit, ReceiveType.MAIL);
        Bukkit.getPluginManager().callEvent(receiveEvent);
        if (receiveEvent.isCancelled()) return false;

        int available=WkKit.getPlayerData().getMailKitNum(playerName,kitName);
        int requested=Math.min(available,mailStack.getAmount());
        if(requested<=0) return true;
        ItemStack actual=kit.getKitItem(); actual.setAmount(requested);
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(actual);
        int notAdded = leftovers.values().stream().mapToInt(ItemStack::getAmount).sum();
        int delivered = requested - notAdded;
        if (delivered > 0) {
            Integer mailCount = WkKit.getPlayerData().getMailKitNum(playerName, kitName);
            int remaining = Math.max(0, (mailCount == null ? 0 : mailCount) - delivered);
            if (remaining == 0) {
                WkKit.getPlayerData().delMailToFile(playerName, kitName);
            } else {
                WkKit.getPlayerData().setMailNum(playerName, kitName, remaining);
            }
        }
        return notAdded == 0;
    }

    private void refreshMailbox(Player player) {
        player.closeInventory();
        new KitMail().openKitMail(player, 1);
    }

    private void sendInventorySpaceMessage(Player player) {
        player.sendMessage(LangConfigLoader.getStringWithPrefix("KIT_GET_FAILED", ChatColor.YELLOW));
    }
}
