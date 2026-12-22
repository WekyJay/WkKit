package city.jiujiu.tool.kit;

import java.util.Locale;
import java.util.Set;

/** Parses only a single-plugin lifecycle request; authorization remains with PlugMan. */
record ReloadRequest(String label, String action, String target) {
    static ReloadRequest parse(String line) {
        if(line==null) return null;
        String value=line.strip(); if(value.startsWith("/")) value=value.substring(1);
        String[] words=value.split("\\s+");
        if(words.length!=3 || !words[2].equalsIgnoreCase("JiuJiuTool")) return null;
        String action=words[1].toLowerCase(Locale.ROOT);
        if(!Set.of("reload","unload","disable","restart").contains(action)) return null;
        return new ReloadRequest(words[0],action,words[2]);
    }
    String[] arguments() { return new String[]{action,target}; }
}
