package cn.wekyjay.www.wkkit.edit.prompt;
import org.bukkit.entity.Player;
import city.jiujiu.tool.kit.EditorInput;
public final class KitFlagPrompt {
 public static void setFlag(Player p,String k,String f) {EditorInput.flag(p,k,f,false);}
 public static void deFlag(Player p,String k,String f) {EditorInput.flag(p,k,f,true);}
}
