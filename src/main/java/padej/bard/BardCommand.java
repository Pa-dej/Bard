package padej.bard;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.CommandRegistryAccess;
import padej.bard.screen.RhythmGameScreen;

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
        new TickScheduler(10, () -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.setScreen(new RhythmGameScreen());
        });
    }

    private static class TickScheduler implements ClientTickEvents.EndTick {
        private int ticksRemaining;
        private final Runnable action;
        private boolean executed = false;

        public TickScheduler(int ticks, Runnable action) {
            this.ticksRemaining = ticks;
            this.action = action;
            ClientTickEvents.END_CLIENT_TICK.register(this);
        }

        @Override
        public void onEndTick(MinecraftClient client) {
            if (executed) return;

            ticksRemaining--;
            if (ticksRemaining <= 0) {
                action.run();
                executed = true;
            }
        }
    }
}
