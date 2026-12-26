# Gun Minigames

A Minecraft 1.21.1 (NeoForge) mod for small groups of friends: battle royale, deathmatch, gun game, king of the hill, one in the chamber, 1v1 duels and a shooting range, all in one world that one player hosts. The guns come from [TaCZ](https://modrinth.com/mod/timeless-and-classics-zero), the storm from [Custom BattleRoyale](https://modrinth.com/mod/custom-battleroyale).

- **Play:** [docs/HOW-TO-JOIN.md](docs/HOW-TO-JOIN.md)
- **Build:** Java 21, then `python3 tools/pack.py` (downloads the other mods into `libs/`) and `./gradlew build`
- **Test:** `./gradlew runGameTestServer`, `python3 -I tools/check_maps.py ""`, and `tools/play_all.sh` for matches with real clients (macOS)
- **Release:** `python3 tools/release.py 0.7.1 "what changed"`; players get it on their next launch

License: GPL-3.0-or-later. `src/dev` holds the test harness and never ships.
