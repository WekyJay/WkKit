package cn.wekyjay.www.wkkit.tool;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.config.LangConfigLoader;
import cn.wekyjay.www.wkkit.config.MenuConfigLoader;
import cn.wekyjay.www.wkkit.kit.Kit;
import cn.wekyjay.www.wkkit.tool.items.PlayerHead;
import city.jiujiu.tool.internal.nbtapi.NBT;
import city.jiujiu.tool.internal.nbtapi.iface.ReadWriteNBT;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WKTool{


	
	/**
	 * 判断是否有足够的空间领取指定的礼包
	 * @param p
	 * @param kit
	 * @return
	 */
    public static boolean hasSpace(Player p,Kit kit) {return hasSpace(p,kit.getItemStacks());}
    public static boolean hasSpace(Player p,ItemStack... items) {
        var inv=p.getInventory();var storage=java.util.Arrays.stream(inv.getStorageContents()).map(i -> i==null ? null : i.clone()).toArray(ItemStack[]::new);
        ItemStack[] armor=java.util.Arrays.stream(inv.getArmorContents()).map(i -> i==null ? null : i.clone()).toArray(ItemStack[]::new);
        if(items==null) return true;
        for(ItemStack template:items) {
            if(template==null || template.getType().isAir()) continue;
            int amount=template.getAmount(),slot=armorSlot(template);
            if(WkKit.getWkKit().getKitConfig().getBoolean("Default.AutoEquipment") && slot>=0 && (armor[slot]==null || armor[slot].getType().isAir())) {armor[slot]=template.clone();if(--amount==0) continue;}
            int max=Math.min(inv.getMaxStackSize(),template.getMaxStackSize());
            for(ItemStack current:storage) if(current!=null && current.isSimilar(template)) {int n=Math.min(amount,Math.max(0,max-current.getAmount()));current.setAmount(current.getAmount()+n);amount-=n;}
            for(int i=0;i<storage.length && amount>0;i++) if(storage[i]==null || storage[i].getType().isAir()) {storage[i]=template.clone();int n=Math.min(amount,max);storage[i].setAmount(n);amount-=n;}
            if(amount>0) return false;
        }
        return true;
    }
    private static int armorSlot(ItemStack item) {String type=item.getType().name();return type.endsWith("_BOOTS") ? 0 : type.endsWith("_LEGGINGS") ? 1 : type.endsWith("_CHESTPLATE") ? 2 : type.endsWith("_HELMET") ? 3 : -1;}

	/**
	 * 判断是否有足够的空间领取足够多数量的物品
	 * @return
	 */
	public static boolean hasSpace(Player p,int num) {
		int nullNum = 0;
		int ItemNum = num;
		//计算出背包有多少空间
		for(int i = 0;i < 36; i++) {
			try {
				p.getInventory().getItem(i).getType();
			}catch(NullPointerException e) {
				nullNum += 1;
			}
		}
		if(nullNum >= ItemNum) {
			return true;
		}else {
			return false;
		}
	}

	/**
	 * 添加物品至玩家背包
	 * @param itemStack
	 * @param player
	 */
    public static void addItem(ItemStack template,Player p) {
        if(template==null || template.getType().isAir()) return;
        ItemStack item=template.clone();int slot=armorSlot(item);
        var armor=p.getInventory().getArmorContents();
        if(WkKit.getWkKit().getKitConfig().getBoolean("Default.AutoEquipment") && slot>=0 && (armor[slot]==null || armor[slot].getType().isAir())) {
            armor[slot]=item.clone();armor[slot].setAmount(1);p.getInventory().setArmorContents(armor);item.setAmount(item.getAmount()-1);
        }
        if(item.getAmount()>0 && !p.getInventory().addItem(item).isEmpty()) throw new IllegalStateException("背包容量发生变化，保留未决凭据供核查");
    }

	public static void addItem(Player player,ItemStack...itemStack){
		for (int i = 0;i<itemStack.length;i++){
			addItem(itemStack[i],player);
		}
	}
	/**
	 * 更改占位符为指定的值
	 * @param key 占位符的key(不加{})
	 * @param value 要替换的值
	 * @param msg 要替换的消息段
	 * @return
	 */
	public static String replacePlaceholder(String key,String value,String msg) {
	    msg = msg.replace("{"+ key +"}", value);
		return msg;
		
	}
	/**
	 * NBT转换成头颅
	 * @param skullnbt
	 * @return ItemStack
	 */
	public static ItemStack nbtCovertoSkull(String skullnbt) {
		ItemStack head = PlayerHead.DEFAULT.getItemStack();//新建一个头颅物品
		NBT.modify(head, nbt -> {
			nbt.mergeCompound(NBT.parseNBT(skullnbt));
		});
		// 如需设置显示名和lore，请在此处获取ItemMeta并设置
	    return head;
	}
	public static ReadWriteNBT getItemNBT(ItemStack is) {
		if(is == null) {
			return null;
		}else {
			return NBT.itemStackToNBT(is);
		}
	}
	
	/**
	 * 获得服务器所有玩家的名字（包括离线）
	 * @return
	 */
    public static List<String> getPlayerNames() {
        return WkKit.getWkKit().backend()==null ? java.util.List.of() : WkKit.getWkKit().backend().knownPreview();
    }

	/**
	 * 将一段文字加上前插件前缀
	 * @param text
	 * @return
	 */
	public static String ofTextWithPrefix(String text) {
		String msg = LangConfigLoader.getString("Prefix");
		return ChatColor.translateAlternateColorCodes('&', msg+ " " + text) ;
	}

	/**
	 * 将语言文件中的文字加上前插件前缀
	 * @param msgname
	 * @return
	 */
	public static String getMessageWithPrefix(String msgname) {
		String msg =  LangConfigLoader.getString("Prefix") + " " + LangConfigLoader.getString(msgname);
		return ChatColor.translateAlternateColorCodes('&', msg);
	}
	/**
	 * 获取slot的位置
	 * @param path
	 * @return
	 */
	public static List<Integer> getSlotNum(String path){
		String slotnum = MenuConfigLoader.getString(path);
		List<Integer> list = new ArrayList<>();
		if(slotnum.contains(",")) {// 有分隔符
			for(String s : slotnum.split(",")) {
				if(s.contains("-") && s.split("-").length == 2) {
					String[] s1 = s.split("-");
					int begain = Integer.parseInt(s1[0]);
					int end = Integer.parseInt(s1[1]);
					// 遍历数字区间
					for(int i = begain;i <= end;i++) {
						if(!list.contains(i)) {
							list.add(i);
						}
					}
				}else if(!list.contains(Integer.parseInt(s))) {// 没有数字区间就直接加入
					list.add(Integer.parseInt(s));
				}
			}
		}else {// 没有分隔符
			if(slotnum.contains("-") && slotnum.split("-").length == 2) {
				String[] s1 = slotnum.split("-");
				int begain = Integer.parseInt(s1[0]);
				int end = Integer.parseInt(s1[1]);
				// 遍历数字区间
				for(int i = begain;i <= end;i++) {
					if(!list.contains(i)) {
						list.add(i);
					}
				}
			}else {// 没有数字区间就直接加入
				if(!list.contains(Integer.parseInt(slotnum))) {
					list.add(Integer.parseInt(slotnum));
				}
			}
		}
		return list;
	}
	/**
	 * 获取服务器版本号
	 * @return x.xx.x
	 */
	public static int getVersion() {
		String[] versions = getFullVersion().split("\\.");
		int major = Integer.parseInt(versions[0]);
		return major == 1 && versions.length > 1 ? Integer.parseInt(versions[1]) : major;
	}
	
	/**
	 * 判断文本是否符合正则表达式
	 * @param str
	 * @param pattern
	 * @return
	 */
	public static Boolean ismatche(String str, String pattern) {
		Pattern r = Pattern.compile(pattern);
		Matcher m = r.matcher(str);
		return m.matches();
	}

	/**
	 * 获取指定玩家的头颅
	 * @param offlinePlayer
	 * @return
	 */
	public static ItemStack getPlayerHead(OfflinePlayer offlinePlayer){
		ItemStack is = null;
		int version = getVersion();
		if (version < 13 && version >= 12){
			is = new ItemStack(Material.valueOf("SKULL_ITEM"), 1, (short)3);
			SkullMeta skullMeta = (SkullMeta) is.getItemMeta();
			skullMeta.setOwningPlayer(offlinePlayer);
			is.setItemMeta(skullMeta);
		}else if (version < 12){
			is = new ItemStack(Material.valueOf("SKULL_ITEM"), 1, (short)3);
			SkullMeta skullMeta = (SkullMeta) is.getItemMeta();
			skullMeta.setOwner(offlinePlayer.getName());
			is.setItemMeta(skullMeta);
		}else {
			is =new ItemStack(Material.PLAYER_HEAD);
			SkullMeta skullMeta = (SkullMeta) is.getItemMeta();
			skullMeta.setOwningPlayer(offlinePlayer);
			is.setItemMeta(skullMeta);
		}

		return is;
	}

	/**
	 * 问题修复：Found class org.bukkit.inventory.InventoryView, but interface was expected
	 * 由于在1.20.6之后InventoryView变为一个接口，在这之前它是一个类。
	 * 所以现在需要使用反射的方式来兼容。
	 * @param event inv容器
	 * @return 和传入事件相关的inv容器标题
	 */
	public static String getEventInvTitle(InventoryEvent event) {
        return event.getView().getTitle();
    }

	/**
	 * 问题修复：Found class org.bukkit.inventory.InventoryView, but interface was expected
	 * 由于在1.20.6之后InventoryView变为一个接口，在这之前它是一个类。
	 * 所以现在需要使用反射的方式来兼容。
	 * @param event inv容器
	 * @return 正在查看和改事件相关容器的玩家
	 */
	public static Player getEventInvPlayer(InventoryEvent event) {
        return (Player) event.getView().getPlayer();
    }
	
	/**
	 * 获取完整服务器版本号（如1.21.1）
	 */
	public static String getFullVersion() {
		String bukkitVersion = Bukkit.getBukkitVersion();
		String[] parts = bukkitVersion.split("-");
		return parts[0];
	}

	/** InventoryView changed from a class to an interface in newer Bukkit APIs. */
	public static org.bukkit.inventory.Inventory getOpenTopInventory(Player player) {
        return player.getOpenInventory().getTopInventory();
    }

	/**
	 * 比较两个版本号字符串
	 * @return >0:v1大于v2，<0:v1小于v2，=0:相等
	 */
	public static int compareVersion(String v1, String v2) {
		String[] arr1 = v1.split("\\.");
		String[] arr2 = v2.split("\\.");
		int len = Math.max(arr1.length, arr2.length);
		for (int i = 0; i < len; i++) {
			int n1 = i < arr1.length ? Integer.parseInt(arr1[i]) : 0;
			int n2 = i < arr2.length ? Integer.parseInt(arr2[i]) : 0;
			if (n1 != n2) {
				return n1 - n2;
			}
		}
		return 0;
	}
	
}
