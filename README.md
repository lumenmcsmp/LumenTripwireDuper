# LumenTripwireDuper (26.3, Fabric, JDK 25)

![LumenTripwireDuper](docs/thumbnail.png)

**Report issues to:** https://github.com/lumenmcsmp/LumenTripwireDuper/issues

Renamed from TripwireDuper (1.3.0). Mod id is now `lumentripwireduper`; the command is `/lumentripwireduper reload`. The old `config/tripwireduper.json` is copied once to the new name on first start and left in place.

Clean reimplementation of TripWireDuper 1.0.3 (CC0) with a configurable output.

Build: `./gradlew build` -> `build/libs/lumentripwireduper-<version>.jar`

## Config: `config/lumentripwireduper.json`
Created on first launch. Apply edits with `/lumentripwireduper reload` (op level 2).

- `outputs`: list of `{ item, minCount, maxCount, chance }`. Each entry is rolled separately per trigger;
  counts above the item's max stack size are split into several item entities.
  Example: `{ "item": "minecraft:diamond", "minCount": 3, "maxCount": 5, "chance": 0.5 }`
- `cooldownTicks`, `pickupDelayTicks`, `minecartWindowTicks`, `doorWindowTicks`
- `maxTripwireLength`, `maxEntitiesPerTrigger`, `cleanupIntervalTicks`
- `spawnForwardOffset`, `spawnYOffset`, `spawnSpeed`, `spawnUpwardSpeed`
- `enabled`: master switch

### StringDuper-style safeguards (1.4.0, all off by default)
Same file. `activationRadius` (0 = off, 64 in StringDuper), `maxActiveFarms` and `maxActiveFarmsPerLevel` (0 = unlimited; StringDuper: 32 and 16) with `activeWindowTicks` (how long a farm counts as active after its last output), `blockOverlappingFarms` (farms whose tripwire lines cross are both refused), `debug`, `playerMessages` and `messageCooldownTicks`. **Tick mode**: `tickMode: true` makes every valid farm the mod has seen produce on its own each `tickIntervalTicks` (default 20), `tickBatch` rolls of the output each time, `revalidateTicks` between validity checks; the minecart trigger is off while it is on. Idea credit: the StringDuper mod's feature list, no code used.

### Menu
`/lumentripwireduper` opens a chest window (no client mod needed): pick 1 to 64 per second, switch automatic/minecart mode, output into a chest or as items, the chest radius, reload.

### One hook per second, up to 64 (1.5.0)
Defaults now: `tickMode: true` (every valid farm produces by itself once per second, no minecart needed) and `directToChest: true`. `/lumentripwireduper multiplier <1-64>` sets how many times the output is rolled each second (= `tickBatch`, saved to the file). `/lumentripwireduper mode tick|minecart` and `/lumentripwireduper chest on|off` switch the other two. This replaces the StringDupersReturn mod: remove its jar and use this one.

### Output straight into a chest (1.5.0)
`directToChest: true` puts the output into the closest chest, barrel or hopper within `chestRadius` (3) blocks of the tripwire hook instead of spawning item entities: no entities, no lag, nothing to pick up. If the container is full or missing, `dropWhenChestFull` (true) drops the items as before; false loses them. The container is found on the first output and remembered per hook. Combine with `tickMode` for a farm that fills a chest by itself.

Server-side only: players don't need to install it. No output while the `block_drops` game rule is off.
The output is always a new, plain item of the configured type: nothing is copied from existing stacks.

Tests: `./gradlew test` and `./gradlew runServerTest` (headless dedicated server on port 25857).
