package padej.bard;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.util.math.MathHelper;
import padej.bard.screen.RhythmGameScreen;

import java.util.concurrent.atomic.AtomicInteger;

public class BardCommand {
    public static void register(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            CommandRegistryAccess registryAccess
    ) {
        dispatcher.register(
            ClientCommandManager.literal("bard")
                .executes(context -> {
                    scheduleScreenOpen();
                    return 1;
                })
        );
    }

    private static void scheduleScreenOpen() {
        AtomicInteger tickCounter = new AtomicInteger(0);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            int currentTick = tickCounter.incrementAndGet();
            if (currentTick == 10) {
                client.setScreen(new RhythmGameScreen());
            }
        });
    }
}
