package cn.wekyjay.www.wkkit.kit;


import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.config.ConfigManager;
import cn.wekyjay.www.wkkit.tool.CronManager;
import cn.wekyjay.www.wkkit.tool.WKTool;
import cn.wekyjay.www.wkkit.util.ExceptionHandler;
import city.jiujiu.tool.internal.nbtapi.NBT;
import city.jiujiu.tool.internal.nbtapi.NbtApiException;
import city.jiujiu.tool.internal.nbtapi.iface.ReadWriteNBT;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

public class Kit {
    private volatile String kitname;
    private volatile String displayName;
    private volatile String icon;
    private volatile ItemStack[] itemStack;
    private volatile List<String> commands;
    private volatile List<String> lore;
    private volatile List<String> drop;
    private volatile String permission;
    private volatile String docron;
    private volatile Integer delay;
    private volatile Integer times = -1; // 初始值为-1（无限领取次数）
    private volatile Integer vault;
    private volatile List<String> mythicMobs;
    private volatile boolean noRefreshFirst;
    private volatile java.time.Instant claimUntil;
    private volatile boolean auditIp;
    public boolean claimExpired() { return city.jiujiu.tool.kit.ClaimWindow.expired(claimUntil,java.time.Instant.now()); }
    public java.time.Instant claimUntil() { return claimUntil; }

    public void applyClaimUntil(java.time.Instant deadline) {
        ConfigManager.getKitconfig().set(kitname + ".ClaimUntil", deadline.toString());
        claimUntil = deadline;
    }

    public boolean auditIp() { return auditIp; }
    /**
     * 下次礼包刷新的时间
     */
    private Calendar nextRC;


    public Kit(@NotNull String kitname, @NotNull String displayname, @NotNull String icon, ItemStack[] itemStack, ConfigurationSection section) {
        this.kitname = kitname;
        this.displayName = displayname;
        this.icon = icon;
        this.itemStack = itemStack==null ? new ItemStack[0] : Arrays.stream(itemStack).map(i -> i==null ? null : i.clone()).toArray(ItemStack[]::new);
        this.loadKit(this, section);
    }

    public Kit(@NotNull String kitname, @NotNull String displayname, @NotNull String icon, ItemStack[] itemStack) {
        this(kitname, displayname, icon, itemStack, null);
    }


    public static List<Kit> getKits() {
        return ConfigManager.getKitconfig().getKitsList();
    }

    public static List<String> getKitNames(){
        List<String> list = new ArrayList<String>();
        for(Kit kit : Kit.getKits()) {
            list.add(kit.getKitname());
        }
        return list;
    }


    /**
     * 通过礼包的名字返回Kit，如果没找到就返回null
     * @param kitname
     * @return
     */
    public static Kit getKit(String kitname) {
        for(Kit kit : Kit.getKits()) {
            if(kit.getKitname().equals(kitname)) return kit;
        }
        return null;
    }





    /**
     * 加载礼包
     * @param kit
     * @param section 礼包对应的配置小节，如果为 null 则尝试从文件查找
     */
    public void loadKit(Kit kit, ConfigurationSection section) {
        if (kit.isKit()) {
            String kitname = kit.getKitname();
            if (section == null) {
                section = kit.getConfigurationSection();
            }
            if (section == null) return;

            commands = section.contains("Commands") ? section.getStringList("Commands") : new ArrayList<>();
            lore = section.contains("Lore") ? section.getStringList("Lore") : new ArrayList<>();
            drop = section.contains("Drop") ? section.getStringList("Drop") : new ArrayList<>();
            claimUntil = city.jiujiu.tool.kit.ClaimWindow.parse(section.getString("ClaimUntil", ""));
            auditIp = section.getBoolean("AuditIP", false);
            permission = section.contains("Permission") ? section.getString("Permission") : null;
            delay = section.contains("Delay") ? section.getInt("Delay") : 0;
            times = section.contains("Times") ? section.getInt("Times") : -1;

            String cronValue = section.contains("DoCron") ? section.getString("DoCron") : null;
            docron = (cronValue != null && !cronValue.trim().isEmpty()) ? cronValue : null;

                        noRefreshFirst = section.contains("NoRefreshFirst") && section.getBoolean("NoRefreshFirst");
                        vault = section.contains("Vault") ? section.getInt("Vault") : null;
            mythicMobs = section.contains("MythicMobs") ? section.getStringList("MythicMobs") : new ArrayList<>();

            Kit.getKits().add(kit);
        }
    }

