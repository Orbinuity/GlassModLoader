package nl.orbinuity.glass.registry;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import nl.orbinuity.glass.Glass;

public final class GlassCreativeTabs {
    private static final Map<ResourceKey<CreativeModeTab>, List<Consumer<TabOutput>>> TAB_POPULATORS =
            new ConcurrentHashMap<>();

    private GlassCreativeTabs() {}

    @FunctionalInterface
    public interface TabOutput {
        void accept(ItemStack stack);

        default void accept(ItemLike item) {
            this.accept(new ItemStack(item));
        }
    }

    public static void addItems(ResourceKey<CreativeModeTab> tabKey, ItemLike... items) {
        addPopulator(tabKey, output -> {
            for (ItemLike item : items) {
                output.accept(item);
            }
        });
    }

    public static void addStacks(ResourceKey<CreativeModeTab> tabKey, ItemStack... stacks) {
        addPopulator(tabKey, output -> {
            for (ItemStack stack : stacks) {
                output.accept(stack.copy());
            }
        });
    }

    public static void addPopulator(ResourceKey<CreativeModeTab> tabKey, Consumer<TabOutput> populator) {
        TAB_POPULATORS.computeIfAbsent(tabKey, _ -> new CopyOnWriteArrayList<>()).add(populator);
    }

    public static void populateTab(ResourceKey<CreativeModeTab> tabKey, TabOutput output) {
        List<Consumer<TabOutput>> populators = TAB_POPULATORS.get(tabKey);
        if (populators == null) return;
        for (Consumer<TabOutput> populator : populators) {
            try {
                populator.accept(output);
            } catch (Throwable t) {
                Glass.LOGGER.error("Failed to populate creative tab {}", tabKey.identifier(), t);
            }
        }
    }

    public static void clear() {
        TAB_POPULATORS.clear();
    }
}