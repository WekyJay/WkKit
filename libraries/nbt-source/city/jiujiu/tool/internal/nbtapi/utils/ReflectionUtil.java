package city.jiujiu.tool.internal.nbtapi.utils;

import java.lang.reflect.Field;

import city.jiujiu.tool.internal.nbtapi.NbtApiException;
import city.jiujiu.tool.internal.nbtapi.utils.nmsmappings.MojangToMapping;

public final class ReflectionUtil {
    
    public static Field getMappedField(Class<?> clazz, String mapping) {
        String mojmapName = mapping.split("#")[1];
        try {
            return clazz.getField(mojmapName);
        } catch (NoSuchFieldException | SecurityException e) {
            // not Mojamp, try remapped
        }
        try {
            return clazz.getDeclaredField(MojangToMapping.getMapping().get(mapping));
        } catch (Exception e) {
            throw new NbtApiException("Unable to find field " + mapping + " in class " + clazz.getName(), e);
        }
    }

}