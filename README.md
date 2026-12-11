# MINEOPOLY

MINEOPOLY is a multiplayer, Monopoly-inspired Minecraft Fabric mod. It provides a generated 44-space board, player accounts, a persistent economy, property ownership and development, and turn-based game sessions.

## Requirements

- Minecraft 1.21.11
- Java 21 or newer
- Fabric Loader 0.20.1 or newer
- Fabric API 0.141.6+1.21.11

Install the mod and Fabric API on both the client and server. For a development client, run `gradlew.bat runClient` from the project directory. To build the mod and run its tests, use:

```powershell
.\gradlew.bat test build
```

The remapped mod jar is created in `build/libs/`.

## Generate and visit the board

An in-game operator can generate the board in the dedicated `mineopoly:mineopoly` dimension. Travel there first. The default command uses the dimension's configured chunk-aligned layout origin (the bundled world uses `(0, 0)`). Operators can supply another origin only when the dimension's terrain generator and biome source are configured with the same coordinates:

```text
/mineopoly board generate
/mineopoly board generate <originX> <originZ>
```

The origin is a block coordinate and must be aligned to chunk boundaries (both values must be multiples of 16). For a custom layout, set `layout_origin_x` and `layout_origin_z` to the same values in both the dimension generator and biome source; board generation rejects mismatched coordinates. The board covers 192×192 blocks and is generated at Y=80. Shared world configuration derives board bounds, arrival location, tile centers, and the 64-block landscape bounds from the selected origin. Generation checks the world border, refuses to replace unrecognized board blocks, and prepares a stone-brick support layer at Y=79 only when the entire layer is clear. Plateau ownership is saved for interrupted-generation recovery and reset; reset preflights both board and support layer before removing either. New Mineopoly dimensions use a custom chunk generator and coordinate-based biome source. The board and its 64-block landscape ring remain level at Y=78; deterministic rolling terrain begins beyond that pad and joins smoothly across chunk boundaries. Five hand-authored district regions select plains, desert, forest, snowy-plains, and ocean biomes. Vanilla structure placement is disabled in the Mineopoly dimension so villages and other world structures do not overlap its planned landscape. The board-generation command places roads, gateway arches, sparse district plants, spaced oak trees in forest districts, and a shallow lagoon with a raised sand shoreline in the oceanfront district. Terrain and district ground are generated per chunk rather than repainted in a full synchronous surface pass. Landscape features stay outside the board footprint and are not removed by board reset. Existing dimension saves retain already generated chunks and do not retroactively adopt the new chunk generator; already generated structures are not removed. Verify structure-free terrain with a newly created dimension/world.

Players can view board command help with `/mineopoly board` or inspect the saved location and generation state with `/mineopoly board status`. Once generation is complete, use `/mineopoly board go` to travel to the marked arrival pad just inside the board, connected to GO by a short stone path. Use `/mineopoly board return` to return to the overworld server spawn; the command checks for a safe landing spot first. Operators can run `/mineopoly board reset confirm` from the MINEOPOLY dimension to remove the generated floor and labeled signs. Reset first checks that the generated area has not been changed; it refuses the reset if it finds unrecognized blocks. The board location and generation version are saved with the world. The dimension is kept at daytime with clear weather.

Players can also use `/mineopoly dimension enter`, `/mineopoly dimension leave`, and `/mineopoly dimension info` for dimension travel and status. Enter and leave use the same safe landing checks as the board travel commands.

The board has themed property floors, special-tile mosaics, tile labels facing inward from all four edges, a tile grid, and a block-built central logo with floor instructions. Property signs show the current owner, building level, and mortgage status; loaded signs refresh automatically as game state changes. Gateway arches mark the four landscape road entrances. Detailed district buildings and navigation signs are not implemented yet.

Ordinary players cannot break blocks or use/place blocks in the generated board, its support plateau, or the surrounding 64-block landscape ring. Server operators can edit these areas directly. Explosions skip protected blocks, pistons cannot move or destroy protected blocks, fluids cannot flow into or update inside the protected area, and fire cannot ignite or burn protected blocks. Environmental protection covers the generated landscape from its surface at Y=78 through Y=82 in the Mineopoly dimension, including generated tree canopies.

## Start a game

Players are registered when they join the Minecraft server. Create a game session and share its ID with the other players:

```text
/mineopoly game create
/mineopoly game join <session-id>
/mineopoly game start
```

The host can start or manage the session. Common commands include:

| Command | Purpose |
| --- | --- |
| `/mineopoly game list` | List open sessions |
| `/mineopoly game status` | Show your current session |
| `/mineopoly game roll` | Roll and take your turn |
| `/mineopoly game buy` | Buy the property offered after landing |
| `/mineopoly game auction` | Auction the offered property |
| `/mineopoly game bid <property> <amount>` | Bid in an auction |
| `/mineopoly game buildhouse <property>` | Develop a property |
| `/mineopoly game buildhotel <property>` | Upgrade a property |
| `/mineopoly game mortgage <property>` | Mortgage a property |
| `/mineopoly game offertrade <property> <buyer> <price>` | Offer a property trade |
| `/mineopoly game offerbundle <seller_assets|-> <buyer_assets|-> <buyer> <coins>` | Offer several assets and a coin payment (comma-separated property IDs; `-` means none) |
| `/mineopoly game countertrade <seller_assets|-> <buyer_assets|-> <coins>` | Counter the pending trade with revised asset and coin terms |
| `/mineopoly game settle` | Pay a pending debt |
| `/mineopoly game leave` | Leave a session |
| `/mineopoly game pause` / `resume` | Pause or resume the session as host |
| `/mineopoly game skipdisconnected` | Skip an offline active player from a paused session when no purchase, debt, trade, or auction is pending |

When the active player disconnects, their session pauses. If that player remains offline, the server automatically skips their turn after five minutes and resumes the game, provided no purchase, debt, trade, or auction is pending. A pending action blocks automatic skipping until it is resolved. The timeout countdown is held in server memory, so a server restart gives an offline active player a fresh five-minute grace period.

Use `/mineopoly game` for the full in-game command summary. Game state and player/property data are persisted with the Minecraft world.

Trade offers can include multiple properties on either side plus a coin payment from buyer to seller. The responding player can accept, decline, or counter; each counteroffer becomes the new proposal for the other player. Properties with buildings or mortgages cannot be included, and ownership and available funds are checked again when an offer is accepted.

## Verification status

Run `gradlew.bat test build` to verify the code. Live-server generation and multiplayer play still need in-game verification. Do not use a valuable existing build as the board destination; generation is designed for a clear area.

## License

MINEOPOLY is distributed under [CC0 1.0 Universal](LICENSE).
