package cn.wekyjay.www.wkkit.hook;
import org.bukkit.entity.Player;
import io.lumine.mythic.bukkit.MythicBukkit;
public final class MythicMobsHooker {
    private static final MythicMobsHooker INSTANCE=new MythicMobsHooker();
    public static MythicMobsHooker getMythicMobs() {return INSTANCE;}
    public boolean spawnMob(Player player,String name) {
        try {return MythicBukkit.inst().getAPIHelper().spawnMythicMob(name,player.getLocation())!=null;}
        catch(Exception e) {throw new IllegalStateException("MythicMobs生成失败："+name,e);}
    }
}
