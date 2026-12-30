package fr.arcadia.pelote.cable;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;

/** The settings of one kind of cargo on one connection. */
public final class CargoSettings {
    public static final int CHANNELS = 5;
    public static final int MAX_PRIORITY = 9;
    /** Amounts a receiver can be told to keep; 0 is no limit. */
    public static final int[] KEEP_STEPS = {0, 1, 8, 16, 32, 64, 128, 256, 512, 1024};

    PortMode mode = PortMode.INSERT;
    /** 0 is no colour. A sender only reaches the receivers of its own channel. */
    int channel;
    int priority;
    Share share = Share.NEAREST;
    /** Index in {@link #KEEP_STEPS}. */
    int keep;
    RedstoneRule redstone = RedstoneRule.IGNORED;
    /** The face of the machine to use; null lets the cable find it. */
    @Nullable
    Direction aim;

    public PortMode mode() {
        return mode;
    }

    public int channel() {
        return channel;
    }

    public int priority() {
        return priority;
    }

    public Share share() {
        return share;
    }

    public int keepAmount() {
        return KEEP_STEPS[keep];
    }

    public RedstoneRule redstone() {
        return redstone;
    }

    @Nullable
    public Direction aim() {
        return aim;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("mode", mode.name());
        tag.putByte("channel", (byte) channel);
        tag.putByte("priority", (byte) priority);
        tag.putString("share", share.name());
        tag.putByte("keep", (byte) keep);
        tag.putString("redstone", redstone.name());
        if (aim != null) {
            tag.putString("aim", aim.getName());
        }
        return tag;
    }

    /** A missing or unknown value keeps the default. */
    void load(CompoundTag tag) {
        mode = named(PortMode.class, tag.getString("mode"), PortMode.INSERT);
        channel = Mth.clamp(tag.getByte("channel"), 0, CHANNELS - 1);
        priority = Mth.clamp(tag.getByte("priority"), -MAX_PRIORITY, MAX_PRIORITY);
        share = named(Share.class, tag.getString("share"), Share.NEAREST);
        keep = Mth.clamp(tag.getByte("keep"), 0, KEEP_STEPS.length - 1);
        redstone = named(RedstoneRule.class, tag.getString("redstone"), RedstoneRule.IGNORED);
        aim = Direction.byName(tag.getString("aim"));
    }

    static <E extends Enum<E>> E named(Class<E> type, String name, E fallback) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return fallback;
    }
}
