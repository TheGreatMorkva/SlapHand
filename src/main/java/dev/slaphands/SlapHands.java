package dev.slaphands;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

@Mod(value = SlapHands.ID, dist = Dist.CLIENT)
public final class SlapHands {
    public static final String ID = "slaphands";

    public SlapHands(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modBus.addListener(RegisterKeyMappingsEvent.class, Keys::register);
        modBus.addListener(RegisterGuiLayersEvent.class,
                e -> e.registerBelowAll(id("hands"), Hud::render));

        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> Actions.tick());
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, Actions::onClick);
        NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, Actions::onAttack);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, Hud::hideVanillaHand);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, Effects::shakeCamera);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Post.class, Faces::render);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, CursorHand::render);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    public static ResourceLocation texture(String path) {
        return id("textures/" + path + ".png");
    }
}
