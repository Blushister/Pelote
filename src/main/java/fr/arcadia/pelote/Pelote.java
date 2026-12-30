package fr.arcadia.pelote;

import com.mojang.logging.LogUtils;
import fr.arcadia.pelote.cable.PeloteConfig;
import fr.arcadia.pelote.cable.PeloteContent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/** One cable for items, energy, fluids and, with Mekanism, gases. */
@Mod(Pelote.MOD_ID)
public final class Pelote {
    public static final String MOD_ID = "pelote";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Pelote(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, PeloteConfig.SPEC);
        PeloteContent.register(modEventBus);
    }
}
