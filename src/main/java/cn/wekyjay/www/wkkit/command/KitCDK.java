package cn.wekyjay.www.wkkit.command;
import cn.wekyjay.www.wkkit.WkKit;
import org.bukkit.command.CommandSender;
public final class KitCDK {public void onCommand(CommandSender sender,String[] args) {WkKit.getWkKit().backend().handle(sender,args);}}
