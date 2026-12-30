package fr.arcadia.pelote.cable;

/** How a sending connection chooses among receivers of equal priority. */
public enum Share {
    NEAREST, ROUND_ROBIN, FARTHEST, RANDOM
}
