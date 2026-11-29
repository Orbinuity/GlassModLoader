package nl.orbinuity.glass;

import java.io.File;
import joptsimple.OptionParser;
import joptsimple.OptionSet;
import joptsimple.OptionSpec;
import org.jspecify.annotations.Nullable;

public class DataUpload {
    public static @Nullable OptionSpec<File> modsDirOption;
    public static @Nullable OptionSet optionSet;
    public static @Nullable File gameDir;

    public static void uploadParser(OptionParser parser) {
        modsDirOption = parser.accepts("modsDir").withRequiredArg().ofType(File.class);
    }

    public static void uploadOptionSet(OptionSet optionSetI) {
        optionSet = optionSetI;
    }

    public static void uploadGameDir(File gameDirI) {
        gameDir = gameDirI;
    }

    public static File getGameDir() {
        if (gameDir != null) {
            return gameDir;
        }
        if (GlassEnvironment.isClient()) {
            var clientDir = GlassClientBridge.getClientGameDir();
            if (clientDir != null) {
                return clientDir.toFile();
            }
        }
        return new File(".");
    }

    public static File getModsDir() {
        if (optionSet != null && modsDirOption != null && optionSet.has(modsDirOption)) {
            File dir = optionSet.valueOf(modsDirOption);
            if (dir != null) {
                return dir;
            }
        }
        return new File(getGameDir(), "mods");
    }
}