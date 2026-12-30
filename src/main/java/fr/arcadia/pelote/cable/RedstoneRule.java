package fr.arcadia.pelote.cable;

/** When a connection works, according to the signal its pipe receives. */
public enum RedstoneRule {
    IGNORED, WHEN_POWERED, WHEN_UNPOWERED;

    boolean allows(boolean powered) {
        return this == IGNORED || powered == (this == WHEN_POWERED);
    }
}
