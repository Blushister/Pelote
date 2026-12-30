package fr.arcadia.pelote.cable;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** What one face of a pipe is joined to. A pipe taking from its machine shows it. */
public enum CableSide implements StringRepresentable {
    NONE, PIPE, MACHINE, PULL;

    public boolean isMachine() {
        return this == MACHINE || this == PULL;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
