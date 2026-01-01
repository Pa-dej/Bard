package padej.bard;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import padej.bard.util.Render3D;

public class Bard implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register(BardCommand::register);
        WorldRenderEvents.AFTER_ENTITIES.register(Render3D::draw);
    }
}
