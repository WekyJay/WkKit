package cn.wekyjay.www.wkkit.config;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.kit.Kit;
import cn.wekyjay.www.wkkit.kit.KitGroupManager;
import cn.wekyjay.www.wkkit.mysql.KitDataStore;
import cn.wekyjay.www.wkkit.mysql.MySQLManager;
import cn.wekyjay.www.wkkit.mysql.entity.KitGroupRecord;
import cn.wekyjay.www.wkkit.mysql.entity.KitRecord;
import cn.wekyjay.www.wkkit.util.ExceptionHandler;
import city.jiujiu.tool.internal.nbtapi.NBTContainer;
import city.jiujiu.tool.internal.nbtapi.NBTItem;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class KitConfigLoader{
	private List<File> fileList = new java.util.concurrent.CopyOnWriteArrayList<>();
	private Map<String, FileConfiguration> fileConfigMap = new java.util.concurrent.ConcurrentHashMap<>();
	private List<Kit> kits = new java.util.concurrent.CopyOnWriteArrayList<Kit>();

	protected KitConfigLoader() {}
	
	public List<Kit> getKitsList(){
		return kits;
	}
	
	public List<File> getFileList() {
		return fileList;
	}
	
	public Map<String, FileConfiguration> getFileConfigMap() {
		return fileConfigMap;
	}
	
	/**
	 * 加载文件夹中的配置文件
	 */
	public void loadConfig() {
		fileList.clear();
		fileConfigMap.clear();
		kits.clear();
		if (isDatabaseMode()) {
			loadDatabaseConfig();
			readKitConfig();
			return;
		}
		String path = WkKit.getWkKit().getKitDataFolder().getAbsolutePath() + File.separator + "Kits";
		File[] ff = new File(path).listFiles();
		if (ff == null) return;
		 for(File fs : ff) {
			 if(fs.isFile() && fs.getName().endsWith(".yml")) {
				 fileList.add(fs);
				 fileConfigMap.put(fs.getName(),YamlConfiguration.loadConfiguration(fs));
			 }
		 }
		 readKitConfig(); 
	}

	public boolean isDatabaseMode() {
		return MySQLManager.isDatabaseConfigured() && MySQLManager.get().isReady();
	}

	private void loadDatabaseConfig() {
		for (KitGroupRecord row : KitDataStore.allGroups()) {
			File virtualFile = new File(row.getName() + ".yml");
			YamlConfiguration config = new YamlConfiguration();
			for (KitRecord kit : KitDataStore.kitsInGroup(row.getId())) {
				try {
					YamlConfiguration kitYaml = new YamlConfiguration();
					kitYaml.loadFromString(kit.getConfig());
					ConfigurationSection section = kitYaml.getConfigurationSection(kit.getKitname());
					if (section != null) config.createSection(kit.getKitname(), section.getValues(true));
				} catch (Exception e) { ExceptionHandler.handle("加载数据库礼包 " + kit.getKitname(), e); }
			}
			fileList.add(virtualFile);
			fileConfigMap.put(virtualFile.getName(), config);
		}
	}

	/** Import legacy group snapshots and YAML kits; database kits with duplicate names remain authoritative. */
	public void importYamlToDatabase() throws Exception {
        try(var c=cn.wekyjay.www.wkkit.tool.Druid.getConnection();var q=c.prepareStatement("SELECT `value` FROM "+MySQLManager.getTablePrefix()+"storage_meta WHERE `key`='kit_yaml_imported'" );var r=q.executeQuery()) {
            if(r.next() && "true".equals(r.getString(1))) return;
        }
		Map<String, String> legacySnapshots = MySQLManager.get().getLegacyGroupConfigs();
		for (KitGroupRecord existing : KitDataStore.allGroups()) {
			String legacyConfig = legacySnapshots.get(existing.getName());
			if (legacyConfig == null || legacyConfig.trim().isEmpty()) continue;
			YamlConfiguration snapshot = new YamlConfiguration();
			snapshot.loadFromString(legacyConfig);
			File virtualFile = new File(existing.getName() + ".yml");
			KitDataStore.importYamlGroup(existing.getName(), getKitRows(virtualFile, snapshot));
		}
		for (File file : fileList) {
			FileConfiguration config = fileConfigMap.get(file.getName());
			if (config == null) continue;
			List<KitRecord> rows = new ArrayList<>();
			for (String kitName : config.getKeys(false)) {
				ConfigurationSection section = config.getConfigurationSection(kitName);
				if (section == null) continue;
				YamlConfiguration kitYaml = new YamlConfiguration();
				kitYaml.createSection(kitName, section.getValues(true));
				KitRecord row = new KitRecord(); row.setKitname(kitName); row.setConfig(kitYaml.saveToString());
				rows.add(row);
			}
			KitDataStore.importYamlGroup(groupName(file), rows);
		}
        try(var c=cn.wekyjay.www.wkkit.tool.Druid.getConnection();var q=c.prepareStatement((MySQLManager.get().isSQLite() ? "INSERT OR IGNORE" : "INSERT IGNORE")+" INTO "+MySQLManager.getTablePrefix()+"storage_meta (`key`,`value`) VALUES ('kit_yaml_imported','true')")) {q.executeUpdate();}

	}

	private String groupName(File file) { return file.getName().substring(0, file.getName().length() - 4); }

	private List<KitRecord> getKitRows(File file, FileConfiguration config) {
		List<KitRecord> rows = new ArrayList<>();
		for (String kitName : config.getKeys(false)) {
			ConfigurationSection section = config.getConfigurationSection(kitName);
			if (section == null) continue;
			YamlConfiguration kitYaml = new YamlConfiguration();
			kitYaml.createSection(kitName, section.getValues(true));
			KitRecord row = new KitRecord(); row.setKitname(kitName); row.setConfig(kitYaml.saveToString());
			rows.add(row);
		}
		return rows;
	}

	
	/**
	 * 返回存在该路径的文件名
	 * @param path
	 * @return
	 */
	public String getContainsFilename(String path) {
		for(File fl : fileList) {
			if(fileConfigMap.get(fl.getName()).contains(path)) {
				return fl.getName();
			}
		}
		return null;
	}
	
	/**
	 * 返回存在该路径的文件
	 * @param path
	 * @return
	 */
	public File getContainsFile(String path) {
		for(File fl : fileList) {
			if(fileConfigMap.get(fl.getName()).contains(path)) {
				return fl;
			}
		}
		return null;
	}
	
	
	/**
	 * 判断是否存在该路径
	 * @param path
	 * @return
	 */
	public Boolean contains(String path) {
		for(File fl : fileList) {
			if(fileConfigMap.get(fl.getName()).contains(path)) {
				return true;
			}
		}
		return false;
	}
	
	
	/**
	 * 文件名返回对象
	 * @param filename
	 * @return
	 */
	public  FileConfiguration getConfig(String filename) {
		return fileConfigMap.get(filename);
	}
	/**
	 * 路径返回对象
	 * @param path
	 * @return
	 */
	public  FileConfiguration getConfigWithPath(String path) {
		String filename = getContainsFilename(path);
		// A new optional property belongs to the file already containing its kit.
		// contains(path) alone cannot locate fields that the editor is adding for the first time.
		if (filename == null && path.contains(".")) {
			filename = getContainsFilename(path.substring(0, path.indexOf('.')));
		}
		return filename == null ? null : fileConfigMap.get(filename);
	}
	
	/**
	 * 获得文件中的存在的礼包名
	 * @return List<String>
	 */
	public  List<String> getKits() {
		List<String> list = new ArrayList<>();
		for(File fl : fileList) {
			Set<String> set = fileConfigMap.get(fl.getName()).getKeys(false);
			for(String key : set) {
				if(!list.contains(key)) {
					list.add(key);
				}
			}
		}
		return list;
	}
	
	/**
	 * 判断是否存在重复的礼包，并且返回值。
	 * @return int
	 */
	public  int checkRepeatKits() {
		List<String> list = new ArrayList<>();
		int num = 0;
		for(File fl : fileList) {
			Set<String> set = fileConfigMap.get(fl.getName()).getKeys(false);
			for(String key : set) {
				if(!list.contains(key)) {
					list.add(key);
				}else {
					Bukkit.getLogger().warning(LangConfigLoader.getString("CONTAIN_REPEAT_KIT") + key);
					num++;
				}
			}
		}
		return num;
	}

	/**
	 * 读取配置中存在的礼包,并检测有效性
	 */
	public void readKitConfig() {
		kits.clear(); // 清空旧数据
		Set<String> loadedKits = new HashSet<>();

		for (File file : fileList) {
			FileConfiguration config = fileConfigMap.get(file.getName());
			for (String kitname : config.getKeys(false)) {
				if(kits.size()>=2048) throw new IllegalArgumentException("礼包总数超过2048上限");
                if(!kitname.matches("[\\p{L}\\p{N}_-]{1,48}")) throw new IllegalArgumentException("非法礼包ID："+kitname);
                if (loadedKits.contains(kitname)) {
					Bukkit.getLogger().warning("[WkKit] 跳过重复定义的礼包: " + kitname + " (位于文件: " + file.getName() + ")");
					continue;
				}
				
				ConfigurationSection section = config.getConfigurationSection(kitname);
				if (section == null) continue;

				String displayName = section.getString("Name");
				String icon = section.getString("Icon");
				
				if (displayName == null || icon == null) {
					Bukkit.getLogger().warning("[WkKit] 礼包 " + kitname + " 缺少必要的 Name 或 Icon 属性，加载失败。");
					continue;
				}

				if(section.getInt("Times",-1)<-1 || section.getInt("Times",-1)>32767 || section.getInt("Delay",0)<0 || section.getInt("Delay",0)>31536000 || section.getInt("Vault",0)<0) throw new IllegalArgumentException("礼包数值越界："+kitname);
                if(section.contains("DoCron") && !section.getString("DoCron","").isBlank()) cn.wekyjay.www.wkkit.tool.CronManager.getNextExecution(section.getString("DoCron"));
                List<String> itemNBT = section.getStringList("Item");
                if(itemNBT.size()>36) throw new IllegalArgumentException("单礼包最多36项物品："+kitname);
				ItemStack[] itemStack = new ItemStack[itemNBT.size()];
				int num = 0;
				for (String nbt : itemNBT) {
					try {
						NBTContainer c = new NBTContainer(nbt);
						itemStack[num] = NBTItem.convertNBTtoItem(c);
					} catch (Exception e) {
						throw new IllegalArgumentException("礼包NBT解析失败："+kitname,e);
					}
					num++;
				}
				
				// 创建 Kit 对象并保存
				new Kit(kitname, displayName, icon, itemStack, section);
				loadedKits.add(kitname);
			}
		}
	}
	
	// 封装BukkitAPI的方法
	public  String getString(String path) {
		if(this.contains(path)) {
			return getConfigWithPath(path).getString(path);
		}
		return null;
	}
	public  List<String> getStringList(String path) {
		return getConfigWithPath(path).getStringList(path);
		
	}
	public  int getInt(String path) {
		return getConfigWithPath(path).getInt(path);
		
	}
	public  long getLong(String path) {
		return getConfigWithPath(path).getLong(path);
		
	}
	public  Boolean getBoolean(String path) {
		return getConfigWithPath(path).getBoolean(path);
		
	}
	public synchronized void set(String path,Object value) {
		getConfigWithPath(path).set(path, value);
	}
	/**
	 * 添加一段信息到指定路径，如果没有该路径就默认创建一个文件存放信息
	 * @param path
	 * @param value
	 * @param def
	 */
	public synchronized void set(String path,Object value,String filename) {
		if(getConfigWithPath(path) == null) {
			File file = new File(WkKit.getWkKit().getKitDataFolder().getAbsolutePath() + File.separator + "Kits" + File.separator + filename + ".yml");
			if (isDatabaseMode()) {
				file = new File(filename + ".yml");
				if (!fileConfigMap.containsKey(file.getName())) {
					YamlConfiguration config = new YamlConfiguration();
					fileList.add(file);
					fileConfigMap.put(file.getName(), config);
					city.jiujiu.tool.kit.TaskScheduler.runTaskAsynchronously(() -> KitDataStore.putGroup(filename));
				}
			} else if(!file.exists()) {try {
				file.createNewFile();
				new KitGroupManager(filename);
				fileConfigMap.put(file.getName(),YamlConfiguration.loadConfiguration(file));
			} catch (IOException e) {
				ExceptionHandler.handle("未知操作", e);
			}}
			getConfig(file.getName()).set(path, value);
		}else {
			getConfigWithPath(path).set(path, value);
		}
		
	}

	
    public synchronized void save(String filename) throws IOException {
        FileConfiguration config=getConfig(filename);if(config==null) return;
        File file=new File(filename);String name=groupName(file);
        if(isDatabaseMode()) {
            List<KitRecord> rows=getKitRows(file,config);
            if(city.jiujiu.tool.kit.TaskScheduler.onIO()) KitDataStore.saveGroup(name,rows);
            else city.jiujiu.tool.kit.TaskScheduler.runTaskAsynchronously(() -> {
                // A queued editor save can have captured the previous round before the IO transaction.
                for (KitRecord row : rows) {
                    if (!city.jiujiu.tool.kit.Compensation.ID.equals(row.getKitname())) continue;
                    Kit current = Kit.getKit(row.getKitname());
                    if (current == null || current.claimUntil() == null) continue;
                    var snapshot = new YamlConfiguration();
                    try {
                        snapshot.loadFromString(row.getConfig());
                    } catch (org.bukkit.configuration.InvalidConfigurationException error) {
                        throw new IllegalStateException("补偿配置无法解析", error);
                    }
                    snapshot.set(row.getKitname() + ".ClaimUntil", current.claimUntil().toString());
                    row.setConfig(snapshot.saveToString());
                }
                KitDataStore.saveGroup(name, rows);
            });
        } else cn.wekyjay.www.wkkit.data.YamlSaveQueue.schedule(config,new File(WkKit.kitFile,filename));
    }
}
