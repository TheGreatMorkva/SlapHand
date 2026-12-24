package dev.slaphands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;

/** Мемная картинка на лице отшлёпанного. */
public final class Faces {
    private static final int COUNT = 4;
    private static final int DURATION = 600;

    private record Face(int variant, long until) {
    }

    private static final Map<Integer, Face> faces = new HashMap<>();

    static void give(LivingEntity e) {
        boolean humanoid = e instanceof AbstractVillager || e instanceof Zombie || e instanceof AbstractIllager
                || e instanceof Witch || e instanceof AbstractSkeleton || e instanceof Creeper || e instanceof Player;
        if (humanoid) {
            faces.put(e.getId(), new Face(e.getRandom().nextInt(COUNT), Actions.ticks + DURATION));
        }
    }

    static void tick() {
        faces.values().removeIf(f -> f.until < Actions.ticks);
    }

    static void reset() {
        faces.clear();
    }

    static void render(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity e = event.getEntity();
        Face face = faces.get(e.getId());
        if (face == null || !Config.FACES.get() || e.isInvisible()) {
            return;
        }
        float partial = event.getPartialTick();
        boolean longNose = e instanceof AbstractVillager || e instanceof AbstractIllager || e instanceof Witch;
        float scale = e.getScale();
        float half = (e.isBaby() ? 0.21f : 0.25f) * scale;
        float depth = (longNose ? 0.38f : 0.27f) * scale;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, e.getEyeHeight() + 0.07f * scale, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot)));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial, e.xRotO, e.getXRot())));
        pose.translate(0, 0, depth);

        VertexConsumer buffer = event.getMultiBufferSource()
                .getBuffer(RenderType.entityCutoutNoCull(SlapHands.texture("face/face" + face.variant)));
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int light = event.getPackedLight();
        vertex(buffer, last, m, -half, -half, 0, 1, light);
        vertex(buffer, last, m, half, -half, 1, 1, light);
        vertex(buffer, last, m, half, half, 1, 0, light);
        vertex(buffer, last, m, -half, half, 0, 0, light);
        pose.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Matrix4f m,
                               float x, float y, float u, float v, int light) {
        buffer.addVertex(m, x, y, 0)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0, 0, 1);
    }

    private Faces() {
    }
}
