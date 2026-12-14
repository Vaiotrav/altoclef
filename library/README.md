# AltoClef schematic library

Farms, buildings and decorations for **Minecraft Java 26.4** that AltoClef can build for you, hands-free. Every design here was made for this library (nothing is copied from anyone) and is free to use for anything (CC0).

## How to get one built

**With the Autopilot screen:** open the Catalog, pick a design and press **Get it**. A yellow outline shows where it will go, with its front facing you. Move or turn it if you like, then press **Build here**. AltoClef gathers what is missing and builds it.

**With chat commands:**

1. Download the design's `.litematic` file (the link is in its entry below) into the `schematics` folder of your Minecraft folder.
2. Look at the spot where it should go and type `@schem place <file name>`. Its front faces you.
3. Type `@schem confirm`, then `@schem build`.

The **front** of every design is the side you walk up to: the door, the gate or the collection chest. The front picture shows that side; the top picture of a building shows its floor plan.

**Tested** means a game test on a real 26.4 server built the design block by block and checked it: farms ran for an hour of play and had to fill their chest, buildings had to stay standing with nothing falling off. Numbers marked *measured* come from those tests.

## Everything at a glance

| Name | Kind | Size (wide × high × deep) | Tested | Makes per hour |
|---|---|---|---|---|
| [Basic Iron Farm](#basic-iron-farm) | farm | 11 × 16 × 13 | yes | 79 iron ingots, 26 poppies |
| [Sugar Cane Farm](#sugar-cane-farm) | farm | 8 × 6 × 12 | yes | 55 sugar cane |
| [Pumpkin Farm](#pumpkin-farm) | farm | 17 × 5 × 6 | yes | 52 pumpkins |
| [Melon Farm](#melon-farm) | farm | 17 × 5 × 6 | yes | 281 melon slices |
| [Kelp Farm](#kelp-farm) | farm | 8 × 6 × 11 | yes | 101 kelp |
| [Trading Hall](#trading-hall) | useful building | 13 × 15 × 15 | yes |  |
| [Lamp Post (small)](#lamp-post-small) | decoration | 2 × 5 × 1 | yes |  |

## Farms

They run by themselves while you are near (within about 100 blocks) and collect into a chest.

### Basic Iron Farm

<img src="previews/iron-farm-basic-iso.png" width="340" alt="Basic Iron Farm seen from above its front corner"> <img src="previews/iron-farm-basic-front.png" width="220" alt="Basic Iron Farm from the front"> <img src="previews/iron-farm-basic-top.png" width="220" alt="Basic Iron Farm from above">

Three villagers sleep in a little bedroom above a water platform; a zombie in a cell scares them during the day, so they call iron golems that are washed into a lava trap. Iron and poppies collect in the chest at the bottom.

| | |
|---|---|
| **Size** | 11 × 16 × 13 |
| **Makes** | about **79 iron ingots** and 26 poppies an hour (*measured* in the game test) |
| **You also need** | 3 villagers (adults)<br>1 adult zombie (a husk also works; not a baby, not a zombie villager) - give it a name tag so it never despawns<br>2 water buckets (for 4 water sources: refill them from a 2x2 pool) and 1 lava bucket<br>Flat, open ground: nothing within 9 blocks of the farm may stand higher than 4 blocks, or golems can spawn on it<br>Stay within about 100 blocks while it runs |
| **Difficulty** | medium |
| **Tested** | **Yes.** 3 villagers and a zombie spawned in place; one in-game day to let them sleep, then 3 in-game days counted. In that time 79 iron ingots and 26 poppies reached the chest. |
| **Files** | [iron-farm-basic.litematic](farms/iron-farm-basic.litematic) · [iron-farm-basic.schem](farms/iron-farm-basic.schem) |

**How to start**

1. Build it. If your builder skipped liquids: pour water into the 4 inside corners of the platform (y+7) and one lava bucket into the little pit right under the 2x2 hole (the signs hold it).
2. Walk up the stone stairs on the right-hand side (seen from the front). The walkway leads to the back, to the bedroom gate, and across over the zombie cell roof.
3. Villagers: push them up the stairs and along the walkway one at a time (or ride them up in a minecart) and through the gate onto the beds. Close the gate.
4. Zombie (do this at night, zombies burn in sunlight): let one follow you up the stairs. Walk over the cell roof to its far side, open the trapdoor in the roof, step back: the zombie walks onto the open hatch and drops into the cell. Close the hatch. The little roof above the cell keeps the sun off it from then on.
5. Wait one night: villagers must sleep before they call golems. Collect from the chest at the bottom (walk in from the front).

**Good to know**

- Golems only come during the day; at night the villagers sleep.
- Do not stand on the platform: golems are washed into lava, and so would you be.

<details><summary>Materials: 468 items of 27 kinds</summary>

- 96 × stone bricks
- 90 × cobblestone
- 41 × spruce slab
- 40 × cracked stone bricks
- 39 × spruce planks
- 22 × stone brick slab
- 21 × mossy stone bricks
- 16 × mossy cobblestone
- 15 × spruce fence
- 12 × polished andesite
- 12 × stone brick stairs
- 12 × stripped spruce log
- 8 × oak sign
- 7 × cobblestone slab
- 6 × polished andesite slab
- 5 × andesite
- 4 × hopper
- 4 × smooth stone slab
- 4 × torch
- 3 × mossy stone brick slab
- 3 × red bed
- 2 × chest
- 2 × water bucket
- 1 × lava bucket
- 1 × spruce fence gate
- 1 × spruce trapdoor
- 1 × stone

</details>

### Sugar Cane Farm

<img src="previews/sugar-cane-farm-iso.png" width="340" alt="Sugar Cane Farm seen from above its front corner"> <img src="previews/sugar-cane-farm-front.png" width="220" alt="Sugar Cane Farm from the front"> <img src="previews/sugar-cane-farm-top.png" width="220" alt="Sugar Cane Farm from above">

Two rows of sugar cane harvested by pistons the moment a plant grows its second block. The cane drops into a water stream that carries it to a chest.

| | |
|---|---|
| **Size** | 8 × 6 × 12 |
| **Makes** | about **55 sugar cane** an hour (*measured* in the game test) |
| **You also need** | 16 observers (needs Nether quartz)<br>16 pistons<br>2 water buckets (the water goes in 4 places)<br>Stay within about 100 blocks while it runs |
| **Difficulty** | medium |
| **Tested** | **Yes.** Planted as built (one cane block per spot); one in-game day to get going, then one hour of play counted. In that time 55 sugar cane reached the chest. |
| **Files** | [sugar-cane-farm.litematic](farms/sugar-cane-farm.litematic) · [sugar-cane-farm.schem](farms/sugar-cane-farm.schem) |

**How to start**

1. Build it. AltoClef's builder pours the water from buckets as it goes. Building by hand: put water in the back end of the hidden trough under each row of observers before you place the observers, and in the two back corners of the middle stream once the cane is planted.
2. Plant sugar cane on the 16 dirt blocks beside the stream (the builder may already have done it).
3. Empty the chest at the front now and then.

**Good to know**

- Sugar cane grows slowly whatever you do: each plant gives about 3 cane an hour.

<details><summary>Materials: 354 items of 16 kinds</summary>

- 106 × cobblestone
- 87 × stone bricks
- 42 × redstone
- 16 × dirt
- 16 × observer
- 16 × piston
- 16 × smooth stone
- 16 × smooth stone slab
- 16 × sugar cane
- 10 × cobblestone slab
- 4 × glass
- 2 × hopper
- 2 × mossy cobblestone
- 2 × repeater
- 2 × water bucket
- 1 × chest

</details>

### Pumpkin Farm

<img src="previews/pumpkin-farm-iso.png" width="340" alt="Pumpkin Farm seen from above its front corner"> <img src="previews/pumpkin-farm-front.png" width="220" alt="Pumpkin Farm from the front"> <img src="previews/pumpkin-farm-top.png" width="220" alt="Pumpkin Farm from above">

Fourteen pumpkin stems; a piston knocks each pumpkin into a water channel the moment it grows, and the channel carries it to a chest.

| | |
|---|---|
| **Size** | 17 × 5 × 6 |
| **Makes** | about **52 pumpkins** an hour (*measured* in the game test) |
| **You also need** | 14 observers (needs Nether quartz)<br>16 pistons<br>2 water buckets<br>14 pumpkin seeds<br>Stay within about 100 blocks while it runs<br>Bring a hoe |
| **Difficulty** | medium |
| **Tested** | **Yes.** Stems set fully grown at the start (as on a farm that has been running a while), then one hour of game time. In that time 52 pumpkins reached the chest. |
| **Files** | [pumpkin-farm.litematic](farms/pumpkin-farm.litematic) · [pumpkin-farm.schem](farms/pumpkin-farm.schem) |

**How to start**

1. Build it; pour a water bucket into each end of the middle channel if your builder skipped liquids.
2. Plant pumpkin seeds on the 14 farmland blocks under the observers (the builder may already have done it).
3. Leave the dirt spots between the stems empty: that is where the fruit grows.
4. Empty the chest at the front now and then.

**Good to know**

- The stems take about an hour to grow before the first pumpkins appear.
- Don't put anything on the dirt spots or in the channel.

<details><summary>Materials: 320 items of 18 kinds</summary>

- 54 × cobblestone
- 46 × stone bricks
- 44 × redstone
- 42 × mossy cobblestone
- 30 × dirt
- 17 × andesite
- 16 × piston
- 14 × observer
- 14 × pumpkin seeds
- 12 × stone
- 8 × torch
- 7 × mossy stone bricks
- 5 × cracked stone bricks
- 4 × stone brick slab
- 3 × hopper
- 2 × water bucket
- 1 × chest
- 1 × polished andesite

</details>

### Melon Farm

<img src="previews/melon-farm-iso.png" width="340" alt="Melon Farm seen from above its front corner"> <img src="previews/melon-farm-front.png" width="220" alt="Melon Farm from the front"> <img src="previews/melon-farm-top.png" width="220" alt="Melon Farm from above">

Fourteen melon stems; a piston breaks each melon into slices the moment it grows, and a water channel carries the slices to a chest.

| | |
|---|---|
| **Size** | 17 × 5 × 6 |
| **Makes** | about **281 melon slices** an hour (*measured* in the game test) |
| **You also need** | 14 observers (needs Nether quartz)<br>16 pistons<br>2 water buckets<br>14 melon seeds<br>Stay within about 100 blocks while it runs<br>Bring a hoe |
| **Difficulty** | medium |
| **Tested** | **Yes.** Stems set fully grown at the start (as on a farm that has been running a while), then one hour of game time. In that time 281 melon slices reached the chest. |
| **Files** | [melon-farm.litematic](farms/melon-farm.litematic) · [melon-farm.schem](farms/melon-farm.schem) |

**How to start**

1. Build it; pour a water bucket into each end of the middle channel if your builder skipped liquids.
2. Plant melon seeds on the 14 farmland blocks under the observers (the builder may already have done it).
3. Leave the dirt spots between the stems empty: that is where the fruit grows.
4. Empty the chest at the front now and then.

**Good to know**

- The stems take about an hour to grow before the first melons appear.
- Don't put anything on the dirt spots or in the channel.

<details><summary>Materials: 320 items of 18 kinds</summary>

- 54 × cobblestone
- 46 × stone bricks
- 44 × redstone
- 42 × mossy cobblestone
- 30 × dirt
- 17 × andesite
- 16 × piston
- 14 × melon seeds
- 14 × observer
- 12 × stone
- 8 × torch
- 7 × mossy stone bricks
- 5 × cracked stone bricks
- 4 × stone brick slab
- 3 × hopper
- 2 × water bucket
- 1 × chest
- 1 × polished andesite

</details>

### Kelp Farm

<img src="previews/kelp-farm-iso.png" width="340" alt="Kelp Farm seen from above its front corner"> <img src="previews/kelp-farm-front.png" width="220" alt="Kelp Farm from the front"> <img src="previews/kelp-farm-top.png" width="220" alt="Kelp Farm from above">

Fourteen kelp plants cut by pistons the moment they grow; the kelp drops into a stream that carries it to a chest. Dry it in a furnace for food, or press it into dried kelp blocks for fuel.

| | |
|---|---|
| **Size** | 8 × 6 × 11 |
| **Makes** | about **101 kelp** an hour (*measured* in the game test) |
| **You also need** | 14 kelp (pick it from any ocean)<br>14 observers (needs Nether quartz)<br>14 pistons<br>2 water buckets (the water goes in 16 places; make a 2x2 pool nearby to refill from)<br>Stay within about 100 blocks while it runs |
| **Difficulty** | medium |
| **Tested** | **Yes.** Planted as built (one kelp per spot, water poured first); one hour of play counted. In that time 101 kelp reached the chest. |
| **Files** | [kelp-farm.litematic](farms/kelp-farm.litematic) · [kelp-farm.schem](farms/kelp-farm.schem) |

**How to start**

1. Build it. AltoClef's builder pours the water from buckets as it goes: two sources at the back end of the stream (bottom layer) and a row of 7 on top of each row of plants.
2. The builder can't plant kelp before that water is in, so it may leave the kelp out. Then stand in the water on top of a row of plants and plant one kelp at the bottom of each of the 7 water columns below you; same for the other row.
3. Empty the chest at the front now and then.

**Good to know**

- Kelp grows slowly whatever you do: each plant gives about 7 kelp an hour.
- Cook kelp in a furnace or smoker to get dried kelp; 9 dried kelp make a dried kelp block, which smelts 20 items.

<details><summary>Materials: 404 items of 20 kinds</summary>

- 62 × stone bricks
- 54 × cobblestone
- 42 × glass pane
- 39 × mossy cobblestone
- 38 × redstone
- 35 × mossy stone bricks
- 27 × cracked stone bricks
- 16 × stone brick slab
- 14 × kelp
- 14 × observer
- 14 × piston
- 14 × smooth stone
- 8 × andesite
- 7 × glass
- 7 × stone
- 6 × polished andesite
- 2 × hopper
- 2 × repeater
- 2 × water bucket
- 1 × chest

</details>

## Useful buildings

Buildings that do a job.

### Trading Hall

<img src="previews/trading-hall-iso.png" width="340" alt="Trading Hall seen from above its front corner"> <img src="previews/trading-hall-front.png" width="220" alt="Trading Hall from the front"> <img src="previews/trading-hall-top.png" width="220" alt="Trading Hall floor plan">

A long hall with twelve villager stalls, six each side of a lit walkway. Each villager stands behind its job block and trades with you over it.

| | |
|---|---|
| **Size** | 13 × 15 × 15 |
| **You also need** | 12 villagers (bring them in a boat or minecart, or breed them nearby)<br>Light it at night until it's full (the lanterns are part of the build) |
| **Difficulty** | medium |
| **Tested** | **Yes.** One adult villager put into each stall; after five minutes every villager must have taken a job and still be in its stall. It passed. |
| **Files** | [trading-hall.litematic](utility/trading-hall.litematic) · [trading-hall.schem](utility/trading-hall.schem) |

**How to start**

1. Build it. The job blocks are part of the build: 3 lecterns (librarians), 2 composters (farmers), a smithing table (toolsmith), grindstone (weaponsmith), brewing stand (cleric), cartography table, blast furnace (armorer), stonecutter (mason) and fletching table. Swap any of them for another job block before a villager arrives.
2. Bring a villager into each stall from the walkway: push it in with a boat or a minecart on a rail, then break the boat or cart. A stall is the one-block gap behind each job block.
3. The villager takes the job of the block in front of it within a minute. Trade with it over the counter.
4. Keep the fence gate shut: zombies can't open it, so the villagers are safe.

**Good to know**

- Librarians buy paper (the sugar cane farm makes plenty) and sell enchanted books; farmers buy pumpkins and melons.
- A villager that hasn't traded yet can be given a new job: break its job block and put another one there.

<details><summary>Materials: 922 items of 39 kinds</summary>

- 198 × spruce stairs
- 159 × spruce log
- 110 × spruce planks
- 80 × stone bricks
- 76 × birch planks
- 37 × cobblestone
- 33 × stone brick stairs
- 32 × mossy cobblestone
- 27 × spruce slab
- 26 × polished andesite
- 25 × glass pane
- 15 × andesite
- 15 × cracked stone bricks
- 15 × stone
- 10 × barrel
- 10 × stripped spruce log
- 8 × mossy stone bricks
- 6 × vine
- 5 × lantern
- 5 × oak leaves
- 3 × cobblestone stairs
- 3 × lectern
- 3 × mossy cobblestone stairs
- 3 × smooth stone
- 2 × composter
- 2 × mossy stone brick wall
- 2 × stone brick slab
- 1 × andesite stairs
- 1 × blast furnace
- 1 × brewing stand
- 1 × cartography table
- 1 × chiseled stone bricks
- 1 × fletching table
- 1 × grindstone
- 1 × hay block
- 1 × smithing table
- 1 × spruce fence gate
- 1 × stone stairs
- 1 × stonecutter

</details>

## Decorations

Small pieces for paths, yards and streets.

### Lamp Post (small)

<img src="previews/lamp-post-small-iso.png" width="340" alt="Lamp Post (small) seen from above its front corner"> <img src="previews/lamp-post-small-front.png" width="220" alt="Lamp Post (small) from the front"> <img src="previews/lamp-post-small-top.png" width="220" alt="Lamp Post (small) from above">

A single street lantern on a spruce pole with a mossy stone foot. Good along paths and roads.

| | |
|---|---|
| **Size** | 2 × 5 × 1 |
| **Difficulty** | easy |
| **Tested** | **Yes.** Built block by block in a test world; 30 seconds later every block was still in place and nothing had fallen off. |
| **Files** | [lamp-post-small.litematic](decorations/lamp-post-small.litematic) · [lamp-post-small.schem](decorations/lamp-post-small.schem) |

<details><summary>Materials: 7 items of 3 kinds</summary>

- 5 × spruce fence
- 1 × lantern
- 1 × mossy stone brick wall

</details>

---

Made with the generator in `tools/schemgen` (one small Java program per design). Why things are the way they are: [DECISIONS.md](DECISIONS.md).
