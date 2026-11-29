package nl.orbinuity.glass;

public interface GlassModInitializer {
    default void onInitialize() {}

    default void onInitializeClient() {}

    default void onInitializeServer() {}
}