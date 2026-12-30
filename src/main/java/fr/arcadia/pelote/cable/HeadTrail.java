package fr.arcadia.pelote.cable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The suspicious trail of the head: the cables it went through turn brown for a moment. Only the picture changes, on this
 * client: the dye of the cable is left alone.
 */
final class HeadTrail {
    static final int BROWN = 0xFF7A4A21;
    private static final int LASTS_TICKS = 60;
    private static final Map<BlockPos, Long> UNTIL = new HashMap<>();

    private HeadTrail() {
    }

    static boolean stains(BlockPos pos) {
        return UNTIL.containsKey(pos);
    }

    static void stain(BlockPos pos, long now) {
        if (UNTIL.put(pos, now + LASTS_TICKS) == null) {
            repaint(pos);
        }
    }

    static void fade(long now) {
        for (Iterator<Map.Entry<BlockPos, Long>> entries = UNTIL.entrySet().iterator(); entries.hasNext(); ) {
            Map.Entry<BlockPos, Long> entry = entries.next();
            if (entry.getValue() <= now) {
                entries.remove();
                repaint(entry.getKey());
            }
        }
    }

    static void clear() {
        UNTIL.clear();
    }

    /** The neighbours too: their arms fade towards this colour. */
    private static void repaint(BlockPos pos) {
        Minecraft.getInstance().levelRenderer.setBlocksDirty(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1,
            pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
    }
}
