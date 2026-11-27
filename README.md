# Chunk Claims

Chunk claiming for **Minecraft 1.21.1 / NeoForge 21.1.262**. Claim the chunks your base is in, decide what visitors can do there, and trust your friends. Comes with its own claims map, and draws claims on JourneyMap too if you have it installed.

## Claiming

Press **N** (rebindable) or run `/claims` to open the claims map. Click a chunk to claim it. Right-click a chunk to see what else you can do with it.

- A chunk next to one of your claims is added to that claim. If it touches more than one, it joins the one you have selected, otherwise the biggest.
- A chunk that doesn't touch any of your claims starts a new one.
- Unclaiming a chunk just removes that chunk. A claim can end up in more than one piece and still be one claim with the same name and settings.
- The colour is just for looks. Pick whatever you like.

`/claim` and `/unclaim` do the same for the chunk you're standing in.

## Permissions

Each claim has two kinds of settings.

**Visitors**: what players who aren't trusted can do. Each one is either *Members* (only trusted players) or *Everyone*.

| Setting | Covers |
|---|---|
| Building | Breaking and placing blocks, buckets, trampling crops |
| Containers | Chests, barrels, furnaces, hoppers, modded storage, armor stands, chest boats |
| Interacting | Doors, buttons, levers, beds, crafting tables, villagers, animals |
| Animals | Hurting animals, villagers, item frames. Hostile mobs can always be fought. |

**Rules**: how the land itself behaves. These apply to everyone, the owner included.

| Setting | Covers |
|---|---|
| PvP | Off by default. When off, nobody can hurt a player inside the claim or from inside it. |
| Explosions | Creepers, TNT and so on breaking blocks and hurting animals. Players still take damage. |
| Mob griefing | Hostile mobs changing blocks (endermen, zombies on doors, ravagers, the wither). Villagers farming, allays, piglins bartering and snow golems still work. |
| Outside pistons | Pistons outside the claim pushing or pulling blocks across the border. Pistons inside the claim always work. |

Everything starts out protected.

With [Waystones](https://modrinth.com/mod/waystones) installed, anyone can activate and use waystones, sharestones and portstones in any claim, whatever the settings. Breaking them is still covered by Building, and opening a warp plate is still Containers.

## Members

Open **Members** on a claim to trust someone by name. They don't need to be online.

- **Access**: containers and interacting.
- **Build**: Access, plus building and hurting animals.
- **Manage**: Build, plus changing the claim's name, colour and settings, keeping chunks loaded, and adding or removing Access and Build members.

Only the owner can add or unclaim chunks, delete the claim, or hand out Manage. Members can leave a claim themselves.

## Keeping chunks loaded

Right-click one of your chunks and pick **Keep chunk loaded**. It stays loaded and keeps ticking (crops grow, furnaces smelt) while nobody is around, including after a restart. Kept-loaded chunks have an amber border on both maps.

Each player can keep 8 chunks loaded by default. It's the claim owner's allowance that gets used, even when a manager turns it on. This uses NeoForge's own chunk tickets, so it doesn't interfere with `/forceload`.

## JourneyMap

Optional. With JourneyMap installed, claims show on the minimap and fullscreen map in the same colours as the claims map. Right-clicking the fullscreen map gives the same claim options as the claims map, and double-clicking a claim opens it in the claims screen. Hovering a claim shows its name and owner.

## Xaero's World Map & Minimap

Optional. With Xaero's World Map or Xaero's Minimap installed, claims render as native chunk highlights with kept-loaded amber inner borders. Hovering shows claim info on World Map and in the Minimap info display, right-clicking World Map gives the same claim options, and double-clicking a claim opens it in the claims screen.

## Commands

| Command | |
|---|---|
| `/claims` | Open the claims map |
| `/claim`, `/unclaim` | Claim or unclaim the chunk you're standing in |
| `/claims here` | Who owns this chunk and what you can do here |
| `/claims list` | Your claims and how many chunks you have left |
| `/claims load`, `/claims unload` | Keep this chunk loaded, or stop |
| `/claims trust <player> [access\|build\|manage]` | Trust someone in the claim you're standing in (Build if you leave the level out) |
| `/claims untrust <player>` | Remove them |
| `/claims bypass` | Ops only: ignore claim protection until you turn it off or log out |

## Server config

`config/chunkclaims-server.toml`:

```toml
[limits]
maxChunksPerPlayer = 64        # across all dimensions
maxClaimsPerPlayer = 0         # 0 = no limit
maxLoadedChunksPerPlayer = 8   # 0 turns chunk loading off
requireAdjacency = false       # new chunks must touch the player's existing land

[rules]
opsBypassProtection = true     # ops can use /claims bypass
opsManageClaims = true         # ops can edit, shrink and delete anyone's claim
blockedDimensions = []         # e.g. ["minecraft:the_end"]
```

Ops don't ignore protection unless they turn on `/claims bypass`, so an op playing normally sees claims the same way everyone else does.

## Known limits

- Fire spreading in from outside, and water or lava flowing in from outside, aren't stopped. Vanilla has no event for either.
- Dispensers outside a claim can still place things into it.
- Lowering `maxLoadedChunksPerPlayer` doesn't unload anything that's already loaded.

## Building

```bash
./gradlew build
```

Needs JDK 21. The jar ends up in `build/libs/`. To test JourneyMap or Waystones in the dev client, put their jars in `run/mods/` (Waystones also needs Balm).

## Upgrading from 1.0.0

Saves carry over. A few behaviour changes to know about:

- Claims no longer merge when they share a colour, and no longer split into separate claims when you unclaim the middle.
- The owner is now covered by PvP being off, same as everyone else.
- Managers can no longer unclaim chunks or manage other managers.
- Kept-loaded chunks move from vanilla forced chunks to NeoForge tickets the first time the server starts. Any `/forceload` on those same chunks is cleared once during this.
