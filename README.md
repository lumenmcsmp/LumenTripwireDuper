# LumenTripwireDuper (26.3, Fabric, JDK 25)

![LumenTripwireDuper](docs/thumbnail.png)

**Report issues to:** https://github.com/lumenmcsmp/LumenTripwireDuper/issues

Renamed from TripwireDuper (1.3.0). Mod id is now `lumentripwireduper`; the command is `/lumentripwireduper reload` (`/tripwireduper reload` still works as an alias). The old `config/tripwireduper.json` is copied once to the new name on first start and left in place.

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

Server-side only: players don't need to install it. No output while the `block_drops` game rule is off.
The output is always a new, plain item of the configured type: nothing is copied from existing stacks.

Tests: `./gradlew test` and `./gradlew runServerTest` (headless dedicated server on port 25857).
