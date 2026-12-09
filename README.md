# Applied Neural Processing

![Applied Neural Processing](docs/banner.png)

An addon for **Applied Energistics 2** (NeoForge 1.21.1) that plans whole recipe trees for you and runs them on any
machine.

Pick a target item, fluid or gas, and a terminal works out every step down to the raw materials. Switch steps to
other recipes, stop the tree where you like, then encode the result: either one normal AE2 pattern per step, or a
single **Neural Pattern** that carries the whole tree. A **Neural Cortex** offers every step to your crafting CPUs,
and **Synapse Buses** drive the machines: they push the ingredients in and pull the results back, no import bus or
interface needed.

**Status: 0.1.0.** Fully playable; balancing and a config are still to come.

## Content

- **Neural Planning Terminal:** a terminal with a node graph of the full recipe tree.
  - Choose the target by search or by dragging it from JEI.
  - Switch between recipes per step, stop branches, pick variants for tag ingredients.
  - Steps the network can already craft, or items in storage, can end the tree.
  - Encodes one AE2 pattern per step into an output stack of up to 1024 patterns. It uses blank patterns from the
    network, all or nothing, and skips steps that already sit in a pattern provider.
- **Neural Encoding Terminal:** the same planner, but it encodes one **Neural Pattern** with up to 256 steps.
  - The pattern keeps its plan. Right-click the terminal with a pattern to load it, change it and re-encode it in
    place.
- **Neural Cortex:** the pattern provider for Neural Patterns.
  - It holds 9 patterns and offers every step to the network as a normal pattern, so the AE2 crafting CPU does all
    the scheduling.
  - It has a priority, a read-only view of each stored plan, and a list of which bus handles which step.
- **Synapse Bus:** sits on a machine and runs the steps it has selected (single steps, whole recipe types, or
  everything).
  - It pushes all inputs at once and pulls the expected outputs back into the network.
  - Items and fluids work everywhere, gases with Applied Mekanistics.
  - Settings: blocking mode, insert and extract side, speed cards (faster return), capacity cards (1, 8 or 64 pushes
    per tick).
  - Works with the Molecular Assembler for crafting steps.
- **Any machine, any mod:** recipes come from JEI when it is installed, so machines from other mods work without
  extra support. Without JEI the terminals still know crafting, smelting, stonecutting, the Inscriber and the
  Charger.
- **JEI view:** press R on a Neural Pattern to see every step with its inputs, outputs and machine.
- **Neural Processor chain:**
  1. Amethyst, fluix and sky dust react in water into Neural Crystals.
  2. The Charger charges them. With Advanced AE, the Reaction Chamber does it in bulk.
  3. The Inscriber, using the Neural Processor Press, turns them into the Neural Processor.
- **Guide:** every block and item has pages in AE2's in-game guide, under *Neural Processing*.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1.x
- Applied Energistics 2 19.2.20 or newer within 19.2.x
- Optional:
  - JEI (strongly recommended: recipe source for every mod)
  - ae2jeiintegration and Applied Mekanistics (gases)
  - Advanced AE (Reaction Chamber recipe)

## Building

The jars of AE2, GuideME, JEI and ae2jeiintegration are not part of this repository. Copy them into `libs/`:

- `appliedenergistics2-19.2.20.jar`
- `guideme-21.1.22.jar`
- `jei-1.21.1-neoforge-19.76.1.484.jar`
- `ae2jeiintegration-1.2.1.jar`

The gas test additionally needs Mekanism and Applied Mekanistics in `libs/test/`.

- `gradlew build` builds the mod jar into `build/libs/`.
- `gradlew test` runs the unit tests of the planner.
- `gradlew runGameTestServer` runs the gametests. The mod jars go into `run/mods/`.
- `gradlew runClient -PguideCheck` starts a client that compiles every guide page at startup and logs errors.

## Credits and license

The code and all own assets are licensed under the GNU Lesser General Public License v3.0 only (LGPL-3.0-only), the
same as Applied Energistics 2. See `LICENSE` and `LICENSE-GPL`.

Some textures are recoloured from other mods. Their own licences apply to those files:

- The pattern textures are derived from Applied Energistics 2 (CC BY-NC-SA 3.0). Because of them, the mod must not be
  used commercially.
- The processor and circuit textures are derived from ExtendedAE (LGPL-3.0).

Details are in `src/main/resources/assets/aenpu/textures/item/texture_credits.txt`. The mod references AE2 at runtime
and does not bundle it.
