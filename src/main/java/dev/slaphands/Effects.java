package dev.slaphands;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Комиксная вспышка, штрихи и осколки в точке удара (у прицела). */
public final class Effects {
    private static final class Impact {
        final boolean big;
        final long seed;
        int age;

        Impact(boolean big, long seed) {
            this.big = big;
            this.seed = seed;
        }
    }

    private static final List<Impact> impacts = new ArrayList<>();
    private static final Random seeds = new Random();
    private static int shake;

    static void hit(boolean big) {
        if (Config.EFFECTS.get()) {
            impacts.add(new Impact(big, seeds.nextLong()));
        }
        shake = big ? 10 : 3;
    }

    static void tick() {
        impacts.removeIf(i -> ++i.age > (i.big ? 10 : 6));
        if (shake > 0) {
            shake--;
        }
    }

    static void reset() {
        impacts.clear();
        shake = 0;
    }

    static void shakeCamera(ViewportEvent.ComputeCameraAngles event) {
        if (shake > 0 && Config.SHAKE.get()) {
            float t = Actions.ticks + (float) event.getPartialTick();
            float power = shake * 0.25f;
            event.setRoll(event.getRoll() + (float) Math.sin(t * 2.7f) * power);
            event.setPitch(event.getPitch() + (float) Math.cos(t * 3.4f) * power * 0.6f);
        }
    }

    static void render(GuiGraphics g, float partial) {
        if (impacts.isEmpty()) {
            return;
        }
        float cx = g.guiWidth() / 2f;
        float cy = g.guiHeight() / 2f;
        float unit = g.guiHeight() / 270f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (Impact impact : impacts) {
            float life = impact.big ? 11 : 7;
            float t = Math.min(1, (impact.age + partial) / life);
            float alpha = 1 - t * t;
            float size = unit * (impact.big ? 1.8f : 1.0f);
            Random r = new Random(impact.seed);

            if (impact.big && impact.age < 2) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x50FFFFFF);
            }
            g.setColor(1, 1, 1, alpha);
            int streaks = impact.big ? 14 : 9;
            for (int i = 0; i < streaks; i++) {
                float angle = i * 360f / streaks + r.nextFloat() * 20;
                float dist = (14 + 50 * t + r.nextFloat() * 14) * size;
                int len = Math.max(1, Math.round((24 + r.nextFloat() * 30) * size * (1 - t * 0.5f)));
                int thick = Math.max(2, Math.round(5 * size));
                g.pose().pushPose();
                g.pose().translate(cx, cy, 0);
                g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
                g.pose().translate(dist, -thick / 2f, 0);
                g.blit(SlapHands.texture("fx/streak"), 0, 0, len, thick, 0, 0, 128, 16, 128, 16);
                g.pose().popPose();
            }
            for (int i = 0; i < 10; i++) {
                float angle = r.nextFloat() * 6.283f;
                float dist = (20 + 80 * t * r.nextFloat()) * size;
                int s = Math.max(2, Math.round((4 + r.nextFloat() * 5) * size));
                g.setColor(1, 0.55f + r.nextFloat() * 0.45f, 0.35f + r.nextFloat() * 0.65f, alpha);
                g.blit(SlapHands.texture("fx/shard"), (int) (cx + Math.cos(angle) * dist),
                        (int) (cy + Math.sin(angle) * dist), s, s, 0, 0, 16, 16, 16, 16);
            }
            g.setColor(1, 1, 1, alpha);
            int burst = Math.max(1, Math.round((28 + 30 * t) * size));
            g.blit(SlapHands.texture("fx/burst"), (int) cx - burst / 2, (int) cy - burst / 2,
                    burst, burst, 0, 0, 128, 128, 128, 128);
        }
        g.setColor(1, 1, 1, 1);
    }

    private Effects() {
    }
}
