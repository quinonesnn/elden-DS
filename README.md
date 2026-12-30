<p align="center"><img src="images/elden-ds.svg" alt="Elden DS icon: a sword across two screens" width="128"></p>

# Elden DS

**[Download for Android](../../releases/latest/download/Elden-DS.apk)** · [All releases](../../releases)

A dual-screen mod for the AYN Thor, built on **[Elden Native](https://github.com/0xm3trix/elden-native) by 0xm3trix**. It puts the bottom screen to use while you play Elden Ring. This is an unofficial fork: please report problems with the bottom screen here, not to the original project.

Made for and tried on one AYN Thor Max. Other Thor models and other dual-screen handhelds may work but have not been tried.

**No game files are included.** You need your own copy of Elden Ring Tarnished Edition 1.0.1 for Switch 2 (`.nup`). Please do not ask for one here. The PlayStation 4 edition is not supported by the second screen.

<p align="center"><img src="images/home.webp" alt="Elden Ring on the top screen of an AYN Thor, with health bars, runes and quick slots on the bottom screen" width="70%"></p>

<p align="center">
<img src="images/map.webp" alt="The bottom screen showing the live map around Stormveil Castle" width="48%">
<img src="images/stats.webp" alt="The bottom screen showing frame rate, chip temperature, power and battery" width="48%">
</p>

## What it does

- **Quick slots:** your spell, weapons and items as the game shows them. Tap an item or spell to use it, tap a weapon to change to the next one, slide to pick, hold a spell to charge it.
- **Warnings:** an item turns red at the edges on its last use and fully red when it is out. Torrent, spirit ashes and Memory of Grace are crossed out where the game does not allow them.
- **Live map** with your position, graces and your own pins.
- **Item map:** treasures lying in the world, every site of grace, bosses, named places and characters, read from your own game, with filters, search and check-off. It also shows what enemies drop once and what merchants sell, and **Lead me there** works on anything chosen, with a hint when it is above or below you; each card says where the thing is from the nearest grace or place and shows the game's own picture of it (close in, pins do too); **Show** also leads to the nearest unlit grace. Gifts and repeating drops are not in it. Tap **Show** on the map.
- **Status:** HP, FP, stamina, runes and dropped runes.
- **Checklists that tick themselves:** bosses and graces from the game's progress, and about 1,500 weapons, armor pieces, talismans, spells and other things from your bag. Items stay ticked after you sell them, for each character. Expansion items are not in the list yet.
- **Lead me there:** pick a boss, merchant, cave, golden seed or your own pin and the map shows the way, with the distance. Where only the area is known, it shows a circle.
- **Paths:** follow the main story, the expansion or a side route, and the map leads you to the next place, person or boss, then moves on by itself.
- **People worth finding:** a circle on the map when you walk near someone who sells something or has a story, from red to green as you get closer. It turns grey when you leave it, and they become a point on the map once you find them. It does not say who or exactly where, and you can turn it off.
- **Quest guides** and a notepad.
- **Stats:** frame rate, temperature and power.
- **Themes** for the bottom screen.
- **Run cooler:** asked once at the first start, and changed any time under **Settings > Speed**. On one Thor Max, two of the three options averaged about 74°C at a steady 30 fps; all three ran in the low to mid 60s with slight dips. **Smart GPU speed** is newer: it slows the GPU down and speeds it up again when frames drop.
- **Switch effects off:** volumetric fog, reflections, motion blur and others, under **Settings > Speed**.
- **Pictures from your own game:** bars, item pictures and the map are read from your copy, on your device.

## Install

1. Back up your saves if you already use Elden Native.
2. Download [Elden-DS.apk](../../releases/latest/download/Elden-DS.apk) and install it. It installs beside the original app as **Elden DS**.
3. Add your `.nup` and let it prepare the game, as in the original app.
4. Start the game. The bottom screen appears by itself. The first start also copies the menu art out of your game, once; give it a few minutes.

To update, use the update check in the app, or install the new APK over the old one. Your pins, notes and copied art stay in the `EldenThor` folder.

## Good to know

- The first time you open the app, it asks whether to use the setup that held 30 fps on a Thor Max: 720p, 87.5% 3D resolution, a 30 fps cap, and all graphics settings at 0 except shadows and lighting at 1. You can change any of it later in the app's game settings.
- Two things write into the running game's memory: picking an item or spell (which slot is selected), and switching an effect like the fog off (the graphics tables, until the game closes). Your save and the game's files are not changed by either. Keep a save backup all the same.
- If tapping an item does the wrong thing, try **Settings > Button that uses items in the game**.
- If an item is crossed out but should work, hold it for half a second to use it anyway.
- Do not share the `EldenThor/art` folder: it holds art from your game.

## Reporting a problem

Say which device you have, which version of the mod, and what you did. A photo of **Settings > Game data** on the bottom screen helps most, and `EldenThor/crash.txt` if it exists.

## How it was made

Made with Claude, an AI model by Anthropic, which wrote the code; tried on the device by the owner of this repository. The release APK is the original 0.30 APK with the second screen's code, name and pictures added, not a full build from this source.

## Building

See [BUILDING.md](BUILDING.md), which comes from the original project. A full build from this source has not been tried.

## Credits

Built on [Elden Native](https://github.com/0xm3trix/elden-native) by 0xm3trix, under the [MIT license](LICENSE).

- [Banana Native v0.3.54](https://git.eden-emu.dev/Wick3dPhant0m/BananaNative) — Nintendo Switch 2 runtime.
- [Daedalus](https://github.com/erickmendes22/Elden-Ring-Daedalus-Android) — PlayStation 4 runtime.
- [MaliBridge](https://github.com/ASEbrahim/MaliBridge) — Experimental Mali GPU compatibility.
- Second screen: boss names, places and flags from [EROverlay](https://github.com/soarqin/EROverlay) (MIT, Soar Qin); character numbers from [Paramdex](https://github.com/soulsmods/Paramdex); structure notes from [Eldenmuni](https://github.com/Balemuni/Eldenmuni) (MIT, Balemuni) and the [eldenring crate](https://github.com/vswarte/eldenring-rs) (MIT or Apache-2.0); places on the map from [EldenRing_MapInteractive](https://github.com/CreateDDy/EldenRing_MapInteractive) (MIT, CreateDDy); item, weapon, spell and shop tables from [ERDB](https://github.com/EldenRingDatabase/erdb) (MIT); grace flags and item names checked against [The Grand Archives' table](https://github.com/The-Grand-Archives/Elden-Ring-CT-TGA). Fonts: [Cinzel](https://github.com/NDISCOVER/Cinzel) and [EB Garamond](https://github.com/octaviopardo/EBGaramond12) (SIL Open Font License 1.1).
- `assets/thor/turnip-asterwake.zip`: the Universal v3 Turnip driver from [Asterwake](https://github.com/Link-248/asterwake) 1.3.4, unchanged. Mesa (MIT) with patches by StevenMXZ and others (GPL-3.0); source, build script and [credits](https://github.com/Link-248/asterwake/tree/main/android/tools/thor-turnip/universal) are in that repository.

Elden DS is an unofficial fan project. Elden Ring belongs to FromSoftware and Bandai Namco. This project is not connected to them, to Nintendo, to AYN or to the original Elden Native project.
