# Changelog

## 1.7.0
- Commands: everything the mod offers now hangs from the single `/lumen` root (see the table in LumenMC `docs/COMANDOS.md`). The old `/lumen*` roots are gone, with no aliases.

## 1.6.0
- Chest sink only uses chests, barrels and hoppers (no furnaces, dispensers, etc.).

## 1.5.0
- Chest window: `/lumentripwireduper` (multiplier presets, mode, chest, radius, reload).
- Defaults: tickMode and directToChest on (1 output per second). New commands `multiplier <1-64>`, `mode tick|minecart`, `chest on|off` (saved to the config).
- `directToChest`, `chestRadius`, `dropWhenChestFull`: output goes straight into a nearby chest/barrel/hopper instead of item entities.
- Removed the `/tripwireduper` alias: the command is `/lumentripwireduper` only.

## 1.4.0
- **StringDuper-style safeguards**, all off by default so nothing changes until you turn them on (ideas taken from the StringDuper mod's feature list; no code taken, it is All Rights Reserved):
  - `activationRadius`: only produce while a player is within N blocks of the hook (StringDuper uses 64).
  - `maxActiveFarms` / `maxActiveFarmsPerLevel`: cap the farms producing at once (server wide / per dimension; StringDuper uses 32 / 16). A farm counts as active for `activeWindowTicks` after its last output; a farm that is already active never gets cut by the cap, only a newcomer is refused.
  - `blockOverlappingFarms`: two farms whose tripwire lines cross or overlap both stay disabled.
  - **Tick mode** (`tickMode`): a valid farm the mod has seen produces by itself every `tickIntervalTicks` (20 = one second), `tickBatch` rolls each time, with validity re-checked at most every `revalidateTicks`. The minecart trigger is off in this mode. A broken hook or string switches the farm off until it is rebuilt and updated; farms in unloaded chunks sleep.
  - `debug` logs why a farm was refused and what it produced; `playerMessages` tells players within 16 blocks why a farm is off (limit reached / overlap), at most once per `messageCooldownTicks` per farm, in English or Spanish.
- Tests: the gate decisions, the line-overlap geometry and the config clamps (`FarmGateTest`). The headless server test still passes. Tick mode itself is not exercised in a real world yet.

## 1.3.2
- Command messages in Spanish for es_* clients (resolved on the server) and es_ar mod description.

## 1.3.1
- Fixed: a huge `maxCount` in the config crashed the server on the next trigger.
- Fixed: the duper kept producing items with the `block_drops` game rule off.
- Fixed: `reload` said "config reloaded" when the file could not be read.

## 1.3.0
- Renamed from TripwireDuper to LumenTripwireDuper. Mod id `lumentripwireduper`, package `dev.lumenmc.tripwireduper`, jar `lumentripwireduper-<version>.jar`.
- Config moved to `config/lumentripwireduper.json`; an existing `config/tripwireduper.json` is copied once on first start (the old file is left untouched).
- Command is now `/lumentripwireduper reload`; `/tripwireduper` stays as an alias.
- The mod registers no blocks, items or entities and has no network channels, so worlds are unaffected.

## 1.2.0
- Dropped the hopper mixin and the state tracker's extra bookkeeping.
