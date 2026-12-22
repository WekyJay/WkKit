package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.invholder.EditKitHolder;
import cn.wekyjay.www.wkkit.kit.Kit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class Compensation {
    public static final String ID = "Maintenance20261208";
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Shanghai"));

    private Compensation() {}

    public static String format(Instant time) {
        return time == null ? "未设置" : DISPLAY.format(time);
    }

    public static ItemStack button(Kit kit, boolean armed) {
        var icon = new ItemStack(armed ? Material.LIME_DYE : Material.CLOCK);
        var meta = icon.getItemMeta();
        meta.setDisplayName(armed ? "§a§l右键确认全服重领" : "§6§l刷新补偿 §e· §f全服重领");
        meta.setLore(List.of(
                "§7本轮截止（北京时间）", "§f" + format(kit.claimUntil()),
                "§7刷新后每人可领 §e1 次§7，限 §e72 小时",
                "§7未用次数不累加，奖励以当前保存内容为准",
                armed ? "§a15 秒内右键确认 §8· §7关闭取消" : "§e左键准备刷新"));
        icon.setItemMeta(meta);
        return icon;
    }

    public static void click(Player player, Inventory inventory, ClickType click) {
        var plugin = WkKit.getWkKit();
        if (!player.isOp() || !plugin.kitReady() || plugin.reloading()) return;
        Kit kit = Kit.getKit(ID);
        if (kit == null || kit.claimUntil() == null || !kit.auditIp()
                || !Integer.valueOf(1).equals(kit.getTimes()) || kit.isNoRefreshFirst()) {
            player.sendMessage("§e请核对补偿礼包的截止时间、审计、领取次数 1 和首次免等待设置。");
            return;
        }
        var holder = (EditKitHolder) inventory.getHolder();
        if (click == ClickType.LEFT) {
            holder.arm(kit.claimUntil());
            inventory.setItem(40, button(kit, true));
        } else if (click == ClickType.RIGHT) {
            Instant expected = holder.consume();
            inventory.setItem(40, button(kit, false));
            if (!kit.claimUntil().equals(expected)) {
                player.sendMessage("§e请先左键准备刷新，再于 15 秒内右键确认。");
                return;
            }
            plugin.backend().reopenCompensation(player, expected);
        }
    }
}
