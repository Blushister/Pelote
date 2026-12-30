package fr.arcadia.pelote.cable;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;

/**
 * The only class that knows Mekanism: gases are its own kind of storage. Its methods are only reached when
 * {@link #LOADED} is true, and their signatures name no Mekanism type, so the mod loads without it.
 */
final class MekanismBridge {
    static final boolean LOADED = ModList.get().isLoaded("mekanism");

    private MekanismBridge() {
    }

    @SuppressWarnings("unchecked")
    static BlockCapability<Object, Direction> capability() {
        return (BlockCapability<Object, Direction>) (BlockCapability<?, ?>) mekanism.common.capabilities.Capabilities.CHEMICAL.block();
    }

    /** Both are chemical handlers. Returns the amount that arrived; what is refused goes back to the source. */
    static int move(Object from, Object to, int budget) {
        IChemicalHandler source = (IChemicalHandler) from;
        IChemicalHandler receiver = (IChemicalHandler) to;
        ChemicalStack offered = source.extractChemical(budget, Action.SIMULATE);
        if (offered.isEmpty()) {
            return 0;
        }
        long accepted = offered.getAmount() - receiver.insertChemical(offered, Action.SIMULATE).getAmount();
        if (accepted <= 0) {
            return 0;
        }
        ChemicalStack taken = source.extractChemical(offered.copyWithAmount(accepted), Action.EXECUTE);
        if (taken.isEmpty()) {
            return 0;
        }
        ChemicalStack refused = receiver.insertChemical(taken, Action.EXECUTE);
        if (!refused.isEmpty()) {
            source.insertChemical(refused, Action.EXECUTE);
        }
        return (int) (taken.getAmount() - refused.getAmount());
    }
}
