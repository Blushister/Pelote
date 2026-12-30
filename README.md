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
- **Label Gun**: right click in the air to write a name, right click a connection to stick it on (sneak to remove it).
  The name shows on the probe, in the window and in the list of destinations.

## Tiers

Mekanism's four tiers. A bare cable is **basic**; an **advanced**, **elite** or **ultimate upgrade** used on a
connection raises what that connection sends. Take it back with the tier key of the window; it also drops with the cable.
The middle of an upgraded connection, and the crystals of an upgraded node, take the colour of the tier: red,
blue or purple.
With Mekanism the upgrades are crafted from its alloys and control circuits, otherwise from vanilla materials.

| Per batch (0.5 s) | Items | Energy | Fluids | Gases | Node range |
|---|---|---|---|---|---|
| Basic | 1 | 32 kFE | 2.5 B | 7.5 B | 128 blocks |
| Advanced | 16 | 512 kFE | 10 B | 20 B | 512 blocks |
| Elite | 32 | 4.096 MFE | 80 B | 640 B | any distance |
| Ultimate | 64 | 32.768 MFE | 320 B | 2,560 B | any distance and dimension |

## Node

Put a node against cables: it joins them to the cables of every other node of yours on the same frequency, for items,
energy, fluids and gases, as far as both nodes' tiers allow. Right click it to write the frequency. Upgrades go on it
as on a connection; sneak and right click with an empty hand takes the upgrade back. It holds nothing and has no tick.
Both sides have to be loaded: it loads no chunk.

## Changing the values

- **Recipes** are ordinary JSON recipes: a datapack or KubeJS replaces or removes them.
- **Tiers** are read from the item data map `pelote:tier`. A datapack, or `kubejs/data/`, overrides it with
  `data/pelote/data_maps/item/tier.json`; `range` -1 is any distance. The entry of `pelote:cable` is the basic tier:

  ```json
  {
    "values": {
      "pelote:cable": {
        "replace": true,
        "value": {"items": 8, "energy": 64000, "fluid": 5000, "chemical": 7500, "range": 256, "dimensions": false}
      }
    }
  }
  ```

- **Server config** (`pelote-server.toml`): ticks between batches, and how many nodes a player may place, in all and
  per frequency (no limit by default).

## Build

Copy `Mekanism-1.21.1-10.7.19.85.jar` into `libs/`, then `./gradlew jar`.

## License

[LGPL-3.0-only](COPYING.LESSER), which adds its permissions to the [GPL-3.0](COPYING).