    public void loadKit(Kit kit) {
        this.loadKit(kit, null);
    }

    /**
     * 判断是否是一个有效礼包
     * @return Boolean
     */
    public Boolean isKit() {
        if(displayName != null & icon != null) {
            return true;
        }
        return false;
    }

    /**
     * 获得礼包的ID名(非展示名)
     * @return
     */
    public String getKitname() {
        return kitname;
    }

    /**
     * 判断礼包是否为创建时自动刷新 true为首次创建不刷新
     * @return
     */
    public boolean isNoRefreshFirst() {
        return noRefreshFirst;
    }

    public void setNoRefreshFirst(boolean noRefreshFirst) {
        this.noRefreshFirst = noRefreshFirst;
        ConfigManager.getKitconfig().set(kitname+".NoRefreshFirst", noRefreshFirst);
    }

    // Getter & Setter
    /**
     * 获得该礼包的文件块
     * @return
     */
    public ConfigurationSection getConfigurationSection() {
        String groupname = KitGroupManager.getContainName(this);
        if (groupname == null) return null;
        FileConfiguration groupConfig = KitGroupManager.getGroup(groupname);
        if (groupConfig == null) return null;
        return groupConfig.getConfigurationSection(this.getKitname());
    }

    /**
     * 设置完礼包属性之后一定要记得保存
     * @throws IOException
     */
    public final void saveKitConfig() {
        String groupname = KitGroupManager.getContainName(this);
        if (groupname == null) return;
        try {
            ConfigManager.getKitconfig().save(groupname + ".yml");
        } catch (IOException e) {
            ExceptionHandler.handle("保存礼包配置出错", e);
        }
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName; // 更改栈内存
        ConfigManager.getKitconfig().set(kitname+".Name", displayName);    // 更改文件内存
    }

    public String getPermission() {
        return permission;
    }

    public void setPermission(String permission) {
        this.permission = permission;
        ConfigManager.getKitconfig().set(kitname+".Permission", permission);
    }

    public Integer getTimes() {
        return times;
    }

    public void setTimes(Integer times) {
        this.times = times;
        ConfigManager.getKitconfig().set(kitname+".Times", times);
    }

    public List<String> getCommands() {
        return commands;
    }

    public Integer getVault() {
        return vault;
    }

    public void setVault(Integer vault) {
        this.vault = vault;
        ConfigManager.getKitconfig().set(kitname+".Vault", vault);
    }

    public List<String> getMythicMobs() {
        return mythicMobs;
    }

    public void setMythicMobs(List<String> mythicMobs) {
        this.mythicMobs = mythicMobs;
        ConfigManager.getKitconfig().set(kitname+".MythicMobs", mythicMobs);
    }

    public void setCommands(List<String> commands) {
        this.commands = commands;
        ConfigManager.getKitconfig().set(kitname+".Commands", commands);

    }

    public Integer getDelay() {
        return delay;
    }

    public void setDelay(Integer delay) {
        this.delay = delay;
        ConfigManager.getKitconfig().set(kitname+".Delay", delay);
    }

    public String getDocron() {
        return docron;
    }

    public void setDocron(String docron) {
        this.docron = docron;
        ConfigManager.getKitconfig().set(kitname+".DoCron", docron);
    }

    public List<String> getDrop() {
        return drop;
    }

    public void setDrop(List<String> drop) {
        this.drop = drop;
        ConfigManager.getKitconfig().set(kitname+".Drop", drop);
    }
    public String getIcon() {
        return icon;
    }
    public void setIcon(String icon) {
        this.icon = icon;
        ConfigManager.getKitconfig().set(kitname+".Icon", icon);
    }

    /**
     * 获取礼包的礼品内容
     * @return
     */
    public ItemStack[] getItemStacks() {
        return itemStack==null ? new ItemStack[0] : Arrays.stream(itemStack).map(i -> i==null ? null : i.clone()).toArray(ItemStack[]::new);
    }

    public void setItemStack(ItemStack[] itemStack) {
        this.itemStack = itemStack==null ? new ItemStack[0] : Arrays.stream(itemStack).map(i -> i==null ? null : i.clone()).toArray(ItemStack[]::new);
        List<String> list = new ArrayList<String>();
        for(ItemStack is : itemStack) {
            list.add(NBT.itemStackToNBT(is).toString());
        }
        ConfigManager.getKitconfig().set(kitname+".Item", list);
    }

