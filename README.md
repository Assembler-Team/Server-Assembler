# Server Assembler

Server utilities for Fabric, Forge and NeoForge. Players join with a vanilla client; only the server needs the mod.

| Minecraft | Loaders |
|---|---|
| 1.20.1 | Fabric, Forge |
| 1.21.1 | Fabric, NeoForge |
| 26.1.2 | Fabric, NeoForge |

Needs Fabric API and Fabric Language Kotlin on Fabric, or Kotlin Lang Forge on Forge and NeoForge.

## Modules

The `server_assembler` jar has every module inside. Each module is also a mod of its own, so you can install only the
ones you want, together with `base` and `translations`.

| Module | What it does | Commands |
|---|---|---|
| `translations` | Sends every player the messages of server-side mods in their language | |
| `base` | What the other modules share: commands, settings, storage, panels | |
| `home` | Places of players | `/sethome` `/home` `/delhome` `/homes`, for operators `/playerhomes` `/setmaxhomes` |
| `tpa` | Teleport requests | `/tpa` `/tpahere` `/tpaaccept` |
| `warp` | Public places | `/warp` `/warps` `/spawn`, for operators `/addwarp` `/delwarp` |
| `player_management` | Inventories, ender chests and positions of players, also of those who are offline | `/inview` `/echestview` `/playerpos` `/offlinetp` |
| `discord` | Connects the chat with a Discord channel: messages, joins, leaves, deaths, advancements, `/say`, `/me` and more, each of which can be turned off | `/playerlist` on Discord |
| `admin` | Screens for operators | `/serverassembler` (`/sa`), `/sa reload` |

The commands for operators need permission level 3.

## Settings

They are in `config/server_assembler/`, one file for each module. The Discord module is off until you enable it there and
set the token of your bot and the channel.

## Screens for operators

Operators can install the mod and Assembler Core on their client too.
`/sa` then opens a screen with the homes, warps, players and settings of the server. The server checks their permission
for everything they do there, and never sends the token of the Discord bot. Without the mod on their client, `/sa`
answers in the chat.

## Development

Every folder in `src/` with a `module.properties` is a module. To add one, create `src/<name>/module.properties`:

```properties
name=Server Assembler: Example
description=What it does
depends=base
# Optional: mixins in the package com.macuguita.server_assembler.<name>.mixin
mixins=ExampleMixin
# Optional: only there for other modules, so mod lists can hide it
library=true
```

and an object `com.macuguita.server_assembler.<name>.ModuleEntrypoint` in `src/<name>/kotlin`, like in the other
modules. The build makes its `fabric.mod.json`, `mods.toml`, mixin configuration and jar, and adds it to the bundle.

- `./gradlew assemble` builds the jars of all versions into `versions/*/build/libs`.
- `./gradlew buildAndCollect` also copies them to `build/libs`, with the single modules in `modules/`.

Other mods can use the translations: put language files in `assets/<id>/lang/` and make texts with
`Messages("<id>", SomeClassOfTheMod::class.java)`.

## Licence

[EUPL-1.2](LICENSE)
