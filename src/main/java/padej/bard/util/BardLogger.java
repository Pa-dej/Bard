package padej.bard.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public class BardLogger {
    private static final String PREFIX = "§7[Bard] §r";
    private static boolean debugMode = false;
    
    public static void setDebugMode(boolean enabled) {
        debugMode = enabled;
    }
    
    public static void info(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of(PREFIX + message), false);
        }
    }
    
    public static void debug(String message) {
        if (debugMode) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.sendMessage(Text.of(PREFIX + "§8[DEBUG] " + message), false);
            }
        }
    }
    
    public static void warn(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of(PREFIX + "§e[WARN] " + message), false);
        }
    }
    
    public static void error(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.of(PREFIX + "§c[ERROR] " + message), false);
        }
    }
}