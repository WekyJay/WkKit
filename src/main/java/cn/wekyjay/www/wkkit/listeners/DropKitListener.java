package cn.wekyjay.www.wkkit.listeners;

import city.jiujiu.tool.kit.PlayerCommands;
import cn.wekyjay.www.wkkit.config.LangConfigLoader;
import cn.wekyjay.www.wkkit.hook.MythicMobsHooker;
import cn.wekyjay.www.wkkit.kit.Kit;
import cn.wekyjay.www.wkkit.tool.ItemEditer;
import cn.wekyjay.www.wkkit.tool.WKTool;
import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.List;

public class DropKitListener implements Listener{

    @EventHandler public void onPlayerClickKit(PlayerInteractEvent e) {
        if(e.getHand()!=EquipmentSlot.HAND || !ItemEditer.hasWkKitTag(e.getItem()) || (e.getAction()!=Action.RIGHT_CLICK_BLOCK && e.getAction()!=Action.RIGHT_CLICK_AIR)) return;
        e.setCancelled(true);var player=e.getPlayer();String name=ItemEditer.getWkKitTagValue(e.getItem());int slot=player.getInventory().getHeldItemSlot();
        cn.wekyjay.www.wkkit.WkKit.getWkKit().forPlayer(player,"physical:"+name,() -> {
            var hand=player.getInventory().getItemInMainHand();
            if(player.getInventory().getHeldItemSlot()!=slot || !name.equals(ItemEditer.getWkKitTagValue(hand))) return;
            Kit kit=Kit.getKit(name);if(kit==null) {player.sendMessage("§c这个礼包已不存在，请联系管理员。");return;}
            if(kit.getPermission()!=null && !player.hasPermission(kit.getPermission())) {player.sendMessage("§c没有领取权限。");return;}
            var data=cn.wekyjay.www.wkkit.WkKit.getPlayerData();String key="@physical:"+java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String until=data.getKitData(player.getName(),key);
            if(until!=null && Long.parseLong(until)>System.currentTimeMillis()) {player.sendMessage("§e实体礼包冷却中，请稍后领取。");return;}
            if(!WKTool.hasSpace(player,kit)) {player.sendMessage("§e背包空间不足，礼包未消耗。");return;}
            if(cn.wekyjay.www.wkkit.api.PlayersReceiveKitEvent.callEvent(player,kit,cn.wekyjay.www.wkkit.api.ReceiveType.GET).isCancelled()) return;
            // Validate all deterministic conditions before the first external effect.
            var getter=new cn.wekyjay.www.wkkit.kit.KitGetter();
            if(kit.getVault()!=null && kit.getVault()>0 && !getter.runVault(kit,player)) return;
            data.setKitToFile(player.getName(),key,Long.toString(System.currentTimeMillis()+Math.max(0,kit.getDelay()==null ? 0L : kit.getDelay().longValue())*1000L),-1);
            hand.setAmount(hand.getAmount()-1);player.getInventory().setItemInMainHand(hand);
            WKTool.addItem(player,kit.getItemStacks());
            if(kit.getCommands()!=null) getter.runCommands(kit,player);
            if(kit.getMythicMobs()!=null) getter.runMythicMobs(kit,player);
            player.sendMessage("§a礼包领取成功。");
        });
    }

	//检测是否是礼包，否则不可以放置
	@EventHandler
	public void blockPlace(BlockPlaceEvent e) {
		// 检测手中的物品是否为空
		if(e.getItemInHand().getAmount() > 0) {
			if(ItemEditer.hasWkKitTag(e.getItemInHand())) {
				e.setCancelled(true);
			}
		}
	}
	
	//检测死亡的实体是否是可掉落指定礼包的实体，是的话就掉落指定礼包
	@EventHandler
	public void onEntityDeath(EntityDeathEvent e) {
		List<Kit> kits = Kit.getKits();
		
		Iterator<Kit> it = kits.iterator();
		while(it.hasNext()) {
			Kit kit = it.next();
			if(kit.getDrop() != null) {
				List<String> droplist = kit.getDrop();
				for(int i = 0; i < droplist.size(); i++) {
					String[] s = droplist.get(i).split("->");
					if(s.length == 2) { // 防止因为配置错误而报错
						String ename = s[0];
						float f;try {f=Float.parseFloat(s[1]);}catch(NumberFormatException invalid) {continue;}
                            if(!Float.isFinite(f) || f<0 || f>1) continue;
						double d = Math.random();
						if(e.getEntity().getName().equals(ename) && d <= f) {
							e.getDrops().add(kit.getKitItem());
							
						}
					}
				}
			}
		}
		return;
	}
}
