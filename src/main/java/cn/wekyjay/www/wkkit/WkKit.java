package cn.wekyjay.www.wkkit;

import city.jiujiu.tool.ToolPlugin;
import city.jiujiu.tool.kit.TaskScheduler;
import city.jiujiu.tool.kit.PlayerSnapshot;
import city.jiujiu.tool.kit.PlayerOperations;
import city.jiujiu.tool.kit.OperationStore;
import city.jiujiu.tool.kit.BackendCommands;
import cn.wekyjay.www.wkkit.command.*;
import cn.wekyjay.www.wkkit.config.*;
import cn.wekyjay.www.wkkit.data.YamlSaveQueue;
import cn.wekyjay.www.wkkit.data.playerdata.*;
import cn.wekyjay.www.wkkit.data.cdkdata.*;
import cn.wekyjay.www.wkkit.edit.*;
import cn.wekyjay.www.wkkit.hook.*;
import cn.wekyjay.www.wkkit.kitcode.CodeManager;
import cn.wekyjay.www.wkkit.listeners.*;
import cn.wekyjay.www.wkkit.mysql.MySQLManager;
import cn.wekyjay.www.wkkit.tool.KitCache;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.*;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import java.io.*;
import java.nio.file.*;

/** WkKit source facade hosted by JiuJiuTool; no second plugin is instantiated. */
public final class WkKit extends ToolPlugin {
    private static WkKit instance;
    private FileConfiguration kitConfig;
    private PlayerData playerData;
    private CdkData cdkData;
    private PapiHooker papi;
    private volatile boolean kitReady;
    private PlayerOperations operations;
    private OperationStore operationStore;
    private BackendCommands backend;
    private city.jiujiu.tool.kit.HotReload hotReload;
    public boolean reloading() { return hotReload!=null && hotReload.preparing(); }
    public BackendCommands backend() { return backend; }
    public PlayerOperations operations() { return operations; }
    public OperationStore operationStore() { return operationStore; }
    public void forPlayer(Player player,String action,Runnable work) {
        if (!kitReady || operations==null) { player.sendMessage("§e礼包服务尚未就绪，请稍后重试。"); return; }
        operations.execute(player,action,work);
    }
    public static File playerConfigFile,playerMailConfigFile,CDKConfigFile,msgConfigFile,menuFile,kitFile,langFile;
    public static FileConfiguration playerConfig,playerMailConfig,CDKConfig;
    public static WkKit getWkKit() { return instance; }
    public static WkKit getInstance() { return instance; }
    public static PlayerData getPlayerData() { return instance.playerData; }
    public static CdkData getCdkData() { return instance.cdkData; }
    public File getKitDataFolder() { return new File(getDataFolder(),"kits"); }
    public FileConfiguration getKitConfig() { return kitConfig; }
    public boolean kitReady() { return kitReady; }
    public void reloadKitConfig() { kitConfig=YamlConfiguration.loadConfiguration(new File(getKitDataFolder(),"config.yml")); }
    public void saveKitConfig() { YamlSaveQueue.schedule(kitConfig,new File(getKitDataFolder(),"config.yml")); }
    public void saveKitResource(String resource,boolean replace) {
        String name=resource.replace('\\','/');
        Path base=getKitDataFolder().toPath().toAbsolutePath().normalize(),target=base.resolve(name).normalize();
        if (!target.startsWith(base)) throw new IllegalArgumentException("非法资源路径");
        if (!replace && Files.exists(target)) return;
        try (InputStream input=getResource("kits/"+name)) {
            if (input==null) throw new IllegalArgumentException("缺少资源 "+name);
            Files.createDirectories(target.getParent()); Files.copy(input,target,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw new IllegalStateException("无法保存礼包配置",e); }
    }
    @Override public void onEnable() {
        instance=this; TaskScheduler.init(this); super.onEnable();
        hotReload=new city.jiujiu.tool.kit.HotReload(this);
        getServer().getPluginManager().registerEvents(hotReload,this);
        // Paper creates BasicCommand wrappers after plugin enable during a cold start.
        TaskScheduler.runTask(() -> {hotReload.install();city.jiujiu.tool.kit.HelpCleanup.refresh(this);});
        saveKitResource("config.yml",false); reloadKitConfig();
        for (String name:new String[]{"player.yml","maildata.yml","CDK.yml","Menus/ExampleMenu.yml","Kits/ExampleKits.yml","Menus/JiuJiuTest.yml","Kits/JiuJiuTest.yml","Language/zh_CN.yml","Language/zh_TW.yml","Language/zh_HK.yml","Language/en_US.yml","Language/ja_JP.yml","Language/ko_KR.yml"}) saveKitResource(name,false);
        playerConfigFile=new File(getKitDataFolder(),"player.yml"); playerMailConfigFile=new File(getKitDataFolder(),"maildata.yml"); CDKConfigFile=new File(getKitDataFolder(),"CDK.yml");
        playerConfig=YamlConfiguration.loadConfiguration(playerConfigFile); playerMailConfig=YamlConfiguration.loadConfiguration(playerMailConfigFile); CDKConfig=YamlConfiguration.loadConfiguration(CDKConfigFile);
        menuFile=new File(getKitDataFolder(),"Menus"); kitFile=new File(getKitDataFolder(),"Kits"); langFile=new File(getKitDataFolder(),"Language");
        if (kitConfig.getString("Setting.Language","none").equals("none")) { kitConfig.set("Setting.Language","zh_CN"); saveKitConfig(); }
        LangConfigLoader.loadConfig(); ConfigManager.loadConfig();
        playerData=new PlayerData_Yaml(); cdkData=new CdkData_Yaml();
        var delegate=new KitCommand();
        getCommand("wkkit").setExecutor((sender,command,label,args) -> {
            if (!kitReady || reloading()) { sender.sendMessage("§e礼包服务正在初始化或重载，请稍后再试。"); return true; }
            String[] arguments=args.length==0 && sender instanceof Player ? new String[]{"open",getKitConfig().getString("Setting.DefaultMenu","Menu1")} : args.length==0 ? new String[]{"help"} : args.clone();
            Runnable execute=() -> delegate.onCommand(sender,command,label,arguments);
            Runnable route=() -> {
                if(reloading()) return;
                if(backend.handle(sender,arguments)) return;
                if(sender instanceof Player p) forPlayer(p,arguments[0].equalsIgnoreCase("get") && arguments.length>=2 ? "claim:"+arguments[1] : "command:"+arguments[0],execute); else execute.run();
            };
            if (sender instanceof Player p) runForPlayer(p,route,1); else route.run();
            return true;
        });
        getCommand("wkkit").setTabCompleter(new cn.wekyjay.www.wkkit.command.TabCompleter());
        for (org.bukkit.event.Listener listener:new org.bukkit.event.Listener[]{new KitMailListener(),new DropKitListener(),new city.jiujiu.tool.kit.SessionListener(),new city.jiujiu.tool.kit.EditorInput(),new KitInfo(),new KitMenuListener(),EditGUI.getEditGUI(),new EditKit()}) getServer().getPluginManager().registerEvents(listener,this);
        if (Bukkit.getPluginManager().getPlugin("Vault")!=null) new VaultHooker();
        if (Bukkit.getPluginManager().getPlugin("MythicMobs")!=null) new MythicMobsHooker();
        CodeManager.checkPassWord(); KitCache.getCache();
        TaskScheduler.runTaskAsynchronously(() -> {
            if (MySQLManager.isDatabaseConfigured()) {
                MySQLManager.get().enableDatabase();
                if (!MySQLManager.get().isReady()) { getLogger().severe("礼包数据库启动失败；礼包服务保持关闭，不回退到另一份数据。"); return; }
                cdkData=new CdkData_MySQL(); ConfigManager.reloadKit();
            }
            try {
                operationStore=new OperationStore(getKitConfig().getString("MySQL.tablePrefix","wkkit_"));
                operationStore.initialize();
            } catch(Exception e) { throw new IllegalStateException("礼包安全凭据初始化失败",e); }
            var snapshots=new PlayerSnapshot(); playerData=snapshots;
            operations=new PlayerOperations(snapshots,operationStore);
            backend=new BackendCommands(this,operationStore);
            try {backend.initializeKnown();}catch(Exception e) {throw new IllegalStateException("玩家身份索引初始化失败",e);}
            kitReady=true;
            TaskScheduler.runTask(() -> {
                if(Bukkit.getPluginManager().getPlugin("PlaceholderAPI")!=null) { papi=new PapiHooker(this); papi.register(); }
            });
            getLogger().info("礼包服务初始化完成（测试候选）");
        });
    }
    public static boolean isFoliaServer() { return TaskScheduler.isFolia(); }
    public static void runForPlayer(Player player,Runnable action,long ticks) { TaskScheduler.player(player,action,ticks); }
    public void enableAntiShutDown() { /* durable storage replaces full-config heartbeat writes */ }
    @Override public void onDisable() {
        kitReady=false;
        if(hotReload!=null) {hotReload.close();hotReload=null;}
        city.jiujiu.tool.kit.HelpCleanup.remove(this);
        if (papi!=null) { papi.unregister(); papi=null; }
        HandlerList.unregisterAll((org.bukkit.plugin.Plugin)this); TaskScheduler.close(); YamlSaveQueue.flush();
        KitCache.close(); city.jiujiu.tool.kit.EditorInput.close(); EditKit.PAGE_REQUESTS.clear();
        cn.wekyjay.www.wkkit.edit.EditGUI.clear(); cn.wekyjay.www.wkkit.config.ConfigManager.clear();
        playerConfig=null;playerMailConfig=null;CDKConfig=null;
        if(operations!=null) operations.clear();
        if(backend!=null) backend.clear();
        VaultHooker.clear();
        if (MySQLManager.get().isReady()) MySQLManager.get().shutdown();
        else MySQLManager.get().stopParser();
        // DriverManager lives outside the plugin loader. Closing the pool alone does not remove drivers.
        java.sql.DriverManager.drivers().filter(d -> d.getClass().getClassLoader()==getClass().getClassLoader()).forEach(d -> {
            try {java.sql.DriverManager.deregisterDriver(d);} catch(java.sql.SQLException e) {getLogger().warning("JDBC驱动清理失败："+e.getMessage());}
        });
        operations=null;backend=null;playerData=null;cdkData=null;operationStore=null;
        super.onDisable(); instance=null;
    }
}
