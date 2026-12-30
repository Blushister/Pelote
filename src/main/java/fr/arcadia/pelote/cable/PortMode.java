package fr.arcadia.pelote.cable;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** What a connection does with one kind of resource of the machine it touches. */
public enum PortMode {
    /** Receives from the network. */
    INSERT,
    /** Takes from the machine and sends it to the INSERT connections. */
    EXTRACT,
    OFF;

    public Component label() {
        return Component.translatable("pelote.cable.mode." + name().toLowerCase(Locale.ROOT));
    }
}
