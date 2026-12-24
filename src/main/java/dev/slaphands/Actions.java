package dev.slaphands;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/** Состояние рук и реакция на действия игрока. */
public final class Actions {
    public enum Move { NONE, SLAP, BIG_SLAP, FLICK }

    public static final int FULL_CHARGE = 20;
    public static final int MINING_STYLES = 4;
    public static final int SLAP_STYLES = 4;
    public static final int BIG_SLAP_STYLES = 2;
    private static final String[] GESTURES = {"pinky", "thumb", "peace", "point"};

    static Move move = Move.NONE;
    static int moveTicks;
    static int charge;
    static int gestureTicks;
    static int miningTicks;
    /** Варианты анимаций, выбираются случайно в начале действия. */
    static int miningStyle = -1;
    static int attackStyle = -1;
    private static int miningHold;
    private static int miningStyleSince;
    private static BlockPos miningPos;
    static long ticks;
    private static int gestureIndex = -1;
    private static boolean poweredHit;

    /** Недавно ударенные мобы: нужны, чтобы засчитать добивание. */
    private static final Map<LivingEntity, Integer> victims = new HashMap<>();
    private static int launchDelay;
    private static int launchTarget = -1;

    public static String gesture() {
        return GESTURES[Math.floorMod(gestureIndex, GESTURES.length)];
    }

    public static int moveLength(Move m) {
        return switch (m) {
            case SLAP -> 8;
            case BIG_SLAP -> 14;
            case FLICK -> 7;
            default -> 0;
        };
    }

    static boolean bareHanded(LocalPlayer player) {
        return player != null && player.getMainHandItem().isEmpty() && !player.isSpectator();
    }

    private static void start(Move m) {
        if (m == Move.SLAP) {
            attackStyle = another(attackStyle, SLAP_STYLES);
        } else if (m == Move.BIG_SLAP) {
            attackStyle = another(attackStyle, BIG_SLAP_STYLES);
        }
        move = m;
        moveTicks = 0;
        gestureTicks = 0;
    }

    /** Случайный вариант, не совпадающий с предыдущим. */
    private static int another(int previous, int count) {
        Random random = new Random();
        if (previous < 0 || previous >= count) {
            return random.nextInt(count);
        }
        return (previous + 1 + random.nextInt(count - 1)) % count;
    }

