package fr.arcadia.pelote.cable;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;

import java.util.Locale;

/** Mekanism's four tiers. A bare cable or node is basic; an upgrade item gives one of the others. */
public enum Tier implements StringRepresentable {
    BASIC, ADVANCED, ELITE, ULTIMATE;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Override
    public String getSerializedName() {
        return key();
    }

    public Component label() {
        return Component.translatable("pelote.cable.tier." + key());
    }

    static Tier byKey(String key) {
        for (Tier tier : values()) {
            if (tier.key().equals(key)) {
                return tier;
            }
        }
        return BASIC;
    }

    /** The upgrade item of this tier, null for the basic one. */
    public Item upgrade() {
        return this == BASIC ? null : PeloteContent.UPGRADES.get(this).get();
    }

    /** The values of this tier, as the datapack states them. */
    public TierStats stats() {
        Item item = this == BASIC ? PeloteContent.PIPE_ITEM.get() : upgrade();
        TierStats stats = item.builtInRegistryHolder().getData(TierStats.TYPE);
        return stats == null ? TierStats.NONE : stats;
    }
}
