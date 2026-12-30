package fr.arcadia.pelote.cable;

import net.neoforged.neoforge.common.ModConfigSpec;

/** The settings of a server. The values of the tiers are data, see {@link TierStats}. */
public final class PeloteConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue INTERVAL = BUILDER
        .comment("Ticks between two batches of a sending connection")
        .defineInRange("intervalTicks", 10, 1, 200);
    public static final ModConfigSpec.IntValue NODES_PER_PLAYER = BUILDER
        .comment("Most nodes one player can have placed, 0 for no limit")
        .defineInRange("maxNodesPerPlayer", 0, 0, 100_000);
    public static final ModConfigSpec.IntValue NODES_PER_FREQUENCY = BUILDER
        .comment("Most nodes of one player on one frequency, 0 for no limit")
        .defineInRange("maxNodesPerFrequency", 0, 0, 100_000);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private PeloteConfig() {
    }
}
