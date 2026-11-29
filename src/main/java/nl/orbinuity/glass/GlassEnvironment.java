package nl.orbinuity.glass;

public final class GlassEnvironment {
    public enum Side {
        CLIENT,
        SERVER
    }

    private static volatile Side side = detectDefaultSide();

    private GlassEnvironment() {}

    private static Side detectDefaultSide() {
        try {
            Class.forName("net.minecraft.client.Minecraft", false, GlassEnvironment.class.getClassLoader());
            return Side.CLIENT;
        } catch (ClassNotFoundException e) {
            return Side.SERVER;
        }
    }

    public static void setSide(Side newSide) {
        side = newSide;
    }

    public static Side getSide() {
        return side;
    }

    public static boolean isClient() {
        return side == Side.CLIENT;
    }

    public static boolean isServer() {
        return side == Side.SERVER;
    }
}