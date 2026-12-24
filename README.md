# Complicated Bees: Visible Foraging

A cosmetic addon for Minecraft 1.20.1, Forge 47.4.22 and Complicated Bees **1.20.1-3.4.6**. Install on the server and clients. At occupied wild nests, species-colored bees visit loaded forage matching the species’ default flower gene within five blocks horizontally on each axis and four vertically. They circle while no match is known. Each new trip rechecks its destination within the same 64-position scan budget. At a working apiary they make round trips to blocks accepted by the queen’s expressed flower gene, including non-flower forage. They are particles, not entities: no pollination, production or breeding changes.

The server shares an active queen’s forage ID and modified territory radii with tracking clients, not the genome, inventory or a target list. Each client walks the territory in rotation, checking at most 64 loaded positions per eligible emission against the synced native flower registry. Trips need not be synchronized between players. Removing a flower affects new trips; particles already in flight finish their animation. This is not obstacle pathfinding.

Minimal particles disable swarms. Density is `complicatedBees.swarmDensity` (0–4, default 2) in `config/visible_foraging-client.toml`. Copy your old BC Fixes setting if you customized it.

## Migrating from Cross-Mod Fixes & Tweaks

Replace BC Fixes with the build that **no longer registers colony particles**, and add this mod in the same shutdown on server and clients. Do not install alongside an older BC Fixes containing `SwarmParticles`. The two `cross_mod_fixes:colony_bee*` registry IDs, appearance metadata and textures are preserved. Forage state is not written to saves. Back up before switching; roll back both JARs together. This source repository is not a qualified modpack release.

## Development

Java 17 and Python 3. `./gradlew verifyFast` runs unit, upstream ABI and reobfuscated archive checks. For native checks, accept the Minecraft EULA for a disposable server in `run-gametest/eula.txt`, then run `./gradlew verifyFull`. Local runtime output is `build/libs/complicated-bees-visible-foraging-0.1.0.jar`; the upstream mod is not bundled.

Before deploying to an existing pack, check two clients against two accepted and one rejected block, flower removal, queen replacement, occupied wild nests and a saved-world restart. A passing server GameTest alone is not a multiplayer rendering result.

Extracted from [Cross-Mod Fixes & Tweaks](https://github.com/good-content-modpack/cross-mod-fixes-and-tweaks) at `1ec712c1c63cad013bf537bdf346e26bf43ce219`. Swarm code and original particle artwork: Good Content, AGPL-3.0-or-later. Complicated Bees is a separate upstream dependency.
