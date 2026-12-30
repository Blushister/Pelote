package fr.arcadia.pelote.cable;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** What a pipe carries, one capsule model each. */
public enum Cargo {
    ITEMS, ENERGY, FLUID, CHEMICAL;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component label() {
        return Component.translatable("pelote.cable.cargo." + key());
    }
}
