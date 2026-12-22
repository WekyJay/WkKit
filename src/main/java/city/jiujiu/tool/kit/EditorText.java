package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.config.LangConfigLoader;
import java.util.*;
import org.bukkit.inventory.ItemStack;

/** Localized presentation only: storage keys, commands and NBT identities remain unchanged. */
public final class EditorText {
    private EditorText() {}
    public static String name(String key) { return LangConfigLoader.getString("Editor.Fields."+key+".Name"); }
    public static String group(String id) { return "Default".equals(id) ? LangConfigLoader.getString("Editor.DefaultGroup") : id; }
    public static String hint(String key) { return LangConfigLoader.getString("Editor.Fields."+key+".Hint"); }
    public static List<String> lore(String key,Object value) {
        List<String> lines=new ArrayList<>();
        String description=hint(key);
        if(description!=null) lines.add("§7"+description);
        if(value==null) lines.add(LangConfigLoader.getString("Editor.Unset"));
        else if(value instanceof ItemStack[] items) lines.add(LangConfigLoader.getString("Editor.ItemCount").replace("{count}",String.valueOf(Arrays.stream(items).filter(Objects::nonNull).mapToInt(ItemStack::getAmount).sum())));
        else if(value instanceof Boolean enabled) lines.add(LangConfigLoader.getString(enabled ? "Editor.Enabled" : "Editor.Disabled"));
        else if(value instanceof List<?> list) for(Object row:list) lines.add("§f"+row);
        else if("Delay".equals(key)) lines.add("§f"+value+" 秒");
        else if("Times".equals(key)) lines.add("§f"+value+" 次");
        else lines.add("§f"+value);
        lines.add(LangConfigLoader.getString("Editor.LeftClick"));
        if(value!=null && !"Item".equals(key)) lines.add(LangConfigLoader.getString("Editor.RightClick"));
        return lines;
    }
}
