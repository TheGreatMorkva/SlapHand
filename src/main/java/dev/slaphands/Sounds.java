package dev.slaphands;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

/** Звуки не регистрируются в реестре, поэтому мод не мешает входу на серверы. */
public final class Sounds {
    static void play(String name, float volume, float pitch) {
        if (Config.SOUNDS.get()) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvent.createVariableRangeEvent(SlapHands.id(name)), pitch, volume));
        }
    }

    private Sounds() {
    }
}
