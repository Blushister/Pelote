package fr.arcadia.pelote.cable;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** What a pipe carries, one capsule model each, with the most one connection sends in a batch. */
public enum Cargo {
    ITEMS(64), ENERGY(20_000), FLUID(8_000), CHEMICAL(8_000);

    public final int batch;

    Cargo(int batch) {
        this.batch = batch;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component label() {
        return Component.translatable("pelote.cable.cargo." + key());
    }
}
