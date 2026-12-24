package dev.slaphands;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Длинная рука, тянущаяся из угла экрана к курсору в инвентаре и сундуках. */
public final class CursorHand {
    static void render(ScreenEvent.Render.Post event) {
        if (!Config.CURSOR.get() || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        boolean holding = !screen.getMenu().getCarried().isEmpty();
        GuiGraphics g = event.getGuiGraphics();
        float mouseX = event.getMouseX();
        float mouseY = event.getMouseY();
        float anchorX = g.guiWidth() * 1.02f;
        float anchorY = g.guiHeight() * 1.05f;
        float length = (float) Math.hypot(anchorX - mouseX, anchorY - mouseY);
        float angle = (float) Math.toDegrees(Math.atan2(anchorY - mouseY, anchorX - mouseX));
        float scale = g.guiHeight() / 1600f;
        // точка спрайта, которая должна оказаться под курсором
        float tipX = holding ? 98 : 24;
        float tipY = holding ? 142 : 154;
        var texture = SlapHands.texture(holding ? "hand/cursor_pinch" : "hand/cursor_open");

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.pose().pushPose();
        g.pose().translate(mouseX, mouseY, 600); // поверх предметов и подсказок
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.pose().scale(scale, scale, 1);
        g.pose().translate(-tipX, -tipY, 0);
        g.blit(texture, 0, 0, 384, 256, 0, 0, 384, 256, 384, 256);
        // предплечье: растягиваем последний столбец спрайта до угла экрана
        int rest = (int) Math.ceil(length / scale + tipX - 384);
        if (rest > 0) {
            g.blit(texture, 384, 0, rest, 256, 382, 0, 2, 256, 384, 256);
        }
        g.pose().popPose();

        // рука закрывает предмет на курсоре, поэтому рисуем его ещё раз поверх пальцев
        if (holding) {
            var carried = screen.getMenu().getCarried();
            int x = event.getMouseX() - 8;
            int y = event.getMouseY() - 8;
            g.pose().pushPose();
            g.pose().translate(0, 0, 700);
            g.renderItem(carried, x, y);
            g.renderItemDecorations(Minecraft.getInstance().font, carried, x, y);
            g.pose().popPose();
        }
    }

    private CursorHand() {
    }
}
