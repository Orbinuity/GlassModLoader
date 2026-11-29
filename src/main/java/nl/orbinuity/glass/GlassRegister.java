package nl.orbinuity.glass;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class GlassRegister {
    private static final StackWalker STACK_WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final Set<String> CONTENT_MODS = ConcurrentHashMap.newKeySet();

    public static boolean hasRegisteredContent(String modId) {
        return modId != null && CONTENT_MODS.contains(modId);
    }

    public static Set<String> getContentMods() {
        return Collections.unmodifiableSet(CONTENT_MODS);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> T register(String objectId, Supplier<?> supplier) {
        GlassModRegister annotation = requireAnnotation(STACK_WALKER.getCallerClass());
        return (T) registerInternal((Registry) annotation.registryType().registry, annotation.modId(), objectId, supplier);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> T registerWithKey(String objectId, Function<ResourceKey<T>, T> factory) {
        GlassModRegister annotation = requireAnnotation(STACK_WALKER.getCallerClass());
        return registerWithKey((Registry<T>) annotation.registryType().registry, annotation.modId(), objectId, factory);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T> T register(Registry<T> registry, String modId, String objectId, Supplier<?> supplier) {
        return (T) registerInternal((Registry) registry, modId, objectId, supplier);
    }

    public static <T> T registerWithKey(Registry<T> registry, String modId, String objectId, Function<ResourceKey<T>, T> factory) {
        CONTENT_MODS.add(modId);
        Identifier id = Identifier.fromNamespaceAndPath(modId, objectId);
        if (registry.containsKey(id)) {
            return registry.getValue(id);
        }
        ResourceKey<T> key = ResourceKey.create(registry.key(), id);
        T entry = factory.apply(key);
        return Registry.register(registry, key, entry);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object registerInternal(Registry registry, String modId, String objectId, Supplier<?> supplier) {
        CONTENT_MODS.add(modId);
        Identifier id = Identifier.fromNamespaceAndPath(modId, objectId);
        if (registry.containsKey(id)) {
            return registry.getValue(id);
        }
        ResourceKey key = ResourceKey.create(registry.key(), id);

        Object raw = supplier.get();
        Object entry = switch (raw) {
            case Item.Properties p -> new Item(p.setId(key));
            case BlockBehaviour.Properties p -> new Block(p.setId(key));
            case EntityType.Builder<?> b -> b.build(key);
            default -> raw;
        };

        return Registry.register(registry, key, entry);
    }

    private static GlassModRegister requireAnnotation(Class<?> callerClass) {
        GlassModRegister annotation = callerClass.getAnnotation(GlassModRegister.class);
        if (annotation == null) {
            throw new IllegalStateException(
                    "Class " + callerClass.getName() + " must be annotated with @GlassModRegister"
            );
        }
        return annotation;
    }
}