    public List<String> getLore() {
        return lore;
    }

    public void setLore(List<String> lore) {
        this.lore = lore;
        ConfigManager.getKitconfig().set(kitname+".Lore", lore);
    }

    public Calendar getNextRC() {
        return nextRC;
    }



    /**
     * 重新计算下次礼包的刷新时间
     */
    public void restNextRC() {
        if(docron != null) {
            Calendar cnext = Calendar.getInstance();
            cnext.setTime(CronManager.getNextExecution(this.docron));
            this.nextRC = cnext;
        }
    }

    public Map<String,Object> getFlags() {
        Map<String,Object> kitflags = new LinkedHashMap<>();
        kitflags.put("DisplayName", displayName);
        kitflags.put("Icon", icon);
        kitflags.put("Times", times != null && times >= 0 ? times : null);
        kitflags.put("Delay", delay != null && delay > 0 ? delay : null);
        kitflags.put("Permission", permission);
        kitflags.put("DoCron", docron);
        kitflags.put("Commands", commands != null && !commands.isEmpty() ? commands : null);
        kitflags.put("Lore", lore != null && !lore.isEmpty() ? lore : null);
        kitflags.put("Drop", drop != null && !drop.isEmpty() ? drop : null);
        kitflags.put("Item", itemStack != null && itemStack.length > 0 ? itemStack : null);
        kitflags.put("Vault", vault);
        kitflags.put("NoRefreshFirst", noRefreshFirst ? Boolean.TRUE : null);
        kitflags.put("MythicMobs", mythicMobs != null && !mythicMobs.isEmpty() ? mythicMobs : null);
        return kitflags;
    }

    /**
     * 获得类型为Item的礼包实体
     * @return
     */
    public ItemStack getKitItem() {
        // 创建物品
        ItemStack item = null;
        try {
            if(icon.contains("[SKULL]")) {
                item = WKTool.nbtCovertoSkull(icon.substring(7));
            }else if(icon.contains("[NBT]")) {
                ReadWriteNBT nbt = NBT.parseNBT(icon.substring(5));
                item = NBT.itemStackFromNBT(nbt);
            }else if(icon.contains("[CUSTOMDATA]")){
                String[] str = icon.substring(12).split(":");
                item = new ItemStack(Material.getMaterial(str[0]));
                /**
                 * @20230819 修复CUSTOMDATA图标效问题
                 */
                ItemMeta im = item.getItemMeta();
                if (WKTool.getVersion() >= 14) im.setCustomModelData(Integer.parseInt(str[1]));
                item.setItemMeta(im);

            }
        }catch(NbtApiException e) {
            ExceptionHandler.handle("未知操作", e);
        }
        if(item == null || item.getAmount() == 0) {
            // 如果出错或不存在就用默认配置的ICON替代
            if(Material.getMaterial(icon) == null) item = new ItemStack(Material.getMaterial(WkKit.getWkKit().getKitConfig().getString("Default.Icon")));
            else item = new ItemStack(Material.getMaterial(icon));
        }

        // 先用NBT.modify修改NBT
        NBT.modify(item, nbt -> {
            nbt.setString("wkkit", kitname);
        });
        // 再获取ItemMeta并设置显示名和lore
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(displayName);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }





    // 添加新的判断方法
    public boolean canReceive(String playerName) {
        if (claimExpired()) return false;
        String data=WkKit.getPlayerData().getKitData(playerName,kitname);
        Integer remaining=WkKit.getPlayerData().getKitTime(playerName,kitname);
        if((remaining!=null && remaining==0) || (remaining==null && getTimes()!=null && getTimes()==0) || "false".equalsIgnoreCase(data)) return false;
        if(data==null) return !isNoRefreshFirst();
        if("true".equalsIgnoreCase(data)) return true;
        try { var format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");format.setLenient(false);return !new Date().before(format.parse(data)); }
        catch(ParseException error) { return false; }
    }
    public Calendar getNextReceiveTime(String playerName) {
        Calendar result=Calendar.getInstance();
        String data=WkKit.getPlayerData().getKitData(playerName,kitname);
        if(data==null || "true".equalsIgnoreCase(data)) return result;
        try { var format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");format.setLenient(false);result.setTime(format.parse(data)); }
        catch(ParseException error) { result.setTimeInMillis(Long.MAX_VALUE); }
        return result;
    }
}
