package nl.orbinuity.glass;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GlassModRegister {
    String modId();
    RegistryType registryType();

    enum RegistryType {
        GAME_EVENT(BuiltInRegistries.GAME_EVENT),
        SOUND_EVENT(BuiltInRegistries.SOUND_EVENT),
        FLUID(BuiltInRegistries.FLUID),
        MOB_EFFECT(BuiltInRegistries.MOB_EFFECT),
        BLOCK(BuiltInRegistries.BLOCK),
        ENTITY_TYPE(BuiltInRegistries.ENTITY_TYPE),
        ITEM(BuiltInRegistries.ITEM),
        POTION(BuiltInRegistries.POTION),
        PARTICLE_TYPE(BuiltInRegistries.PARTICLE_TYPE),
        BLOCK_ENTITY_TYPE(BuiltInRegistries.BLOCK_ENTITY_TYPE),
        CHUNK_STATUS(BuiltInRegistries.CHUNK_STATUS),
        MENU(BuiltInRegistries.MENU),
        RECIPE_TYPE(BuiltInRegistries.RECIPE_TYPE),
        RECIPE_SERIALIZER(BuiltInRegistries.RECIPE_SERIALIZER),
        ATTRIBUTE(BuiltInRegistries.ATTRIBUTE),
        CREATIVE_MODE_TAB(BuiltInRegistries.CREATIVE_MODE_TAB),
        DATA_COMPONENT_TYPE(BuiltInRegistries.DATA_COMPONENT_TYPE),
        COMMAND_ARGUMENT_TYPE(BuiltInRegistries.COMMAND_ARGUMENT_TYPE),
        STAT_TYPE(BuiltInRegistries.STAT_TYPE),
        VILLAGER_TYPE(BuiltInRegistries.VILLAGER_TYPE),
        VILLAGER_PROFESSION(BuiltInRegistries.VILLAGER_PROFESSION),
        MEMORY_MODULE_TYPE(BuiltInRegistries.MEMORY_MODULE_TYPE),
        SENSOR_TYPE(BuiltInRegistries.SENSOR_TYPE);

        public final Registry<?> registry;

        RegistryType(Registry<?> registry) {
            this.registry = registry;
        }
    }
}