package nl.orbinuity.glassapi;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import nl.orbinuity.glass.GlassMod;
import nl.orbinuity.glass.GlassModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@GlassMod(
        modId = GlassAPI.MODID,
        modName = "Glass API",
        modVersion = "1.0.0",
        modIconPath = "pack.png",
        modDescription = "The Glass API mod that adds small features\n\nMade by Orbinuity",
        modWebsite = "https://orbinuity.nl"
)
public class GlassAPI implements GlassModInitializer {
    public static final String MODID = "glassapi";
    public static final Logger LOGGER = LoggerFactory.getLogger("Glass API");

    @Override
    public void onInitialize() {
        LOGGER.info("Hello, Glass API!");
    }

    @Override
    public void onInitializeClient() {
        GlassAPIClient.init();
    }

    public static MutableComponent translatable(String key) {
        return Component.translatable(MODID + "." + key);
    }

    public static MutableComponent translatable(String key, final Object... args) {
        return Component.translatable(MODID + "." + key, args);
    }
}