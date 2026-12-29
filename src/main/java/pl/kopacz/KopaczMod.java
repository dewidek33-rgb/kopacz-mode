package pl.kopacz;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class KopaczMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("kopacz", "main"));
        KeyMapping console = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.kopacz.console", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, category));
        KeyMapping stop = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.kopacz.stop", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));

        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            while (stop.consumeClick()) Bot.stop("klawisz STOP");
            while (console.consumeClick()) {
                if (mc.player != null) mc.gui.setScreen(new ConsoleScreen());
            }
            Bot.tick(mc);
        });
    }
}
