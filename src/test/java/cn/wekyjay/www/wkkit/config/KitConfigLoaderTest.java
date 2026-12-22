package cn.wekyjay.www.wkkit.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.io.File;
import static org.junit.jupiter.api.Assertions.*;

class KitConfigLoaderTest {
    @Test void firstOptionalPropertyStaysWithItsExistingKit() {
        var loader = new KitConfigLoader();
        var first = new YamlConfiguration();
        first.set("existing.Name", "Original");
        var second = new YamlConfiguration();
        second.set("newkit.Name", "New");
        loader.getFileList().add(new File("first.yml"));
        loader.getFileList().add(new File("second.yml"));
        loader.getFileConfigMap().put("first.yml", first);
        loader.getFileConfigMap().put("second.yml", second);

        assertNull(loader.getConfigWithPath("not_created.Name"));
        assertFalse(loader.contains("newkit.Times"));
        loader.set("newkit.Times", 1);
        loader.set("newkit.Commands", java.util.List.of("cmd:say test"));
        assertEquals(1, second.getInt("newkit.Times"));
        assertEquals(java.util.List.of("cmd:say test"), second.getStringList("newkit.Commands"));
        assertEquals("Original", first.getString("existing.Name"));
        assertFalse(first.contains("newkit"));
    }
}