    static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isAttack() || !bareHanded(mc.player)) {
            return;
        }
        // копание анимируется отдельно; даже мгновенно сломанный блок даёт полный взмах
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            miningHold = Math.max(miningHold, 9);
            return;
        }
        start(Move.SLAP);
        Sounds.play("slap", 0.7f, 0.9f + mc.player.getRandom().nextFloat() * 0.25f);
    }

    static void onAttack(AttackEntityEvent event) {
        Minecraft mc = Minecraft.getInstance();
        // в одиночной игре событие приходит и от сервера - берём только клиентское
        if (event.getEntity() != mc.player || !(event.getTarget() instanceof LivingEntity target)
                || !target.isAlive()) {
            return;
        }
        boolean powered = poweredHit;
        boolean weak = !powered && mc.player.getAttackStrengthScale(0.5f) < 0.9f;
        StyleMeter.hit(target, powered, weak);
        victims.put(target, 30);
        Effects.hit(powered);
        Faces.give(target);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        Effects.tick();
        StyleMeter.tick();
        Faces.tick();
        tickVictims();
        tickLaunch(mc);

        if (move != Move.NONE && ++moveTicks >= moveLength(move)) {
            move = Move.NONE;
        }
        if (gestureTicks > 0) {
            gestureTicks--;
        }
        tickMining(mc, player);

        while (Keys.GESTURE.consumeClick()) {
            gestureIndex = another(gestureIndex, GESTURES.length);
            gestureTicks = 40;
        }
        while (Keys.FLICK.consumeClick()) {
            if (bareHanded(player) && move == Move.NONE) {
                start(Move.FLICK);
                attackTarget(mc);
            }
        }
        tickCharge(mc, player);
    }

    private static void tickMining(Minecraft mc, LocalPlayer player) {
        BlockHitResult block = mc.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK ? hit : null;
        boolean pressing = mc.screen == null && block != null && mc.options.keyAttack.isDown();
        boolean destroying = mc.gameMode != null && mc.gameMode.isDestroying();
        if (pressing || destroying) {
            // запас в несколько тиков перекрывает паузу между блоками
            miningHold = Math.max(miningHold, 7);
        }
        if (miningHold == 0 || !bareHanded(player)) {
            miningHold = miningTicks = 0;
            miningPos = null;
            return;
        }
        miningHold--;
        BlockPos pos = block != null ? block.getBlockPos() : miningPos;
        boolean newBlock = pos != null && !pos.equals(miningPos);
        // новый вариант в начале копания и на следующем блоке, но не чаще раза в 12 тиков
        if (miningTicks == 0 || (newBlock && miningTicks - miningStyleSince >= 12)) {
            miningStyle = another(miningStyle, MINING_STYLES);
            miningStyleSince = miningTicks;
        }
        miningPos = pos;
        miningTicks++;
        gestureTicks = 0;
    }

    private static void tickCharge(Minecraft mc, LocalPlayer player) {
        if (Keys.CHARGE.isDown() && mc.screen == null && bareHanded(player)) {
            if (charge == 0) {
                Sounds.play("charge", 0.5f, 1.0f);
            }
            charge = Math.min(charge + 1, FULL_CHARGE);
            gestureTicks = 0;
            return;
        }
        if (charge == 0) {
            return;
        }
        boolean full = charge >= FULL_CHARGE;
        charge = 0;
        if (mc.screen != null || !bareHanded(player)) {
            return;
        }
        start(full ? Move.BIG_SLAP : Move.SLAP);
        Sounds.play(full ? "big_slap" : "slap", 1.0f, 1.0f);
        poweredHit = full;
        Entity target = attackTarget(mc);
        poweredHit = false;
        if (full && target != null && Config.LAUNCH.get() && mc.hasSingleplayerServer()) {
            launchTarget = target.getId();
            launchDelay = 2; // даём серверу сначала обработать сам удар
        }
    }

    /** Обычная ванильная атака по тому, на кого смотрит прицел. */
    private static Entity attackTarget(Minecraft mc) {
        if (mc.gameMode == null) {
            return null;
        }
        Entity target = mc.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
        if (target != null) {
            mc.gameMode.attack(mc.player, target);
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
        return target;
    }

    private static void tickLaunch(Minecraft mc) {
        if (launchTarget < 0 || --launchDelay > 0) {
            return;
        }
        int targetId = launchTarget;
        launchTarget = -1;
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID uuid = mc.player.getUUID();
        Vec3 look = mc.player.getLookAngle();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp == null) {
                return;
            }
            Entity target = sp.serverLevel().getEntity(targetId);
            if (target != null) {
                Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
                target.setDeltaMovement(flat.x * 2.4, 0.9 + Math.max(0, look.y), flat.z * 2.4);
                target.hurtMarked = true;
            }
        });
    }

    private static void tickVictims() {
        Iterator<Map.Entry<LivingEntity, Integer>> it = victims.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Integer> entry = it.next();
            if (entry.getKey().isDeadOrDying()) {
                StyleMeter.kill();
                it.remove();
            } else if (entry.getValue() <= 1 || entry.getKey().isRemoved()) {
                it.remove();
            } else {
                entry.setValue(entry.getValue() - 1);
            }
        }
    }

    private static void reset() {
        move = Move.NONE;
        charge = gestureTicks = miningTicks = miningHold = 0;
        miningPos = null;
        launchTarget = -1;
        victims.clear();
        StyleMeter.reset();
        Effects.reset();
        Faces.reset();
    }

    private Actions() {
    }
}
