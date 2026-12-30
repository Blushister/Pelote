package fr.arcadia.pelote.cable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.arcadia.pelote.Pelote;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * What a tier allows, read from the data map {@code pelote:tier} of the cable item (basic) and of the three upgrade
 * items, so that a datapack or KubeJS can change it.
 *
 * @param items      the most one connection sends in a batch, then the same for energy, fluids and gases
 * @param range      how far in blocks a node of this tier links, -1 for any distance
 * @param dimensions whether a node of this tier links to another dimension
 */
public record TierStats(int items, int energy, int fluid, int chemical, int range, boolean dimensions) {
    /** When a datapack removed the entry: nothing moves and no node links. */
    static final TierStats NONE = new TierStats(0, 0, 0, 0, 0, false);

    private static final Codec<TierStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.intRange(0, Integer.MAX_VALUE).fieldOf("items").forGetter(TierStats::items),
        Codec.intRange(0, Integer.MAX_VALUE).fieldOf("energy").forGetter(TierStats::energy),
        Codec.intRange(0, Integer.MAX_VALUE).fieldOf("fluid").forGetter(TierStats::fluid),
        Codec.intRange(0, Integer.MAX_VALUE).fieldOf("chemical").forGetter(TierStats::chemical),
        Codec.intRange(-1, Integer.MAX_VALUE).fieldOf("range").forGetter(TierStats::range),
        Codec.BOOL.fieldOf("dimensions").forGetter(TierStats::dimensions)
    ).apply(instance, TierStats::new));

    public static final DataMapType<Item, TierStats> TYPE = DataMapType
        .builder(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "tier"), Registries.ITEM, CODEC)
        .synced(CODEC, true)
        .build();

    public int batch(Cargo cargo) {
        return switch (cargo) {
            case ITEMS -> items;
            case ENERGY -> energy;
            case FLUID -> fluid;
            case CHEMICAL -> chemical;
        };
    }
}
