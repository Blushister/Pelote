# Pelote: Universal Cables

*Server-side first optimisation.*

One thin cable for items, energy, fluids and, with Mekanism, gases. It works with any mod that exposes the standard
NeoForge item, energy or fluid capability. Minecraft 1.21.1, NeoForge 21.1.

- The cable joins machines by itself, by any face, below included: where a face offers nothing, it goes through
  another one of the block. Right click a connection to set it: receive, send or off, channel, priority,
  sharing, amount to keep, redstone, the face of the machine to use, and a 9-slot item filter (item, tag or mod, with a destination per slot).
- A dye colours the rails to tell lines apart; a water bucket washes it off. Nothing is consumed.
- A cable touching no machine has no block entity and no tick (a dyed one has a block entity, without a tick).

## Tools

- **Network Probe**: right click a cable. While you hold it, the network is drawn through the walls, dots run from the
  senders to the receivers, each connection gets a coloured frame and a sign says what blocks it.
- **Settings Stamp**: sneak and right click a connection to take its settings, right click another to apply them.

## Build

Copy `Mekanism-1.21.1-10.7.19.85.jar` into `libs/`, then `./gradlew jar`.

## License

[LGPL-3.0-only](COPYING.LESSER), which adds its permissions to the [GPL-3.0](COPYING).
