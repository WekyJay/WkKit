package cn.wekyjay.www.wkkit.kit;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.util.ExceptionHandler;
import cn.wekyjay.www.wkkit.config.ConfigManager;
import cn.wekyjay.www.wkkit.mysql.KitDataStore;
import cn.wekyjay.www.wkkit.util.ExceptionHandler;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class KitGroupManager{
	public KitGroupManager() {}
	public KitGroupManager(String groupname) {
		if (ConfigManager.getKitconfig().isDatabaseMode()) {
			if (!contains(groupname)) {
				File virtualFile = new File(groupname + ".yml");
				YamlConfiguration config = new YamlConfiguration();
				ConfigManager.getKitconfig().getFileList().add(virtualFile);
				ConfigManager.getKitconfig().getFileConfigMap().put(virtualFile.getName(), config);
				if(city.jiujiu.tool.kit.TaskScheduler.onIO()) KitDataStore.putGroup(groupname);else city.jiujiu.tool.kit.TaskScheduler.runTaskAsynchronously(() -> KitDataStore.putGroup(groupname));
			}
			return;
		}
		File file = new File(WkKit.getWkKit().getKitDataFolder().getAbsolutePath() + File.separator + "Kits" + File.separator + groupname + ".yml");
		if(!file.exists()) {
			try {
				file.createNewFile();
				ConfigManager.getKitconfig().getFileList().add(file);
				ConfigManager.getKitconfig().getFileConfigMap().put(file.getName(),YamlConfiguration.loadConfiguration(file));
			} catch (IOException e) {
				ExceptionHandler.handle("未知操作", e);
			}
		}
	}
	
	/**
	 * 获取目前存在的礼包组
	 * @return
	 */
	public static List<String> getGroups() {
		int num = ConfigManager.getKitconfig().getFileList().size();
		List<String> groups = new ArrayList<>();
		for(int i = 0; i < num; i++) {
			String filename = ConfigManager.getKitconfig().getFileList().get(i).getName();
			groups.add(filename.endsWith(".yml") ? filename.substring(0, filename.length() - 4) : filename);
		}
		return groups;
	}
	
	/**
	 * 判断是否存在该配置文件
	 * @param GroupName
	 * @return
	 */
	public static Boolean contains(String GroupName) {
		String filename = GroupName + ".yml";
		return ConfigManager.getKitconfig().getFileConfigMap().containsKey(filename);
	}
	
	/**
	 * 获得礼包组的配置文件
	 * @param GroupName
	 * @return FileConfiguration
	 */
	public static FileConfiguration getGroup(String GroupName) {
		return ConfigManager.getKitconfig().getFileConfigMap().get(GroupName + ".yml");
	}
	
	/**
	 * 获取一个礼包组里的所有礼包名
	 * @param GroupName
	 * @return
	 */
	public static List<String> getGroupKits(String GroupName) {
		List<String> list = new ArrayList<String>();
		if (ConfigManager.getKitconfig().getFileConfigMap().isEmpty()) return list;
		FileConfiguration config = ConfigManager.getKitconfig().getFileConfigMap().get(GroupName + ".yml");
		if (config != null) {
			list.addAll(config.getKeys(false));
		}
		return list;
	}
	
	/**
	 * 转移礼包到另外一个组
	 * @param kit
	 * @param GroupName
	 */
    public static void toGroup(Kit kit,String group) {
        city.jiujiu.tool.kit.TaskScheduler.requireIO();
        if(kit==null || !contains(group)) throw new IllegalArgumentException("礼包或目标组不存在");
        var yaml=new YamlConfiguration();yaml.createSection(kit.getKitname(),kit.getConfigurationSection().getValues(true));
        KitDataStore.putKit(kit.getKitname(),group,yaml.saveToString());
    }

	/**
	 * 给定的礼包获取所在的礼包组
	 * @param kit
	 * @return
	 */
	public static String getContainName(Kit kit) {
		List<String> list = getGroups();
		for(String groupname : list) {
			if(getGroupKits(groupname).contains(kit.getKitname())) {
				return groupname;
			}
		}
		return null;
		
	}
}
