package nl.orbinuity.glass.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;

public final class GlassKeyMappings {
    private static final Map<String, KeyMapping> REGISTERED = Collections.synchronizedMap(new LinkedHashMap<>());

    private GlassKeyMappings() {}

    public static KeyMapping register(KeyMapping keyMapping) {
        REGISTERED.put(keyMapping.getName(), keyMapping);
        return keyMapping;
    }

    public static List<KeyMapping> getRegistered() {
        synchronized (REGISTERED) {
            return List.copyOf(REGISTERED.values());
        }
    }

    public static KeyMapping[] mergeInto(KeyMapping[] baseMappings) {
        List<KeyMapping> extras = getRegistered();
        if (extras.isEmpty()) {
            return baseMappings;
        }
        Map<String, KeyMapping> merged = new LinkedHashMap<>();
        for (KeyMapping mapping : baseMappings) {
            merged.put(mapping.getName(), mapping);
        }
        for (KeyMapping extra : extras) {
            merged.putIfAbsent(extra.getName(), extra);
        }
        return merged.values().toArray(new KeyMapping[0]);
    }

    public static void clear() {
        REGISTERED.clear();
    }
}