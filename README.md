# Shinigami Zero

A from-scratch, vanilla-legal Minecraft client companion. **Shinigami Zero** (`shinigami0`), a Gabriel-like archangel speaking through your body, kills the instructed target, keeps you alive, dodges incoming damage, and learns per-player fighting styles that persist outside the mod.

## What it is

- **Fabric**, **Minecraft 26.1 – 26.3** (`>=26.1 <26.4`), **Java 25**, client-only.
- **Off on join.** Only a command or keybind arms it. Any real keypress releases control for ~1.5 s. `V` / `.panic` releases everything.
- **One target.** `.kill player <name>`, `.kill mob <type>`, `.kill nearest`, `.defend`, or `.possess`. No random targets, no targeting through walls; line-of-sight is required, 360° threats are handled independently.
- **Vanilla legal.** Sword/axe only; attack inside `min(3.0, entityInteractionRange())`; normal cooldown; visible rotation; no silent aim, no packet tricks, no invulnerability, no reach. Spear/mace are recognized as *threats*, not used as our weapons.
- **Learns.** Per-player profiles + 12-style/player library; a new attack windup proposes a style (`.learn ask/auto/off`, `.learn confirm` / `.learn discard`); `.copy`. Persisted under `/sdcard/shini0/` or `<gameDir>/shini0/`. Survives reinstall; `.export` / `.import` training packs; `.reload`.
- **Personality.** Public: **"LET ME TAKE CONTROL."**, **"Switch."**, **"YOU INSIGNIFICANT FUCK!"**, **"IS THIS WHAT I LOST TO?!"**, taunts, cleared. Local grey thoughts for everything else. Rate-limited.

## Requirements

- A [Fabric Loader](https://fabricmc.net) client, **Fabric Loader 0.20.1+**.
- **Fabric API** (0.155.4+ recommended) matching your Minecraft version.
- **Java 25** runtime.

## Install

1. Install Fabric for your Minecraft 26.x version and Fabric API.
2. Drop `shinigami0-<version>.jar` into `.minecraft/mods`.
3. In-game: `.help`, press `R`, or `G`.

## Commands (`.`, client-side, never sent to the server)

| Command | Effect |
|---|---|
| `.on` / `.off` | Arm / disarm (`.on` with no order = defend-only) |
| `.kill player <name>` | Lock one player (needs line of sight; chases last-seen) |
| `.kill mob <type>` | Lock nearest visible mob of that type |
| `.kill nearest` | Lock nearest visible valid threat |
| `.defend` | Only fight what attacks you |
| `.possess` | Accept the pending **"LET ME TAKE CONTROL."** offer (30 s) |
| `.stop` | Clear target, release control |
| `.panic` | Emergency release everything |
| `.status` | State, target, threats, dodge, attacks, style |
| `.dodge on/off` · `.shield on/off` · `.eat on/off` · `.hud on/off` | Toggles |
| `.weapon auto/sword/axe` | Weapon policy |
| `.learn ask/auto/off` · `.learn confirm` · `.learn discard` · `.learn` | Style learning |
| `.style list/show/name/delete <id>` | Style library |
| `.copy <player>` | Adopt a player's observed style |
| `.export` · `.import <file>` · `.reload` | Training packs / re-read disk |
| `.gui` · `.help` | Screen / list |

## Keybinds (defaults; rebind in Controls → Shinigami Zero)

- `R` arm/disarm · `G` GUI · `P` possess · `V` panic · `H` HUD.
- Any physical movement/jump/sneak/sprint/attack/use/hotbar key = manual override ~1.5 s. HUD shows `MANUAL`.

## GUI (`.gui` / `G`)

Compact screen; every button changes real state: arm, possess, dodge, HUD, shield, eat, weapon, learn, copy, stop, panic, close. No text fields; targeting is a command.

## Data (`/sdcard/shini0/`, fallback `<gameDir>/shini0/`)

`config.json`, `profiles/<uuid>.json`, `styles/<id>.json`, `matches/YYYY-MM-DD.jsonl`, `notes/`, `exports/`. Atomic writes, safe defaults, recreated if deleted. Keybinds are vanilla; toggles persist.

## Build

```sh
gradle build            # Gradle 9.8.2, Java 25
gradle selfcheck        # assert-based pure-Java self-check
gradle simulate         # headless duel trainer, 10k duels
```

Jar: `build/libs/shinigami0-<version>.jar`. **No runtime dependencies** beyond Fabric API + Minecraft + JDK; no Baritone, no bundled code, no network, no server component.

### CI (this repo)

`.github/workflows/build.yml` builds on every push/PR, uploads a `shinigami0` artifact, and on tags `vX.Y.Z` publishes a GitHub Release with the mod jar. Tag version is used for `mod_version`. **You do not need to build locally** — download the artifact from Actions or a Release.

### Publish a release

1. Push to `main`.
2. `git tag v0.1.0 && git push origin v0.1.0`.
3. Actions runs `gradle build -Pmod_version=0.1.0`, attaches `shinigami0-0.1.0.jar`, creates a Release.

## License

All rights reserved. The old Shinigami 1.0.7 mod and Baritone are reference-only; no code is copied or bundled, and neither is included here.
