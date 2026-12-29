# Fish Delivery Helper

[Русская версия](README.ru.md)

Client-side Fabric mod for servers running PyroFishingPro. It tracks which fish your deliveries need and helps you collect them.

Requires Fabric API and:

| Minecraft | Fabric Loader | Java |
|---|---|---|
| **26.3** | 0.19.3+ | 25 |
| **26.1.2** | 0.18.4+ | 25 |
| **1.21.11**, **1.21.10** | 0.16.0+ | 21 |

## Features

- **Delivery list:** open `/fish deliveries` and the mod remembers the required fish.
- **Highlighting:** shows needed fish in containers and in your inventory.
- **Collect for deliveries:** moves only the missing fish from the open container.
- **Sort by name:** sorts the container, with needed fish first.
- **HUD:** shows have/need counts, missing fish on top.
- **Mute other players' fishing sounds:** `/fdh mutefishing`.

## Getting started

1. Download the jar for your Minecraft version from **Releases** and put it in `.minecraft/mods` together with Fabric API.
2. The mod is **off by default**. Click **FDH: OFF** in your inventory or run `/fdh on`.
3. Open `/fish deliveries` once so the mod can read your list.

The list refreshes only when you open the deliveries menu.

## Commands

| Command | What it does |
|---|---|
| `/fdh on` / `off` / `toggle` | Enable, disable or toggle the mod |
| `/fdh list` | Show the delivery list in chat |
| `/fdh add <count> <name>` / `remove <name>` / `clear` | Edit the list by hand |
| `/fdh hud` / `/fdh hudpos <x> <y>` | Toggle or move the HUD |
| `/fdh highlight` | Toggle highlighting |
| `/fdh mutefishing` | Mute other players' fishing sounds |
| `/fdh debug` | Add a "Dump" button for unrecognised menus |
| `/fdh reload` | Reload the config |

## Before you use it

Collecting and sorting automate inventory clicks. Some servers forbid this, so check your server's rules first.

## Building

Requires JDK 25. On Windows run `build-all.bat`; elsewhere run `sh gradlew build -Pmc=1.21.11` (or `1.21.10`). Jars are written to `build/<version>/libs`.

The 26.x ports are separate projects: [`mc26`](mc26) for 26.3 and [`mc26-1`](mc26-1) for 26.1.2. Run `build-26.3.bat` or `build-26.1.2.bat`, or `sh gradlew build` inside the project folder. The jar is written to its `build/libs`.

## Credits

Not affiliated with PyroFishingPro. Code and documentation were written with AI assistance.

License: [MIT](LICENSE)
