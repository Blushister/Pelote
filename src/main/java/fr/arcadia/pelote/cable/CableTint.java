package fr.arcadia.pelote.cable;

import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * The colour of the white parts of a pipe. Each arm is cut in {@link #STEPS} slices, so that two colours that meet fade
 * into each other: half of the way on each side of the joint. Tint index 0 is the pipe's own colour, then one index per
 * slice of each arm, in the order of {@link Direction#values()}, from the middle outwards. The core, between the rails,
 * takes the colour of the tier: {@link #CORE} plus the arm, or plus six for the middle.
 */
final class CableTint implements BlockColor {
    static final int STEPS = 3;
    private static final int WHITE = -1;
    private static final int CORE = 100;
    /** By tier: the graphite of a bare cable, then Mekanism's red, blue and purple. */
    private static final int[] TIERS = {0xFF3e494f, 0xFFD8392F, 0xFF2B8AE5, 0xFF9146DC};

    @Override
    public int getColor(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (level == null || pos == null) {
            return WHITE;
        }
        if (tintIndex >= CORE) {
            return TIERS[tierAt(level, pos, tintIndex - CORE).ordinal()];
        }
        int own = colourAt(level, pos);
        if (tintIndex <= 0) {
            return own;
        }
        BlockPos next = pos.relative(Direction.values()[(tintIndex - 1) / STEPS]);
        if (!(level.getBlockState(next).getBlock() instanceof CableBlock)) {
            return own;
        }
        float towardsNext = 0.5F * ((tintIndex - 1) % STEPS + 0.5F) / STEPS;
        return FastColor.ARGB32.lerp(towardsNext, own, colourAt(level, next));
    }

    /** An arm to an upgraded connection has its tier; the middle and the other arms the best one of this pipe. */
    private static Tier tierAt(BlockAndTintGetter level, BlockPos pos, int arm) {
        if (!(level.getBlockEntity(pos) instanceof CableBlockEntity pipe)) {
            return Tier.BASIC;
        }
        Tier own = arm < 6 ? pipe.shownTier(Direction.values()[arm]) : Tier.BASIC;
        if (own != Tier.BASIC) {
            return own;
        }
        for (Direction side : Direction.values()) {
            if (pipe.shownTier(side).compareTo(own) > 0) {
                own = pipe.shownTier(side);
            }
        }
        return own;
    }

    /** Lightened: the dyes of the game are too dark to read against the graphite core. */
    private static int colourAt(BlockAndTintGetter level, BlockPos pos) {
        if (HeadTrail.stains(pos)) {
            return HeadTrail.BROWN;
        }
        return level.getBlockEntity(pos) instanceof CableBlockEntity pipe && pipe.color() != null
            ? FastColor.ARGB32.lerp(0.3F, pipe.color().getTextureDiffuseColor(), WHITE) : WHITE;
    }
}
