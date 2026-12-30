package fr.arcadia.pelote.cable;

import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Moves one cargo from a source to a receiver: simulate, take what fits, give back what is refused after all, so that
 * nothing is created or lost. Each method returns the amount that arrived.
 */
final class Transfer {
    private Transfer() {
    }

    static int energy(IEnergyStorage source, IEnergyStorage receiver, int budget) {
        int accepted = receiver.receiveEnergy(source.extractEnergy(budget, true), true);
        if (accepted <= 0) {
            return 0;
        }
        int taken = source.extractEnergy(accepted, false);
        int received = receiver.receiveEnergy(taken, false);
        source.receiveEnergy(taken - received, false);
        return received;
    }

    static int fluid(IFluidHandler source, IFluidHandler receiver, int budget) {
        FluidStack offered = source.drain(budget, IFluidHandler.FluidAction.SIMULATE);
        if (offered.isEmpty()) {
            return 0;
        }
        int accepted = receiver.fill(offered, IFluidHandler.FluidAction.SIMULATE);
        if (accepted <= 0) {
            return 0;
        }
        FluidStack taken = source.drain(offered.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
        if (taken.isEmpty()) {
            return 0;
        }
        int received = receiver.fill(taken, IFluidHandler.FluidAction.EXECUTE);
        if (received < taken.getAmount()) {
            source.fill(taken.copyWithAmount(taken.getAmount() - received), IFluidHandler.FluidAction.EXECUTE);
        }
        return received;
    }
}
