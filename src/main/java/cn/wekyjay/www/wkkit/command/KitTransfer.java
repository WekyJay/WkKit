package cn.wekyjay.www.wkkit.command;
import cn.wekyjay.www.wkkit.WkKit;
import org.bukkit.command.*;
public final class KitTransfer {public void onCommand(CommandSender sender,Command command,String label,String[] args) {WkKit.getWkKit().backend().handle(sender,args);}}
