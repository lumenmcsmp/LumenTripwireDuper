# TripwireDuper (26.3, Fabric, JDK 25)

![TripwireDuper](docs/thumbnail.png)

**Report issues to:** https://github.com/lumenmcsmp/TripwireDuper/issues

Clean reimplementation of TripWireDuper 1.0.3 (CC0) with a configurable output.

Build: `./gradlew build` -> `build/libs/tripwireduper-<version>.jar`

## Config: `config/tripwireduper.json`
Created on first launch. Apply edits with `/tripwireduper reload` (op level 2).

- `outputs`: list of `{ item, minCount, maxCount, chance }`. Each entry is rolled separately per trigger;
  counts above the item's max stack size are split into several item entities.
  Example: `{ "item": "minecraft:diamond", "minCount": 3, "maxCount": 5, "chance": 0.5 }`
- `cooldownTicks`, `pickupDelayTicks`, `minecartWindowTicks`, `doorWindowTicks`
- `maxTripwireLength`, `maxEntitiesPerTrigger`, `cleanupIntervalTicks`
- `spawnForwardOffset`, `spawnYOffset`, `spawnSpeed`, `spawnUpwardSpeed`
- `enabled`: master switch
