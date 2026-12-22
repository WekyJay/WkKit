package cn.wekyjay.www.wkkit.tool;

import cn.wekyjay.www.wkkit.WkKit;
import cn.wekyjay.www.wkkit.kit.Kit;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.Calendar;

public class KitRefresh {
		
	/**
	 * 将时间值转为毫秒
	 * @param value
	 * @return
	 */
	public long changeTomilli(String value,Calendar cal) {
		String[] part = value.split("(?<=\\d)(?=\\D)");
		int num = Integer.parseInt(part[0]);
		switch(part[1]) {
			case "d": cal.add(Calendar.DATE, num);break;
			case "w": cal.add(Calendar.WEEK_OF_MONTH, num);break;
			case "m": cal.add(Calendar.MONTH, num);break;
			case "y": cal.add(Calendar.YEAR, num);break;
		}
		return num;
	}
	
	/**
	 * 立刻刷新一个礼包
	 * @param kit 礼包
	 */
    public static void refreshNow(Kit kit) {
        String name=kit.getKitname();city.jiujiu.tool.kit.TaskScheduler.runTaskAsynchronously(() -> {
            try(var c=cn.wekyjay.www.wkkit.WkKit.getWkKit().operationStore().connection();var q=c.prepareStatement("UPDATE "+cn.wekyjay.www.wkkit.mysql.MySQLManager.getTablePrefix()+"player SET data='true' WHERE kitname=?")) {q.setString(1,name);q.executeUpdate();}
            catch(java.sql.SQLException e) {throw new IllegalStateException("礼包刷新未完成",e);}
        });
    }
}
