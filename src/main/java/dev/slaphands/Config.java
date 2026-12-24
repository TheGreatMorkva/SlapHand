package dev.slaphands;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue HANDS = B.define("hands", true);
    public static final ModConfigSpec.DoubleValue HAND_SCALE = B.defineInRange("handScale", 1.0, 0.5, 2.0);
    public static final ModConfigSpec.BooleanValue STYLE = B.define("styleMeter", true);
    public static final ModConfigSpec.BooleanValue EFFECTS = B.define("hitEffects", true);
    public static final ModConfigSpec.BooleanValue SHAKE = B.define("cameraShake", true);
    public static final ModConfigSpec.BooleanValue FACES = B.define("memeFaces", true);
    public static final ModConfigSpec.BooleanValue CURSOR = B.define("inventoryHand", true);
    public static final ModConfigSpec.BooleanValue SOUNDS = B.define("sounds", true);
    public static final ModConfigSpec.BooleanValue LAUNCH = B
            .comment("Заряженный шлепок отправляет моба в полёт (только в одиночной игре)")
            .define("singleplayerLaunch", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {
    }
}
