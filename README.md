# AntiCheat Tester (Fabric 1.21.4, client-side)

For testing the anticheat on a server YOU own/administer.

## Build
1. Easiest: generate a blank project at https://fabricmc.net/develop/template/ (1.21.4),
   then copy `src/` over the template's `src/` (replace fabric.mod.json / mixins json).
   Or use this folder directly: run `gradle wrapper` once, then `./gradlew build`.
2. Needs JDK 21.
3. Jar appears in `build/libs/` (use the one without `-sources`). Drop it in `.minecraft/mods`
   with Fabric Loader + Fabric API.

## Use
Right Shift opens the GUI. Click a module to toggle, -/+ to adjust its value, hover for a description.
Modules: Fly, Speed, Sprint, Step, Jesus, Spider, Glide, AirJump, HighJump, NoSlow | KillAura, Criticals, Velocity, Spin | Nuker, Scaffold, FastPlace, Freecam | NoFall, GndSpoof, Timer, Blink, SpecAlert
Tip: if buttons are cut off, lower GUI Scale in Video Settings.

## No local setup: build on GitHub
1. Create a new (private) GitHub repo and upload everything in this folder (including the hidden `.github` folder).
2. Open the repo's **Actions** tab, wait for the "build" run to finish (about 3-5 min).
3. Open the run, download the **cheattest-jar** artifact, unzip it, and use `cheattest-1.0.0.jar`.
