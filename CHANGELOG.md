# Changelog

## 1.3.0
- Renamed from TripwireDuper to LumenTripwireDuper. Mod id `lumentripwireduper`, package `dev.lumenmc.tripwireduper`, jar `lumentripwireduper-<version>.jar`.
- Config moved to `config/lumentripwireduper.json`; an existing `config/tripwireduper.json` is copied once on first start (the old file is left untouched).
- Command is now `/lumentripwireduper reload`; `/tripwireduper` stays as an alias.
- The mod registers no blocks, items or entities and has no network channels, so worlds are unaffected.

## 1.2.0
- Dropped the hopper mixin and the state tracker's extra bookkeeping.
