package dev.slaphands;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/** Шкала стиля D - SSS справа на экране. */
public final class StyleMeter {
    private static final String[] RANKS = {"D", "C", "B", "A", "S", "SS", "SSS"};
    private static final int[] HEAT = {0, 200, 450, 750, 1100, 1550, 2100};
    private static final int[] COLORS = {
            0xFFC8CCD8, 0xFF7BE06A, 0xFF4FB8FF, 0xFFFFB030, 0xFFFF5A36, 0xFFFF5FD2, 0xFFFFE14A};

    private record Bonus(Component text, long born) {
    }

    private static final Deque<Bonus> bonuses = new ArrayDeque<>();
    private static float heat;
    private static int score;
    private static int combo;
    private static int rank;
    private static int rankPop;
    private static long lastHit = -100;

    static void hit(LivingEntity target, boolean powered, boolean weak) {
        boolean quick = Actions.ticks - lastHit <= 14;
        combo = Actions.ticks - lastHit <= 60 ? combo + 1 : 1;
        lastHit = Actions.ticks;

        add("slap", weak ? 25 : 100);
        if (powered) {
            add("launched", 600);
        }
        if (quick && !weak) {
            add("blitz", 80);
        }
        if (!target.onGround()) {
            add("airborne", 120);
        }
        var player = Minecraft.getInstance().player;
        if (player != null && !player.onGround()) {
            add("jump", 90);
        }
        if (combo % 5 == 0) {
            add("combo", 40 * combo);
        }
    }

    static void kill() {
        add("kill", 300);
    }

    private static float multiplier() {
        return Math.min(5.0f, 1.0f + 0.2f * Math.max(0, combo - 1));
    }

    private static void add(String key, int points) {
        score += Math.round(points * multiplier());
        heat = Math.min(HEAT[HEAT.length - 1] + 500, heat + points);
        bonuses.addFirst(new Bonus(Component.translatable("style.slaphands." + key, points), Actions.ticks));
        while (bonuses.size() > 5) {
            bonuses.removeLast();
        }
        updateRank();
    }

    private static void updateRank() {
        int now = 0;
        while (now + 1 < HEAT.length && heat >= HEAT[now + 1]) {
            now++;
        }
        if (now > rank) {
            rankPop = 8;
            Sounds.play("rankup", 0.35f, 0.8f + now * 0.08f);
        }
        rank = now;
    }

    static void tick() {
        if (rankPop > 0) {
            rankPop--;
        }
        if (heat <= 0) {
            return;
        }
        heat -= 3.0f + rank * 1.6f;
        if (heat <= 0) {
            reset();
            return;
        }
        updateRank();
        Iterator<Bonus> it = bonuses.iterator();
        while (it.hasNext()) {
            if (Actions.ticks - it.next().born > 60) {
                it.remove();
            }
        }
    }

    static void reset() {
        heat = 0;
        score = combo = rank = rankPop = 0;
        bonuses.clear();
    }

    static void render(GuiGraphics g, float partial) {
        if (heat <= 0 || !Config.STYLE.get()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        int right = g.guiWidth() - 6;
        int y = g.guiHeight() / 4;
        int color = COLORS[rank];
        float pop = 1.0f + Math.max(0, rankPop - partial) * 0.09f;

        text(g, font, Component.literal(RANKS[rank]), right, y, 3.5f * pop, color);
        y += 34;
        text(g, font, Component.translatable("style.slaphands.rank" + rank), right, y, 0.75f, color);
        y += 10;

        int next = rank + 1 < HEAT.length ? HEAT[rank + 1] : HEAT[rank] + 500;
        int fill = Math.round(56 * Math.min(1.0f, (heat - HEAT[rank]) / (next - HEAT[rank])));
        g.fill(right - 58, y - 1, right, y + 3, 0xC0101010);
        g.fill(right - 57, y, right - 57 + fill, y + 2, color);
        y += 6;

        text(g, font, Component.literal(Integer.toString(score)), right, y, 1.5f, 0xFFFFFFFF);
        y += 15;
        text(g, font, Component.literal(String.format("x%.1f", multiplier())), right, y, 1.0f, color);
        y += 12;
        for (Bonus bonus : bonuses) {
            text(g, font, bonus.text, right, y, 0.75f, 0xFFE8E8E8);
            y += 8;
        }
    }

    private static void text(GuiGraphics g, Font font, Component text, int right, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(right, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text), 0, color, true);
        g.pose().popPose();
    }

    private StyleMeter() {
    }
}
