package dev.slaphands;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** Рисует руку поверх мира, но под интерфейсом. */
public final class Hud {
    // Холст 1024x704; точка (768, 512) совпадает с правым нижним углом экрана.
    private static final int TEX_W = 1024;
    private static final int TEX_H = 704;
    private static final float ANCHOR_X = 768;
    private static final float ANCHOR_Y = 512;
    // общий размер руки; множится на настройку «Размер руки»
    private static final float BASE_SCALE = 0.68f;

    private static boolean active(Minecraft mc) {
        LocalPlayer p = mc.player;
        return Config.HANDS.get() && Actions.bareHanded(p) && !p.isInvisible() && !p.isSleeping()
                && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == p;
    }

    static void hideVanillaHand(RenderHandEvent event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && active(Minecraft.getInstance())) {
            event.setCanceled(true);
        }
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        // на экранах с предметами вместо этой руки работает рука-курсор
        if (active(mc) && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
            drawHand(g, mc, partial);
        }
        Effects.render(g, partial);
        StyleMeter.render(g, partial);
    }

    private static void drawHand(GuiGraphics g, Minecraft mc, float partial) {
        LocalPlayer player = mc.player;
        float time = Actions.ticks + partial;
        // смещения в единицах холста (высота экрана = 512)
        float dx = 0;
        float dy = 0;
        float angle = 0;
        float scale = 1;
        float white = 0;
        boolean glow = false;
        String pose = "fist";

        if (Actions.move != Actions.Move.NONE) {
            float t = Mth.clamp((Actions.moveTicks + partial) / Actions.moveLength(Actions.move), 0, 1);
            float swing = Mth.sin(t * Mth.PI);
            float eased = 1 - (1 - t) * (1 - t);
            float back = t > 0.75f ? (1 - t) * 4 : 1; // плавный возврат в конце
            boolean big = Actions.move == Actions.Move.BIG_SLAP;
            float power = big ? 1.3f : 1;
            if (Actions.move == Actions.Move.FLICK) {
                pose = t < 0.3f ? "flick" : "point";
                dx = -150 * swing;
                dy = -40 * swing;
            } else if (Actions.attackStyle == 1) { // шлепок сверху
                pose = "palm";
                dx = -120 * power * swing;
                dy = Mth.lerp(eased, -120, 45) * power * back;
                angle = Mth.lerp(eased, 28, -12) * back;
                scale = 1 + (big ? 0.2f : 0) * swing;
            } else if (Actions.attackStyle == 2) { // шлепок снизу вверх
                pose = "palm";
                dx = -150 * swing;
                dy = Mth.lerp(eased, 100, -100) * back;
                angle = Mth.lerp(eased, -15, 25) * back;
            } else if (Actions.attackStyle == 3) { // удар кулаком
                pose = t < 0.2f || t > 0.8f ? "fist" : "punch";
                dx = -230 * swing;
                dy = -90 * swing;
                scale = 1 + 0.15f * swing;
            } else { // боковой шлепок
                pose = "palm";
                dx = Mth.lerp(eased, 90, -150 * power) * back;
                dy = -45 * swing;
                angle = Mth.lerp(eased, 24, -22) * back;
                scale = 1 + (big ? 0.2f : 0) * swing;
            }
        } else if (Actions.charge > 0) {
            float c = Math.min(1, (Actions.charge + partial) / Actions.FULL_CHARGE);
            pose = "palm";
            glow = Actions.charge >= Actions.FULL_CHARGE;
            white = c * c;
            dx = 30 * c + Mth.sin(time * 3.1f) * 5 * c;
            dy = 30 * c + Mth.cos(time * 3.7f) * 5 * c;
            angle = 10 * c;
            scale = 0.95f + 0.15f * c;
        } else if (Actions.miningTicks > 0) {
            boolean second = (Actions.miningTicks / 3) % 2 == 1;
            float wave = Mth.sin(time * Mth.PI / 3);
            dx = -60 - 35 * Math.abs(wave);
            dy = 25 * wave;
            switch (Actions.miningStyle) {
                case 0 -> { // скребёт
                    pose = second ? "claw_b" : "claw_a";
                    dy = 70 + 35 * wave;
                }
                case 1 -> pose = second ? "point" : "flick"; // щелбаны
                case 2 -> pose = second ? "punch" : "fist"; // стучит кулаком
                default -> pose = second ? "grab_b" : "grab_a"; // хватает
            }
        } else if (Actions.gestureTicks > 0) {
            pose = Actions.gesture();
            dy = Actions.gestureTicks > 34 ? (Actions.gestureTicks - 34) * 25 : 0;
        }

        if (Actions.move == Actions.Move.NONE) {
            // покачивание при ходьбе и дыхание
            float walk = player.walkAnimation.position(partial);
            float speed = Math.min(1, player.walkAnimation.speed(partial));
            dx += Mth.sin(walk * 0.6f) * 16 * speed;
            dy += Math.abs(Mth.cos(walk * 0.6f)) * 18 * speed + Mth.sin(time * 0.08f) * 4;
        }

        float unit = g.guiHeight() / ANCHOR_Y * BASE_SCALE * Config.HAND_SCALE.get().floatValue();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.pose().pushPose();
        g.pose().translate(g.guiWidth(), g.guiHeight(), 0);
        g.pose().scale(unit, unit, 1);
        g.pose().translate(dx, dy, 0);
        // поворот и увеличение вокруг точки у локтя
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.pose().scale(scale, scale, 1);
        g.pose().translate(-ANCHOR_X, -ANCHOR_Y, 0);

        if (glow) {
            layer(g, pose + "_glow", 1);
        }
        layer(g, pose, 1);
        if (white > 0) {
            layer(g, pose + "_white", white);
        }
        g.pose().popPose();
        g.setColor(1, 1, 1, 1);
    }

    private static void layer(GuiGraphics g, String name, float alpha) {
        g.setColor(1, 1, 1, alpha);
        g.blit(SlapHands.texture("hand/" + name), 0, 0, TEX_W, TEX_H, 0, 0, TEX_W, TEX_H, TEX_W, TEX_H);
    }

    private Hud() {
    }
}
