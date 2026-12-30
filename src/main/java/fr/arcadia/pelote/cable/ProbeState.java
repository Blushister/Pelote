package fr.arcadia.pelote.cable;

/** What a connection is doing, the most telling first: it is what a connection with several cargos shows. */
public enum ProbeState {
    SENDING(0x4FE36B), FULL(0xFF4D3D), NO_RECEIVER(0xFF4D3D), REDSTONE(0xFF4D3D), EMPTY(0xFFC25C), RECEIVING(0x4FB4FF),
    NO_ACCESS(0x8A8F99), OFF(0x8A8F99);

    final int colour;

    ProbeState(int colour) {
        this.colour = colour;
    }

    /** Whether the connection gets a sign above it: something the player may want to fix. */
    boolean isWorthSaying() {
        return this == FULL || this == NO_RECEIVER || this == REDSTONE || this == EMPTY || this == NO_ACCESS;
    }
}
