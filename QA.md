# Hotkey Wheel 1.5.0+26.4 verification

**Status: smoke-tested in a game on Minecraft 26.4, light lane only.** The release JAR passes on its own, with Buildprint 0.2.0+26.4 and Sorted 0.2.0+26.4, against a dedicated server running Vanilla+ Features 1.3.0+26.4 with and without Vanilla+ Features on the client, and against a server without it. Hotkey Wheel now has unit tests: 23 pass. The 1.4.0 record below is kept for reference.

Release JAR: `hotkey-wheel-1.5.0+26.4.jar`, SHA-256 `7bd84b3c9bf16bf61f9816a4959966cba441ca231cc048f9bf53748f8ac95072`. Built on branch `carried-150`, which starts from 1.4.0's commit `786cc98`, with Microsoft OpenJDK 25, Fabric Loom 1.19.7 and Gradle 9.8.0. Every run below used that JAR.

## What changed in 1.5.0

- `hotkey_wheel:action/carried_containers` opens **Carried containers**, built from the same `list` reply the shulker box wheels use: the ender chest Open ender chest would use (shortest path from the inventory), then the inventory's boxes in the inventory wheel's order, then, with the new setting on and an ender chest carried, the ender chest's boxes in theirs (`CarriedContainers.arrange`)
- the setting `enderChestBoxesInCarriedWheel` is written only while on; while on, the last `list` reply for this action is kept in memory with a copy of the inventory, drawn at once while the inventory still matches, and replaced in the open wheel when the fresh reply differs by kind, path or fingerprint; a choice made before the fresh reply is held and sent only if the reply holds the same kind, path and fingerprint
- the remembered list is dropped on joining, leaving, a new hello, or with the setting off; nothing about it is written to disk
- the container radial takes the order line as a parameter and can replace its entries in place; the box order moved into `ContainerRequests.boxOrder` unchanged
- JUnit 5 unit tests in `src/test`; `gradlew build` runs them

No container message changed: Hotkey Wheel still speaks protocol 1 and sends only `list_request` and `open`.

## How the clients ran

As for 1.4.0, with every client in the low power lane (`client_slot.sh --light`: 2 GB heap, an 854×480 window, render distance 2, simulation distance 5) on Vulkan. Each run's `graphics.json` records Vulkan on the machine's RADV GPU and each `display-check.json` an empty list of desktop entries; on the first launch the client's `/proc/<pid>/environ` was also read by hand while it ran and held `DISPLAY` for the private Xvfb, `XDG_SESSION_TYPE=x11`, the SDL X11 variables and a private `XDG_RUNTIME_DIR`, and no `WAYLAND_*` or `EGL_PLATFORM`. `ServerCameraChoiceTest`, whose in-process server needs a 3 GB heap, is left out of the light lane, so the camera question was not run.

Dedicated servers ran from `qa/test_server.py` through the same lane: one with the released Vanilla+ Features 1.3.0+26.4 JAR (`38ece74f…0ffe`) and one without it.

## Results, 2026-12-09

| Run | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| unit tests (`gradlew test`) | none | Carried containers list and cache 18, settings files 5 | 23 passed |
| minimal, light lane | none | wheel 152, key management 88, moving slots 24, mod settings 7, icons 94, control folders 24, editor layout 61, layout 104, look 1,588, elytra 17, upgrade 51, folders 122 | 2,332 passed |
| integrated, light lane | Buildprint 0.2.0+26.4, Sorted 0.2.0+26.4 | wheel 153, key management 88, Buildprint 199, Mouse 4 67, moving slots 24, mod settings 8, icons 94, control folders 56, editor layout 61, layout 104, look 1,600, elytra 17, upgrade 51, folders 136 | 2,658 passed |
| Vanilla+ Features 1.3.0+26.4 server, Hotkey Wheel alone | none | containers 168, carried containers 65 | 233 passed |
| Vanilla+ Features 1.3.0+26.4 server, both mods on the client | Vanilla+ Features 1.3.0+26.4 | containers 169, carried containers 65 | 234 passed |
| server without Vanilla+ Features | none | containers 20, carried containers 9 | 29 passed |

Total in the game: 5,486 passing checks. The first run of the both-mods pass stopped at check 120 of `ContainerActionsTest`: the Tools box opened from the inventory's wheel, but its contents were checked the tick the screen appeared, before they arrived; the same box had just passed through the first wheel. The rerun passed every check. This is the 1.3.0 fixture unchanged, and Hotkey Wheel's path for that wheel is unchanged.

**Carried containers** (`CarriedContainersClientTest`, new). Wheel 1 holds Carried containers and the inventory; every action is chosen by holding G, pointing and releasing, and every entry by pointing and clicking. Each box has its own name, which titles the screen it opens; the ender chest's Food box holds a diamond, the offhand's Food box nothing.

- Without Vanilla+ Features on the server it is unavailable with "needs Vanilla+ Features on the server" on its slot and in the chooser, and choosing it says "Carried containers: needs Vanilla+ Features on the server." above the hotbar and opens nothing (`carried-unavailable-wheel`).
- On the Vanilla+ Features server it becomes available, is marked » and noted "opens a wheel of them". With an ender chest in hotbar slot 9 and boxes named Zebra (row 1), apple (hotbar 3) and Food (offhand), and two boxes in the ender chest, the wheel lists four entries: the ender chest, apple, Food, Zebra (`carried-wheel-four`, `carried-wheel-hover-zebra`). The ender chest opens the ender chest and each box opens itself. The wheel closes when an item is given.
- Without the ender chest it lists the three boxes (`carried-wheel-boxes-only`); with only the ender chest, a wheel of that one entry, which opens it (`carried-wheel-ender-chest-only`); with nothing, "No ender chest or shulker boxes in the inventory." above the hotbar.
- With **Ender chest boxes in Carried containers** on, the first opening waits for the server and lists six: the four, then Cherries (ender chest row 1, slot 6) and Food (row 1, slot 1) (`carried-wheel-with-ender-chest-boxes`, `carried-wheel-hover-ender-chest-box`). The next opening, with the inventory unchanged, draws the remembered wheel in the same client task as the action, before any packet can be handled; the answer leaves it as it is. Cherries, the ender chest's Food (with its diamond) and the offhand's Food each open the right box.
- With Cherries taken out of the ender chest by a command, which the client cannot see, the remembered wheel still opens at once and the server's answer removes Cherries from it while it is open. With the ender chest's Food moved from slot 1 to slot 8 and chosen from the remembered wheel before the answer, nothing opens and "That container moved or changed. Open the chooser again." shows; a box still in place chosen the same way opens once the answer confirms it; a new wheel lists the moved box at its new place.
- Without an ender chest carried the ender chest's boxes are not listed; with the setting off they are not listed and nothing is remembered. Leaving the server with a list remembered drops it.

**Shulker box wheels** (`ContainerActionsTest`): the 1.4.0 fixture with one change, the chooser's "opens a wheel of them" count now four with Carried containers. Everything else passes as in 1.4.0.

**Buildprint 0.2.0+26.4** (`BuildprintMenuTest`, 199 checks, and `SideMouseEditorTest`, 67): the same checks as 1.4.0, all passing in the light lane: the native control registers without key conflicts, wheel slots open the selection editor, the walking camera and the tool picker (a child screen), the original opener closes each in Hold and Toggle, after cycling and on Buildprint's reserved keys, a registered editor's validation can refuse the close, editors not opened by the wheel are never taken over, and cancelling Buildprint's Save dialog keeps the selection. `ControlFolderTest` expects the five container actions.

**Settings.** `UpgradeTest` (51 checks, in both profiles) loads the files written by 1.0.11, 1.1.1, 1.2.1 and the released 1.3.0 JAR and the launcher profile copy, as for 1.4.0, and a Save writes each back byte for byte. The unit tests also run a file the 1.4.0 JAR wrote in its own QA (the Minecraft look, elytra flight off) and the 1.3.0 file through load and save: both come back byte for byte, the new setting is written only while on and a `false` written by hand is dropped, and a slot set to Carried containers saves and loads.

## Not tested

A server with opening shulker boxes or ender chests switched off, so Carried containers' reason "the server has switched off opening shulker boxes and ender chests" and the ender-chest-only and boxes-only lists that follow from one flag were only unit-tested; the five-second timeout closing a remembered wheel; a box inside a bundle or another box (vanilla never allows one, and Vanilla+ Features never lists one); more than twelve entries in Carried containers (paging is the box wheels' code, covered by `ContainerActionsTest`); Vanilla+ Features releases other than 1.3.0+26.4; singleplayer; the editor's new setting button in a picture (it is below the fold in the General pictures; its label measures 232 of the 251 GUI pixels a row has at 854×480, and narrower windows trim it with an ellipsis like the other long labels); the dedicated-server camera question; the ordinary lane; Mod Menu, Controlling, Tool Pouch and Polymer, which have no 26.4 release; OpenGL, Sodium, Windows and macOS.

# Hotkey Wheel 1.4.0+26.4 verification (previous release)

**Status: smoke-tested in a game on Minecraft 26.4.** The release JAR passes on its own, with Buildprint 0.2.0+26.4 and Sorted 0.2.0+26.4, against a dedicated server running Vanilla+ Features 1.3.0+26.4 with and without Vanilla+ Features on the client, and against a server without it. Settings written on 26.3 by 1.0.11, 1.1.1, 1.2.1 and the released 1.3.0 JAR, and a real launcher profile last saved by 1.2.1, load and save back byte for byte. The Vanilla++ and Blocktone checks were dropped on 2026-12-08, and the light test lane was used, so this is not the full matrix of 1.3.0. The 1.3.0 record below is kept for reference.

Release JAR: `hotkey-wheel-1.4.0+26.4.jar`, SHA-256 `39345ad5b1aa4f40708e011bb38311f69e8e5b1900b5470402756e0936f40092`. Built on branch `mc-26.4`, which starts from 1.3.0's commit `e01edb3`, with Microsoft OpenJDK 25, Fabric Loom 1.19.7 and Gradle 9.8.0. Hotkey Wheel had no unit tests then; `gradlew build` compiles with no Java warnings.

## What changed for 26.4

- screens draw through 26.4's render-state methods, which no longer pass the pointer or partial tick; they are read from the graphics object
- `GuiPipeline.TEXTURED` replaces `RenderPipelines.GUI_TEXTURED`; widget visibility goes through `isVisible()` and `setVisible()`; `KeyEvent` takes the repeat flag
- mod icons are uploaded with `TextureResources.from2dImage` and handed to the texture manager through `ExternalTextureProvider`; since the manager does not free textures it was handed ready-made, Hotkey Wheel closes each upload when it releases the icon
- Fabric API's modules are recognised by their `fabric-api:module-lifecycle` value, so the Mod Protocol API module that 0.167 added, which has an icon of its own, is not listed beside Fabric API
- the Key Binds row mixins follow 26.4's row signature; every other mixin target was checked against the 26.4 sources and is unchanged

## How the clients ran

`qa/run.py` and `qa/test_server.py` were ported to 26.4 (Fabric Loader 0.20.1, Fabric API 0.169.2+26.4 and its client gametest module 6.0.24 from the Gradle cache). Every client ran on Vulkan, 26.4's default: the run sets `preferredGraphicsBackend:"vulkan"` and Mesa's software window system (`MESA_VK_WSI_DEBUG=sw`), because Xvfb has no DRI3 and the game would otherwise fall back to OpenGL. Each run's `graphics.json` records the backend and device the game logged (Vulkan on the machine's RADV GPU), and the run fails if the backend is not the one asked for. Each client ran on its own Xvfb with the X11-only environment described in the 1.3.0 record below; every run's `display-check.json` has an empty list of desktop entries.

The LWJGL native libraries are unpacked once into `qa/natives-26.4/`. A file whose bytes are already there is left alone, and a changed one is written to a temporary name and moved into place, so clients starting at the same time never read a half-written library.

The low power lane was used for the smoke runs (`client_slot.sh --light`, 2 GB heap, an 854×480 window, render distance 2). 26.4 no longer accepts a simulation distance under 5, so the runs write 5. The full minimal and integrated profiles ran in the ordinary lane at 1280×800, still with a 2 GB heap. The fixtures resize the window themselves where they need a size, such as 854×480, 1280×1000 and 1920×1080.

Dedicated servers ran from `qa/test_server.py` with Fabric API 0.169.2+26.4: one with Vanilla+ Features 1.3.0+26.4 (`38ece74f…0ffe`), the JAR filed in `Builds/`, and one without it. A 26.4 server refuses console commands until it has finished starting, so the script now waits for its "Done" line before passing any on.

## Results, 2026-12-09

Base inputs: Minecraft 26.4, Java 25, Fabric Loader 0.20.1, Fabric API 0.169.2+26.4 (`ead38b19…8f14`). Buildprint 0.2.0+26.4 `ee58d8cb…36b6` and Sorted 0.2.0+26.4 `4a5ad6a4…4ee6`, both from Modrinth and checked against the SHA-512 in `qa/upstream-inputs.json`. Each run's `provenance.json` lists every mod hash.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal, 1280×800 | none | wheel 151, key management 88, moving slots 24, mod settings 7, icons 94, control folders 24, editor layout 61, layout 104, look 1,588, elytra 17, upgrade 51, folders 122 | 2,331 passed |
| integrated, 1280×800 | Buildprint 0.2.0+26.4, Sorted 0.2.0+26.4 | wheel 152, key management 88, Buildprint 199, Mouse 4 67, dedicated-server camera question 48, moving slots 24, mod settings 8, icons 94, control folders 56, editor layout 61, layout 104, look 1,600, elytra 17, folders 136 | 2,654 passed |
| wheel, light lane | none | wheel 152 | 152 passed |
| Vanilla+ Features 1.3.0+26.4 server, Hotkey Wheel alone, light lane | none | containers 168, elytra 23 | 191 passed |
| Vanilla+ Features 1.3.0+26.4 server, both mods on the client, light lane | Vanilla+ Features 1.3.0+26.4 | containers 169, elytra 23 | 192 passed |
| server without Vanilla+ Features, Hotkey Wheel alone, light lane | none | containers 20 | 20 passed |

Total: 5,540 passing checks. The light-lane wheel run has one more check than the minimal one: the two small-window editor pictures and their check were added to `WheelClientTest` after the minimal and integrated runs, so those two ran the fixture without them. Each run's `executed-source/` holds the fixtures exactly as it ran them.

**The wheel** (`WheelClientTest`): every wheel is opened with its key, pointed at and released as a player does, in Hold and Toggle; slots fire vanilla controls (inventory, a real screenshot, perspective, crouch held and tapped), the cycle key moves between wheels, Escape and the centre cancel, and pointing outside picks the wheel's Outside setting. In the light lane the wheel was also opened and used in an 854×480 window, and the editor's wheel page and General page were pictured there (`wheel-editor-small-window`, `editor-general-small-window`). Both fit: every control, the Description box and the footer are inside the window. At 1280×800 the House dark and light editors, the Minecraft look and the icon picker were checked by eye, and the 1920×1080 GUI scale 4 hints. At GUI scale 3 in 1280×800 a long Description is cut off at the bottom of its box; 1.3.0's picture shows the same.

**Buildprint 0.2.0+26.4** (`BuildprintMenuTest`, 199 checks, and `SideMouseEditorTest`, 67): the native Buildprint control registers and its key has no conflicts, including with 26.4's new Friends key; wheel slots open Buildprint's selection editor, its walking camera and its tool picker (a child screen) and the original wheel opener closes each, in Hold and Toggle, after cycling wheels and on Buildprint's reserved keys C and E; a registered editor screen's validation can refuse the close; an editor opened by Buildprint itself or another wheel is never taken over; cancelling Buildprint's Save dialog keeps the selection and the wheel opener still exits afterwards; the wheel fixtures' settings save through the editor. Blocktone was not loaded.

**Upgrade from 26.3** (`UpgradeTest`, 51 checks). `UpgradeSourceTest` was run on Minecraft 26.3 with the released 1.3.0 JAR (`f1dafac8…6dfb`) to write a settings file holding the three shulker box actions, Open ender chest, a folder with the elytra switch and toggled keys. On 26.4 that file and those written by 1.0.11, 1.1.1 and 1.2.1 load unchanged and a Save in the editor writes each back byte for byte. A copy of a real launcher profile's `hotkey-wheel.json`, last written by 1.2.1+26.3 (3 wheels, 35 slots and folders, keys remembered for controls of mods that are not installed), loads all its wheels and slots, keeps every remembered key and saves back byte for byte. The profile file is kept with the release build only, not in the repository.

**Shulker box wheels** (`ContainerActionsTest`): the 1.3.0 fixture unchanged, on a 26.4 dedicated server. The box order, pages, places, » markers, empty messages, ender chest paths and the 1.2.1 settings file's Open shulker box… slot all pass as in 1.3.0, and the pictures in `vpf-alone/` show the wheel with its markers, both chooser pages and an opened box. On the server without Vanilla+ Features every action is unavailable with the reason and opens nothing.

## Not tested

Mod Menu, Controlling, Tool Pouch, BRBR and Polymer have no 26.4 release, so those integrations were not loaded; their code is unchanged apart from Controlling's row mixin, which now follows vanilla's 26.4 row. No restart pass, no singleplayer Vanilla+ Features pass and no Sorted-with-Vanilla+ Features pass were run. OpenGL, Sodium, Windows and macOS were not tried. `qa/package_release.py` still describes the 26.3 matrix and was not used.

# Hotkey Wheel 1.3.0+26.3 verification (previous release)

**Status: release verified in a game.** The exact release JAR passes every profile of the full matrix with the supported versions of all three integrations, Vanilla++ Quality of Life Suite 1.5.3+26.3, Buildprint 0.1.41+26.3 and Blocktone for Buildprint 0.1.41, each followed by a restart. It passes the Vanilla+ Features profile against real dedicated servers running the Vanilla+ Features 1.1.1 candidate, with and without Vanilla+ Features on the client and with Sorted, against a server without it, and in singleplayer, and once more against a server running the released Vanilla+ Features 1.1.0, which still sends each box's contents. No defect was found in the 1.3.0 code. The 1.2.1 record below is kept for reference.

Release JAR: `hotkey-wheel-1.3.0+26.3.jar`, SHA-256 `f1dafac81a99bc5c32512735724c21bd30fc8b44c9f6fecda91c2bd2a8c76dfb`. Built from commit `5241c21` on `feature/shulker-wheels` with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0 (`--max-workers=2`, under `choom -n 500`); a second build with every task rerun gave the same bytes. Hotkey Wheel has no unit tests; `gradlew build` compiles with no Java warnings. Compared with 1.2.1, `ContainerRadialScreen`, `ContainerRequests`, `WheelActions`, `WheelEditorScreen` and `WheelScreen` changed.

## What changed in 1.3.0

- `hotkey_wheel:action/open_shulker_box` (the 1.2 name, so saved slots keep working) opens **Shulker boxes**, a radial of shulker boxes only; `hotkey_wheel:action/open_shulker_box/inventory` and `hotkey_wheel:action/open_shulker_box/ender_chest` list only the inventory's (hotbar, main rows, offhand) or the ender chest's boxes
- boxes are sorted A to Z by hover name (`java.text.Collator`), then by slot in the inventory screen's reading order: main rows, hotbar, offhand, ender chest; the hovered box is named by its place
- each scope has its own empty message, with "Carry an ender chest to reach the boxes inside it." for the all and ender chest scopes when no ender chest is carried
- the three shulker box slots draw » like folders and their hovered name ends in »
- Open ender chest opens through the carried ender chest with the shortest path
- the radial's per-tick inventory check compares a slot only when its stack object or count changed, and no longer reads the client's ender chest container

## How the clients ran

As for 1.2.1: `qa/run.py` starts its own 1920×1080 Xvfb (:150 to :152 here) and gives the client an X11-only environment, with `WAYLAND_DISPLAY`, `WAYLAND_SOCKET` and `EGL_PLATFORM` removed, `XDG_SESSION_TYPE=x11`, `SDL_VIDEO_DRIVER` and `SDL_VIDEODRIVER` set to `x11` and a private empty `XDG_RUNTIME_DIR`. Each launch read `/proc/<pid>/environ`; every run's `display-check.json` has an empty list of desktop entries. Every client was started through the machine's shared three-slot wrapper, so no more than three game clients ran at once across all sessions. Software rendering (Mesa) throughout.

The user's launcher profile has moved on to Fabric API 0.166.2 and has switched some of the suite's libraries off, so the runs used an isolated copy of the pinned profile from the Blocktone 0.1.41 integration work (`HOTKEY_WHEEL_PROFILE`), whose eleven JARs have exactly the hashes of the 1.2.1 record. `qa/run.py` now defaults to Buildprint 0.1.41+26.3 and Blocktone 0.1.41.

Dedicated servers ran from `qa/test_server.py`, one at a time: one with the Vanilla+ Features 1.1.1 candidate (`05e4eb89…c573`), one without Vanilla+ Features, and one with the released 1.1.0 JAR (`b3bb8c6c…cb06`). Their launch records and logs are in `qa/servers/`.

## Results, 2026-11-16

Base inputs: Minecraft 26.3, Java 25, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3 (`2612a078…`) and its client gametest module 6.0.12. Integrated profiles add Controlling 26.3.4, Searchables 1.0.3, Mod Menu 21.0.0, YACL 3.9.7 and Sorted 0.1.44+26.3 (`358df70d…`). Buildprint 0.1.41+26.3 `eb10aec0…`, Blocktone 0.1.41 `eb601406…`, Vanilla++ 1.5.3 `807083d8…`, standalone Tool Pouch 1.2.0 `fcc2f984…`, BRBR 1.11.8 `f02f61c6…`, Polymer 0.18.7 `b18b0bb6…`. Each run's `provenance.json` lists every mod hash; every run used the release JAR, and every fixture file has the same hash in every run that executed it (`executed-source.json`). Each full profile also loaded the settings files written by the published 1.0.11, 1.1.1 and 1.2.1 JARs (`UpgradeTest`); the 1.2.1 file was written for this release by the 1.2.1 JAR itself (`qa/upgrade-source-1.2.1/`).

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none (no Mod Menu) | wheel 151, key management 88, moving slots 24, mod settings 7, icons 95, control folders 24, editor layout 61, layout 104, look 1,588, elytra 17, upgrade 33, folders 122 | 2,314 passed |
| integrated | Buildprint 0.1.41+26.3, Blocktone 0.1.41 | wheel 155, key management 88, Buildprint/Blocktone 233, Mouse 4 67, dedicated-server camera question 48, moving slots 24, mod settings 20, icons 95, control folders 47, editor layout 61, layout 104, look 1,609, elytra 17, upgrade 33, folders 140 | 2,741 passed |
| toolpouch | Buildprint, Blocktone + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel 155, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch 191, slot toggles 53, moving slots 24, mod settings 20, icons 95, control folders 54, editor layout 61, layout 134, look 1,612, elytra 17, upgrade 33, folders 140 | 2,977 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.3+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 155, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch and suite 206, BRBR 27, slot toggles 66, moving slots 24, mod settings 23, icons 97, control folders 54, editor layout 61, layout 134, look 1,624, elytra 10, upgrade 33, folders 140 | 3,042 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 3,042 passed |
| each of the five, restart | the settings that profile saved | restart 11 | 5 × 11 passed |
| Vanilla+ Features 1.1.1 server, Hotkey Wheel alone | none | containers 168, elytra 23 | 191 passed |
| Vanilla+ Features 1.1.1 server, both mods on the client | Vanilla+ Features 1.1.1 | containers 169, elytra 23 | 192 passed |
| Vanilla+ Features 1.1.1 server, both mods and Sorted | Vanilla+ Features 1.1.1, Sorted 0.1.44 | containers 169, elytra 23 | 192 passed |
| server without Vanilla+ Features, each of the three client sets | as above | containers 20 | 3 × 20 passed |
| singleplayer, both mods on the client | Vanilla+ Features 1.1.1 | containers 170 | 170 passed |
| Vanilla+ Features 1.1.0 server (released JAR), Hotkey Wheel alone | none | containers 168, elytra 23 | 191 passed |

Total: 15,167 passing checks. Against 1.2.1 the control folder counts grew by three (the chooser's Hotkey Wheel actions folder now holds the two new actions) and the upgrade count by eleven (the 1.2.1 settings file).

**Shulker box wheels** (`ContainerActionsTest`, rewritten). Wheel 1 holds Shulker boxes, Open ender chest, Shulker boxes in the inventory, Shulker boxes in the ender chest and the inventory; every action is chosen by holding G, pointing and releasing, and every box by pointing and clicking, as a player does. The fixture has fifteen boxes whose names sort differently from their slots: ten in the inventory (hotbar 1 to 6, main rows 1 to 3 and the offhand) and five in the ender chest, with "Food" in a main row, two hotbar slots, the offhand and the ender chest, two "Zebra"s, a lowercase "apple", two unnamed boxes, and a "Tools" box holding an ender chest; a bundle holding an ender chest and an ender chest carried in the hotbar.

- On a server without Vanilla+ Features all four actions are unavailable with "needs Vanilla+ Features on the server", in their labels, on the wheel and in the chooser; none of the shulker box slots draws the » marker there; choosing each opens nothing and says "<action>: needs Vanilla+ Features on the server." above the hotbar.
- On a Vanilla+ Features server all four become available after its hello; the chooser notes "opens a wheel of them" for the three box actions. A screenshot of the wheel shows 40 marker-gold pixels where » is drawn beside each of the three box slots and none beside Open ender chest or the inventory slot; hovered, "Shulker boxes" and "Shulker boxes in the inventory" measure exactly the width of their name plus " »" (83 and 167 GUI pixels) and Open ender chest exactly its plain name (90).
- The settings file the 1.2.1 JAR wrote, with Open shulker box… in slot 1, loads unchanged and that slot opens the Shulker boxes wheel with all fifteen boxes in the new order.
- Shulker boxes lists exactly the fifteen boxes and none of the three ender chests, in this order: apple (hotbar 3), Banana (row 2), Blue Shulker Box (ender chest), Cherries (ender chest), Cyan Shulker Box (row 1), Food in row 1, row 3, hotbar 4, hotbar 6, offhand, ender chest slot 1 and ender chest slot 4, Tools, Zebra in the hotbar, Zebra in the ender chest. That is case-insensitive A to Z, then main rows, hotbar, offhand, ender chest. Two pages of 12 and 3; Tab, scrolling and the arrow keys turn them, Escape closes. Places read "Inventory row 2, slot 5", "Inventory row 1, slot 1", "Inventory row 3, slot 9", "Hotbar slot 4", "Offhand", "Ender chest row 1, slot 1", "Ender chest row 3, slot 9", and "Inventory › Shulker box" for a nested path.
- Every box is then opened through each wheel that lists it, 30 openings: all fifteen through Shulker boxes, the ten inventory boxes through Shulker boxes in the inventory and the five ender chest boxes through Shulker boxes in the ender chest. Each wheel is titled for its scope and lists exactly its boxes in order. Each opens a shulker box screen: Tools with its ender chest inside, those from the ender chest as they were stored.
- Open ender chest takes the ender chest carried in the hotbar although the Tools box and the bundle come first in the server's list: copying those two items in place leaves the ender chest open, copying the hotbar one closes it (the server closes an opened item's screen when the stack it came from changes). Without the hotbar one it opens through the Tools box, the first of the two two-step paths.
- The radial closes when an item is given and when a box is copied into another slot. A box moved inside the ender chest, which the client cannot see, leaves the ender chest's wheel open; choosing it opens nothing and the server's "That item moved or changed. Try again." shows above the hotbar, and a new wheel lists the box at its new place, still in order.
- With boxes in the inventory and ender chest but no ender chest carried, Shulker boxes lists only the ten inventory boxes and Shulker boxes in the ender chest says "No shulker boxes in the ender chest. Carry an ender chest to reach the boxes inside it." With nothing carried: "No shulker boxes within reach. Carry an ender chest…", "No shulker boxes in the inventory." (no hint), the ender chest's message with the hint, and "No ender chest within reach.". With an ender chest carried and no boxes anywhere, the all and ender chest wheels say so without the hint.
- With Vanilla+ Features also on the client its tooltip hint still shows, so both mods hear the server; with Sorted as well every check passes; in singleplayer with Vanilla+ Features installed every check passes against the integrated server.

**List payload size.** The last step fills nine boxes in the main inventory, each with 27 items (14 written books, 13 diamond swords with seven enchantments and a name; the box is filled as a block, then copied into the inventory with `loot … mine`), carries no ender chest, and opens Shulker boxes in the inventory. The `vanilla_plus_features:list` payload for those nine entries, written again with the protocol's codec from what the client received (the channel name and packet framing come on top), is **15,016 bytes from Vanilla+ Features 1.1.0** (the listed boxes carry all 243 items) and **157 bytes from 1.1.1** (none). The check that each listed box keeps its `minecraft:container` component passes for both, and a box listed without its contents opens with all 27 items. Hotkey Wheel only draws the icon and name, so it behaves the same with both servers.

**Elytra switch** (`ElytraFlightTest`) passes as in 1.2.1 on the Vanilla+ Features 1.1.1 and 1.1.0 servers (23 checks each, including the armored chestplate made in an anvil on the server) and in singleplayer in the minimal, integrated and Tool Pouch profiles; with Vanilla++ the switch is not offered.

**Vanilla++, Buildprint and Blocktone.** The 1.2.1 coverage repeats with Vanilla++ 1.5.3, Buildprint 0.1.41 and Blocktone 0.1.41, natively and with Polymer: the suite's registered controls and configuration hub, the contextual Tool Pouch radial, BRBR coexistence, wheel-opened menus, child screens and the selection editor closed with the original opener, save, cancel and validation, reserved editor keys, the walking camera and the dedicated-server camera question. 1.3.0 adds no keys; Controlling's search finds the same seven Hotkey Wheel keys without Vanilla++ and six with it.

**Fixtures brought up to date.** `ContainerActionsTest` is rewritten for the three wheels and keeps every earlier check that still applies (the chooser no longer lists ender chests, so the three ender chest entries it used to open are now covered by Open ender chest). `ControlFolderTest` expects the four container actions. `UpgradeSourceTest` has a 1.2.1 settings file (container slots, the Minecraft look, light panels, the green accent, elytra flight off) and `UpgradeTest` loads it: the look, accent and switch load unchanged, the container slots keep their controls, Save in the editor writes the file back byte for byte, and only the two icon values change when new icons are set. `qa/run.py` passes the Vanilla+ Features version under test to the fixture (`HOTKEY_WHEEL_QA_SERVER_VPF_VERSION`, or the client's in singleplayer).

Not covered: a server with opening shulker boxes or nested opening switched off, so the ender chest's wheel being unavailable for that reason was not seen in a game; names that differ only by case, or a game language other than English (the collator follows the JVM's default locale); more boxes than one list holds (128); the radial staying open when the server resends an identical stack (the fast path's purpose, not forced); the House screens at GUI scales other than 2 and 3, and the container radials at any scale but 2; Vanilla+ Features 1.0.x servers (1.1.0 stands for every release that sends contents); Vanilla+ Features together with Buildprint, Blocktone or Vanilla++ (Vanilla+ Features declares Vanilla++ incompatible); the older Buildprint 0.1.16–0.1.19 fallbacks; hardware GPU rendering; a server on a separate machine. `qa/run-order.log` in the release folder also lists a first smoke run of the container fixture (168 checks passed) made before a screenshot was pointed at the right sector; it is not counted. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.2.1+26.3 verification (previous release)

**Status: release verified in a game.** The exact release JAR passes every profile of the full matrix with the supported versions of all three integrations, Vanilla++ Quality of Life Suite 1.5.3+26.3, Buildprint 0.1.39+26.3 and Blocktone for Buildprint 0.1.39.1, each followed by a restart. It also passes the new Vanilla+ Features profile against real dedicated servers, with and without Vanilla+ Features on the client, with Sorted, and in singleplayer. This is the first in-game QA of the 1.2 line; it found three defects in 1.2.0, fixed here. The 1.2.0 record below is kept for reference.

Release JAR: `hotkey-wheel-1.2.1+26.3.jar`, SHA-256 `e6edfc91fd375a700369a503b22bb02c19a788293c2f6d5a9eb4554e42ee1556`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0 (`--max-workers=2`, under `choom -n 500`); a second clean build with every task rerun gave the same bytes. Compared with 1.2.0, `ContainerProtocol`, `ContainerRequests`, `ControlPickerScreen`, `IconPickerScreen`, `LookDialog`, `LookScreen` and `LookTextField` changed.

## What changed in 1.2.1

- with Vanilla+ Features also on the client, both mods now hear the server: Hotkey Wheel registers its three receivers once the client has started and passes each message to the receiver already registered, and its list request IDs start at 2^20 (`qa/regressions/1.2.1-vanilla-plus-shared-receivers/`)
- the remove-folder question wraps its title; centred panel text and House light text fields no longer have a dark shadow on light panels (`qa/regressions/1.2.1-look-dialog-and-shadows/`)

## How the clients ran

`qa/run.py` now starts its own 1920×1080 Xvfb (displays :150 and :151 here, clear of the other runners on this machine) and gives the client an X11-only environment: `WAYLAND_DISPLAY`, `WAYLAND_SOCKET` and `EGL_PLATFORM` are removed, `XDG_SESSION_TYPE=x11`, `SDL_VIDEO_DRIVER` and `SDL_VIDEODRIVER` are `x11`, and `XDG_RUNTIME_DIR` is a private empty folder in the run. Before, the runner only set `SDL_VIDEODRIVER` and used whatever `DISPLAY` the caller had. After each launch it reads `/proc/<pid>/environ` and stops the client if any Wayland entry or the user's runtime folder is there; every run's `display-check.json` records the display and an empty list, so no client could open a window on the desktop. Software rendering (Mesa) throughout.

Dedicated servers for the Vanilla+ Features profile ran as separate processes from `qa/test_server.py`: Fabric Loader 0.19.5, Minecraft 26.3, Fabric API 0.165.2+26.3, a fresh flat world in peaceful, offline mode, the fixtures' player WheelQA as operator, on 127.0.0.1. One with Vanilla+ Features 1.0.0+26.3 (SHA-256 `c423dee4…01e8`, the newest release; no 1.0.1 was published during this work), one without it, never both at once and never alongside the integrated profile's in-process server.

## Results, 2026-11-14

Base inputs: Minecraft 26.3, Java 25, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3 and its client gametest module 6.0.12. Integrated profiles add Controlling 26.3.4, Searchables 1.0.3, Mod Menu 21.0.0, YACL 3.9.7 and Sorted 0.1.44+26.3 (`358df70d…`, newer than the 0.1.41 used for 1.1.3). The other inputs have the hashes of the 1.1.1 record: Buildprint `debca398…`, Blocktone 0.1.39.1 `75b40792…`, Vanilla++ `807083d8…`, standalone Tool Pouch `fcc2f984…`, BRBR `f02f61c6…`, Polymer `b18b0bb6…`. Each run's `provenance.json` lists every mod hash. Every run used the release JAR and the same fixture sources (`executed-source.json` hashes are identical across all 17 runs). Each full profile also loaded the settings files written by the published 1.0.11 and 1.1.1 JARs (`UpgradeTest`).

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none (no Mod Menu) | wheel 151, key management 88, moving slots 24, mod settings 7, icons 95, control folders 24, editor layout 61, layout 104, look 1,588, elytra 17, upgrade 22, folders 122 | 2,303 passed |
| integrated | Buildprint 0.1.39+26.3, Blocktone 0.1.39.1 | wheel 155, key management 88, Buildprint/Blocktone 233, Mouse 4 67, dedicated-server camera question 48, moving slots 24, mod settings 20, icons 95, control folders 44, editor layout 61, layout 104, look 1,609, elytra 17, upgrade 22, folders 140 | 2,727 passed |
| toolpouch | Buildprint, Blocktone + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel 155, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch 191, slot toggles 53, moving slots 24, mod settings 20, icons 95, control folders 51, editor layout 61, layout 134, look 1,612, elytra 17, upgrade 22, folders 140 | 2,963 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.3+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 155, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch and suite 206, BRBR 27, slot toggles 66, moving slots 24, mod settings 23, icons 97, control folders 51, editor layout 61, layout 134, look 1,624, elytra 10, upgrade 22, folders 140 | 3,028 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 3,028 passed |
| each of the five, restart | the settings that profile saved | restart 11 | 5 × 11 passed |
| Vanilla+ Features server, Hotkey Wheel alone | none | containers 65, elytra 23 | 88 passed |
| Vanilla+ Features server, both mods on the client | Vanilla+ Features 1.0.0+26.3 | containers 66, elytra 23 | 89 passed |
| Vanilla+ Features server, both mods and Sorted | Vanilla+ Features, Sorted 0.1.44 | containers 66, elytra 23 | 89 passed |
| server without Vanilla+ Features, each of the three client sets | as above | containers 8 | 3 × 8 passed |
| singleplayer, both mods on the client | Vanilla+ Features | containers 67 | 67 passed |

Total: 14,461 passing checks.

**Vanilla+ Features** (`ContainerActionsTest`). Wheel 1 holds Open shulker box…, Open ender chest and the inventory; every action is chosen by holding G, pointing and releasing, as a player does. On a server without Vanilla+ Features both actions are unavailable with "needs Vanilla+ Features on the server", the slots say so and draw the unavailable mark (`containers-unavailable-wheel.png`), the chooser lists them with that reason, and choosing either opens nothing and says why above the hotbar. On the Vanilla+ Features server both become available after its hello. The fixture fills the inventory with an ender chest, eight shulker boxes, a purple box holding an ender chest and a bundle holding an ender chest, and puts five boxes in the ender chest. The chooser lists exactly those 17 entries in the protocol's order, nested ones after their holder, on two pages of 12 and 5; Tab, scrolling and the arrow keys turn the page and Escape closes it. Each of the 17 is then chosen through the radial and opens: a shulker box screen for the boxes (the purple one with its ender chest inside, those from the ender chest empty), the ender chest screen with its contents for the three ender chest entries. Open ender chest opens the ender chest straight from the wheel. The radial closes when an item is given and when an item is copied into another slot. A box moved inside the ender chest, which the client cannot see, leaves the radial open; choosing it opens nothing and the server's "That item moved or changed. Try again." shows above the hotbar, and a new chooser lists the box at its new place. With nothing carried, the chooser and Open ender chest each say there is nothing within reach. With Vanilla+ Features also on the client the same checks pass, and a shulker box's tooltip shows Vanilla+ Features' own "Right-click to open" hint, which only appears once its client has the server's hello; 1.2.0 fails exactly there. With Sorted on the client as well the same checks pass, so Sorted does not hold back the open-screen packets. In singleplayer with Vanilla+ Features installed the same checks pass against the integrated server.

**Elytra switch** (`ElytraFlightTest`). On the Vanilla+ Features dedicated server, with the switch on, a jump in the air 25 blocks up with an elytra starts a glide. The Toggle elytra flight key (bound to K for the test) switches it off, says so above the hotbar and writes `"elytraFlightOff": true` at once; the same jump then starts no glide and the player is reminded "Elytra flight is off". Off survives a reload of the settings file. `/hotkeywheel elytra on`, `off` and the bare toggle work, and on leaves the setting out of the file. The wheel action shows the current state ("Elytra flight · On") and switches it both ways, with a glide refused and then allowed. A diamond chestplate and an elytra combined in an anvil on the server give a Vanilla+ Features armored chestplate (glider component, elytra kept in its data, elytra gone from the inventory); worn, it glides with the switch on and does not with it off. In the minimal, integrated and Tool Pouch profiles the same switch checks pass in singleplayer, without the anvil. With Vanilla++ (suite and Polymer profiles) there is no key, no Key Binds entry, no `/hotkeywheel` command and no chooser entry; a slot that already has the action is unavailable with the reason; a saved Off stays in the file but the elytra still glides; choosing the slot points to Vanilla++'s toggle. The restart game in every profile starts with elytra flight off and the Minecraft look from the previous game's file, and the saved Off blocks gliding exactly where the switch is offered.

**House look** (`LookTest`, every profile). In a 1280×800 window at GUI scale 2 (640×400) and 3 (427×267), in House dark, House light and the Minecraft look, the fixture screenshots and measures the editor on a wheel tab with a slot selected, on General and inside a folder named "Gemstones and other shiny things", the control chooser's folder list and its Minecraft controls folder, the icon picker, Move to… for that folder and the remove-folder question: 48 screens per profile. On every screen each visible widget lies inside the screen, no two overlap, and the editor's scrolling rows lie inside its panel. The question's widest line fits its panel. Text-field text is shadowed only in House dark and in vanilla's black field. On light panels no dark shadow pixel sits under the page label. A panel strip measures 32 in House dark, 194 in House light and 187 in the Minecraft look (0–255). The footer switches save at once: light panels as `"lightMode": true`, the Minecraft look as `"look": "minecraft"`, a colour from the list as `"accent"`; the defaults stay out of the file; Cancel and Save in the editor keep the look chosen while it was open. The only shortened label is the current folder's breadcrumb at GUI scale 3, which ends in an ellipsis by design. Screenshots are in `qa/<profile>/screenshots/` of the release folder, named `look-<look>-scale-<n>-<screen>.png`.

**Vanilla++, Buildprint and Blocktone.** The 1.1.3 coverage repeats with Vanilla++ 1.5.3, Buildprint 0.1.39 and Blocktone 0.1.39.1, natively and with Polymer: the suite's registered controls and configuration hub, the contextual Tool Pouch radial, BRBR coexistence, wheel-opened menus, child screens and the selection editor closed with the original opener, save, cancel and validation, reserved editor keys, the walking camera and the dedicated-server camera question. The new key (Toggle elytra flight) is unbound and takes no Buildprint, Blocktone or Vanilla++ key; Controlling's search finds seven Hotkey Wheel keys without Vanilla++ and six with it.

**Fixtures brought up to date.** The 1.1.x fixtures now follow the 1.2 screens without dropping a check: the open tab is found by being drawn pressed in rather than by a "● " prefix, tabs carry the wheel's name, the remove-folder question is a `LookDialog` named for its folder, Move to… measures its subtitle from where 1.2 draws it, the chooser's Hotkey Wheel actions folder is checked for its exact contents, and the key counts include the elytra key. Button lookups now prefer an exact label: before, "Save" matched a tab named "Saved from UI", so a 1.1.x check of a failed save had been pressing the tab; the save-failure check now also reads the editor's error line. `QaSetupTest` marks Sorted 0.1.44's first-run guide seen, since it opens over whatever screen is up once a world loads. The Buildprint save check waits up to 40 ticks for Buildprint to clear the selection after the file appears, since the file is written off the main thread.

Not covered: Vanilla+ Features with its opening features switched off (flags other than all on) or speaking another protocol version; an ender chest change closing the chooser, which the client cannot see (the server refuses the stale entry instead, as checked); Armored Elytra's own items (Vanilla+ Features' armored chestplate was used); Vanilla+ Features together with Buildprint, Blocktone or Vanilla++ (Vanilla+ Features declares Vanilla++ incompatible); the House screens at GUI scales other than 2 and 3, keyboard focus in them, and accents beyond the first two; the older Buildprint 0.1.16–0.1.19 fallbacks; key bindings surviving a restart without the harness's option reset (read back with `Options.load`); hardware GPU rendering; a server on a separate machine. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.2.0+26.3 verification (previous release)

**Status: compiled and logically reviewed, not runtime-tested.** At the user's request (2026-11-14) no game client, dedicated server or rendered test ran for this release; this overrides, for 1.2.0 only, the standing rule that every build is verified in a game with Vanilla++, Buildprint and Blocktone. What was checked instead: the release JAR compiles; settings files round-trip unchanged through the release's own settings code (a plain JVM check, no game); and the integrations were reviewed by reading their code, metadata and mixins next to Hotkey Wheel's integration code. Nothing below claims that an integration works in a running game. The 1.1.3 record further down was runtime-verified and is kept for reference; it does not prove 1.2.0.

Release JAR: `hotkey-wheel-1.2.0+26.3.jar`; its SHA-256 is in the release folder's `SHA256SUMS.sha256`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0 (`--max-workers=2`, `-Xmx2G`, under `choom -n 500`), against Minecraft 26.3, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3, Mod Menu 21.0.0, Buildprint 0.1.38+26.3 and Tool Pouch 1.2.0+26.3 (compile-only, as before). `gradlew build` succeeds with no Java compiler errors or warnings (Gradle prints its existing build-script deprecation notice); a second clean build with every task rerun gave the same bytes.

## What changed in 1.2.0

- the editor, control chooser, icon picker, Move to… and the remove-folder question are rebuilt on one frame in the House look (default) or the Minecraft look, switched from the footer and saved at once in `hotkey-wheel.json` (`look`, `lightMode`, `accent`, each left out at its default); the radials are unchanged
- the elytra flight switch: a `LocalPlayer.aiStep` wrap around `tryToStartFallFlying` (MixinExtras `@WrapOperation`, optional), a key, `/hotkeywheel elytra [on|off]` and the `hotkey_wheel:action/elytra_flight` wheel action; saved as `elytraFlightOff`; not offered, and a saved Off ignored, when `vpp_mod_suite` is loaded
- the client side of the Vanilla+ Features container protocol 1 (`vanilla_plus_features:hello`, `list_request`, `list`, `open`, `open_result`) with Hotkey Wheel's own codecs, the **Open ender chest** and **Open shulker box…** wheel actions and the container radial
- Tool Pouch calls are guarded: a changed Tool Pouch switches the integration off with one warning instead of throwing; `ToolPouchWidgetMixin` is `require = 0`
- Buildprint's camera question is recognised by the dialog's simple class name `KitChoiceDialog` and a title key ending in `.camera.title`, so the mod names no library package
- the Hotkey Wheel actions folder in the control chooser; `ItemRadial` shared by both item radials

## Checks run, 2026-11-14

**Compile.** `gradlew build` passes; the JAR holds the new classes, `hotkey-wheel.mixins.json` lists `LocalPlayerGlideMixin` and `LivingEntityGlideAccess`, and no file in the JAR contains the name of the design kit's source library.

**Settings round trip (JVM only).** A small program loaded five settings files with the 1.1.3 release JAR's `WheelConfig` and with 1.2.0's, normalized each as Save does and wrote it back with the same Gson settings (Gson 2.14.0). Four were written by earlier releases in earlier QA runs (Buildprint-toning integration profiles and the 1.1.x API baseline); one is a hand-written 1.1.x file with nested folders, a mod settings slot, a Tool Pouch slot toggle, Blocktone's removed instant-break control, a Hotkey Wheel icon and `modControlsInOneFolder`. 1.2.0's output is byte-identical to 1.1.3's for all five, and the four release-written files are written back byte-identical to themselves. The new fields only appear when set away from their defaults.

## Logical compatibility review

Each integration was read from the exact JAR named here. "Logically compatible" means the code paths do not conflict on reading; it is not runtime evidence.

| Integration | JAR reviewed (SHA-256) |
| --- | --- |
| Buildprint 0.1.39+26.3 | `buildprint-fabric-0.1.39+26.3.jar` (`debca398…901f`) |
| Blocktone for Buildprint 0.1.39.1 | `buildprint-toning-0.1.39.1.jar` (`75b40792…19d0`) |
| Vanilla++ Quality of Life Suite 1.5.3+26.3 | `vanilla-plusplus-quality-of-life-suite-1.5.3+26.3.jar` (`807083d8…2b39`), bundling Tool Pouch 1.2.0+26.3 |
| Sorted 0.1.44+26.3 and 0.1.42+26.3 | `sorted-fabric-0.1.44+26.3.jar` (`358df70d…5d65`), `sorted-fabric-0.1.42+26.3.jar` (`596e85d0…c43a`) |
| Armored Elytra 1.16.0 (for the elytra switch) | `armored-elytra-1.16.0.jar` (`c139e1e7…30dc`) |

**Buildprint 0.1.39.** Hotkey Wheel's Buildprint code (`BuildprintApiIntegration`, `BuildprintEditorReturn`, `WheelMenuReturn`) is unchanged apart from two points. The HUD predicate passed to `BuildprintHud.hideWhile` now covers both item radials through `ItemRadial`, so Buildprint's HUD also hides under the new container radial. The camera-question match was loosened from the full class and key names to the class's simple name and the key's ending; in 0.1.39 the dialog class is still `KitChoiceDialog` in the bundled UI library and the question's key, set in the bundled controls library's `CameraChoice`, still ends in `.camera.title`, so the match still finds it. Buildprint's client mixins (`buildprint.client.mixins.json`) and its bundled libraries' mixins were listed: none targets `LocalPlayer.aiStep` or calls `tryToStartFallFlying`, so the glide wrap cannot collide with them; the only freecam mixin targets `EntityRenderDispatcher`. Hotkey Wheel's keyboard and mouse injections (order 900 before Buildprint's 1000) are unchanged. The new key is unbound by default, so it takes no Buildprint key. The editor and pickers are only Hotkey Wheel's own screens; none of Buildprint's menus, child screens or save/cancel paths changed.

**Blocktone 0.1.39.1.** Its two mixins (`RegionCoverPickingMixin`, `ExcavatorScopeMixin`) target Buildprint internals only, and it requires Buildprint `=0.1.39+26.3`. Hotkey Wheel's Blocktone handling (the instant-break to excavator replacement, the instant-break settings menu and the editor-menu screen names) is unchanged.

**Vanilla++ 1.5.3.** The suite's mod ID is `vpp_mod_suite`. With it loaded, `ElytraFlight.offered()` is false: the key and `/hotkeywheel` command are not registered, the action is left out of the chooser, a slot that already has it shows as unavailable, and a saved `elytraFlightOff` is ignored by the glide wrap, so the suite's pouch elytra toggle stays the only one. The suite's own mixins (`suite_features`, `suite_pickup`, `suite_pets`, and `suite_mod_menu`, which targets Mod Menu's `FabricMod`, `ModMenu`, Fzzy Config's entry builder and Chalk) do not touch `LocalPlayer`, the keyboard, the mouse or Hotkey Wheel's screens, and the suite JAR names no Hotkey Wheel class. The bundled Tool Pouch 1.2.0 hooks `LivingEntity.canGlide` and `Player.aiStep`, not `LocalPlayer.aiStep`; Hotkey Wheel's reminder reads `canGlide` through an invoker, so a pouch elytra counts. The Tool Pouch API Hotkey Wheel calls is the 1.2.0 API it compiles against, now wrapped so a mismatch switches the integration off. Hotkey Wheel's Mod Menu factory still returns `new WheelEditorScreen(parent)`, so the suite's configuration hub and Mod Menu open it as before.

**Sorted 0.1.44 and 0.1.42.** Both register four controls in Minecraft's Inventory category: search on the grave key, quick sort on R, keep list and quick stack unbound. None meets Hotkey Wheel's defaults (G, Tab, U) or the new unbound key. Sorted's client mixins were listed: `KeyboardHandlerMixin` only notes modifiers on `keyPress`; `LocalPlayerMixin` targets `drop(Z)Z`, not `aiStep`; `GuiMixin`, `MinecraftMixin` and `ScreenMixin` track screens and suppress screens only during Sorted's own background container work; `ClientScreenOpenMixin` watches `handleOpenScreen`. A shulker box or ender chest opened through Vanilla+ Features arrives as an ordinary open-screen packet, which Sorted only intercepts for its own pending background opens; that interplay was not exercised. Sorted's controls appear in its own chooser folder, and its settings are reachable as a Mod settings slot, both unchanged. Quick sort only acts inside an inventory screen, so a wheel slot for it does nothing during play; that is Sorted's behaviour, as before.

**Vanilla+ Features (protocol 1).** Hotkey Wheel defines its own payload records and codecs from the protocol text and never loads a Vanilla+ Features class. Without Vanilla+ Features on the client it registers the five payload types itself. With it (mod ID assumed to be `vanilla_plus_features`, the protocol namespace), or whenever registration finds the types already registered, it registers none and converts between the two mods' payload objects through the wire format, using the codec Fabric API holds for each ID; this reads Fabric API's internal `PayloadTypeRegistryImpl`, inside a guard that switches the actions off if it changes. Receivers are registered as global client receivers, so the server's `canSend` check for `hello` passes. Client rules as implemented: nothing is sent before a `hello` on this connection (state resets when the connection is created and on disconnect); a `hello` with another protocol version makes the actions unavailable with that reason; flags bit 0 and bit 1 gate shulker boxes and ender chests, bit 2 is left to the server; one request at a time (5-second timeout); at most four sends in any second; `list` replies are matched by request ID, lists over 128 entries are refused, and entries with a bad kind, 0 or more than 4 steps, a negative index, a first step outside the inventory and ender chest, or a later step outside bundles and shulker boxes are dropped; `open` carries exactly the listed kind, path and fingerprint; `open_result` is shown above the hotbar, with a fallback text per status when its message is empty; the radial closes when any inventory or ender chest slot changes, another container opens, the window loses focus or a new `hello` arrives. Minecraft/vanilla-plus-features did not exist on this machine when this review was written, so the server side was not read; see the final report for any later difference.

**Mod Menu, Controlling, Searchables, Tool Pouch, Armored Elytra.** Every optional class reference stays behind a loaded-mod check or a nested holder class: Buildprint (`isModLoaded` and `Class.forName` before the public API holders), Tool Pouch (`available()` and `supported()` before the native holders, now also catching `LinkageError`), Mod Menu (`modMenuPresent()` before reading entrypoints; `ModMenuIntegration` is only loaded by Mod Menu), Controlling (`@Pseudo` mixin with `require = 0` and reflection), Searchables (no code; Controlling's search finds the keys) and Vanilla+ Features (no compile reference at all). Mixins that target other mods are `@Pseudo` with `require = 0`. Slots for an absent integration keep their saved control and show as unavailable with the reason. Armored Elytra 1.16.0 has no flight mixin: its armored elytra is a copy of a `minecraft:elytra` stack with the chestplate kept in custom data, so it glides through the vanilla `glider` component and the same `tryToStartFallFlying` call that the switch suppresses.

## Not done

- No game client or server ran, so nothing above is runtime evidence: not the House or Minecraft look at any GUI scale, the description box, the accent list, the elytra switch on a server, the container protocol against a real Vanilla+ Features server, or any of the three required integrations.
- The rendered fixtures in `qa/` were not updated for the new screens. Several look for the old widgets (`EditBox`, `ConfirmScreen`, the "● " tab marker) or the old positions (`EditorLayoutTest`, `FolderWheelTest`, `ControlFolderTest`, `IconPickerTest`, `ModSettingsTest`, `WheelClientTest` and others) and must be brought up to date before the next runtime QA.
- Historical QA records, the Buildprint API audit's links to Buildprint's official documentation and the QA fixture sources still name Buildprint's bundled library where they cite its classes or its documentation site; the mod's source and JAR do not.

# Hotkey Wheel 1.1.3+26.3 verification (previous release)

**Status: release verified.** The exact release JAR passes every profile of the full matrix with the supported versions of all three integrations: Vanilla++ Quality of Life Suite 1.5.3+26.3, Buildprint 0.1.39+26.3 and Blocktone for Buildprint 0.1.39.1. Each profile is followed by a restart, a second game that loads the settings the first one saved, and every profile loads settings written by the published 1.0.11 and 1.1.1 JARs. It passes with a dedicated server, standalone Tool Pouch 1.2.0, BRBR 1.11.8, Polymer 0.18.7, Sorted 0.1.41, Controlling 26.3.4 and Mod Menu 21.0.0. This also covers 1.1.2's features in the integrated, standalone Tool Pouch and Polymer profiles, which 1.1.2 did not run. The 1.1.2 record below is kept for reference.

Release JAR: `hotkey-wheel-1.1.3+26.3.jar`, SHA-256 `bff89476f8717774197ff3bfc524af577edbd3126b661136c99f591371c70de6`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0; a second clean build with every task rerun gave the same bytes. Compared with 1.1.2, `RadialGeometry`, `WheelScreen`, `ToolPouchRadialScreen` and `WheelUi` changed, along with the description in `fabric.mod.json`.

## What changed in 1.1.3

- the hint under the wheel, its folders and the Tool Pouch item radial sits with the hovered name and the key line, just under the radial, instead of over the hotbar; the three lines stay at least 2 pixels above the hearts at every GUI scale and window size, the radial moves up and if needed shrinks to make room, and a hint too wide for the screen wraps
- `fabric.mod.json` describes the new icon choices

## Results, 2026-11-11

Every run used the release JAR and the same fixture sources, on a 1920×1080 Xvfb screen with Mesa's software renderer; the game window is 1280×800 unless a fixture resizes it. Inputs came from an isolated copy of the 1.1.1 record's mods with the same hashes; no run touched the user's launcher profiles or display.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none (no Mod Menu) | wheel 150, key management 88, moving slots 24, mod settings 7, icons 94, control folders 22, editor layout 60, layout 98, upgrade 22, folders 122 | 687 passed |
| integrated | Buildprint 0.1.39+26.3, Blocktone 0.1.39.1 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, dedicated-server camera question 48, moving slots 24, mod settings 20, icons 94, control folders 42, editor layout 60, layout 98, upgrade 22, folders 140 | 1,090 passed |
| toolpouch | Buildprint, Blocktone + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch 191, slot toggles 53, moving slots 24, mod settings 20, icons 94, control folders 49, editor layout 60, layout 128, upgrade 22, folders 140 | 1,323 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.3+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch and suite 206, BRBR 27, slot toggles 66, moving slots 24, mod settings 23, icons 96, control folders 49, editor layout 60, layout 128, upgrade 22, folders 140 | 1,383 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 1,383 passed |
| each profile, restart | the settings that profile saved | restart 8 | 5 × 8 passed |

Total: 5,906 passing checks. The input hashes are those of the 1.1.1 record (Buildprint `debca398…`, Blocktone 0.1.39.1 `75b40792…`, Vanilla++ `807083d8…`, standalone Tool Pouch `fcc2f984…`, BRBR `f02f61c6…`, Polymer `b18b0bb6…`, Mod Menu `837812c6…`, Sorted `bf378221…`); each run's `provenance.json` lists every mod hash, including the five small icon fixture mods.

**Layout** (`LayoutScaleTest`, every profile). The wheel, a folder opened from it and, with Tool Pouch, the Tool Pouch item radial are opened with a slot hovered at GUI scale 2 and 3 in a 1280×800 window, GUI scale 4 in a 1920×1080 window, 640×360 and 683×384 windows at Minecraft's automatic scale, and a 640×480 window at scale 2, which is the smallest GUI Minecraft allows (320×240). Each case checks the scale actually used, then that the hovered name, the key line and the hint end at least 2 pixels above the hearts, that the hint sits under the key line, that the key line fits the screen, and that the title stays clear of a hovered top sector. The folder radial sits exactly where the wheel does, and the Tool Pouch radial follows the same placement rule. Measured, in GUI pixels:

| Screen | GUI | Radius | Centre | Text ends | Hearts start |
| --- | --- | --- | --- | --- | --- |
| 1280×800, scale 2 | 640×400 | 110 | 184 | 347 | 361 |
| 1280×800, scale 3 | 427×267 | 74 | 99 | 226 | 228 |
| 1920×1080, scale 4 | 480×270 | 76 | 100 | 229 | 231 |
| 640×360 window | 640×360 | 110 | 156 | 319 | 321 |
| 683×384 window | 683×384 | 110 | 176 | 339 | 345 |
| 640×480, scale 2 | 320×240 | 61 | 85 | 199 | 201 |

At 640×400, 683×384, 720×450 and 960×540 the wheel keeps 1.1.1's geometry; only the hint moved. Every current hint fits on one line even at 320 GUI pixels, so the wrapping path is not exercised. The Move to… checks from 1.1.2 repeat unchanged.

**1.1.2 features in every profile.** The icons, the control chooser's folders, the editor's General and wheel tabs with the settings key, the restart and the upgrade from 1.0.11 and 1.1.1 settings pass in all five profiles, as recorded for 1.1.2 below. In the integrated profile the control folders are Minecraft controls, Mod settings, Buildprint, Mod Menu and Sorted; the standalone Tool Pouch is its own folder in the toolpouch profile, with its slot toggles. U, the settings key's default, is shared with no other control in any profile.

**Vanilla++, Buildprint and Blocktone.** The 1.1.1 coverage repeats with Vanilla++ 1.5.3, Buildprint 0.1.39 and Blocktone 0.1.39.1, natively and with Polymer: the suite's registered controls and configuration hub, the contextual Tool Pouch radial, BRBR coexistence, wheel-opened menus, child screens and the selection editor closed with the original opener, save, cancel and validation, reserved editor keys, the walking camera and the dedicated-server camera question.

Not covered: Blocktone 0.1.39, the older Buildprint 0.1.16–0.1.19 fallbacks, the hint's wrapping (no current hint needs it), key bindings surviving a restart without the harness's option reset (read back with `Options.load`), hardware GPU rendering, a server on a separate machine, and Controlling's other views. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.1.2+26.3 verification (previous release)

**Status: smoke-tested and targeted-tested, at the user's request.** The full five-profile matrix was not run for this release. The exact release JAR passes every report in the minimal profile and in the Vanilla++ suite profile with Vanilla++ Quality of Life Suite 1.5.3+26.3, Buildprint 0.1.39+26.3 and Blocktone for Buildprint 0.1.39.1, and each profile then passes a restart: a second game that loads the settings the first one saved. The integrated, standalone Tool Pouch and Polymer profiles were not run, and neither was the dedicated-server camera question, which only runs in the integrated profile. The 1.1.1 record below is kept for reference.

Release JAR: `hotkey-wheel-1.1.2+26.3.jar`, SHA-256 `d65f3c998d1bd258d5af0eb94c411b8bc840b4f9609f59bdd3eded3d01795284`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0; a second clean build with every task rerun gave the same bytes. Compared with 1.1.1, `WheelIcons`, `ModIcons`, `ControlOwners` and the `KeyMappingOwnerMixin` are new, along with 39 GUI sprites in `textures/gui/sprites/icon/`; `ControlPickerScreen`, `HotkeyWheelClient`, `IconPickerScreen`, `ModSettingsActions`, `MoveSlotScreen`, `RadialGeometry`, `ToolPouchRadialScreen`, `WheelBindings`, `WheelConfig`, `WheelEditorScreen`, `WheelScreen` and `WheelUi` changed, as did the language file and the mixin list.

## What changed in 1.1.2

- the icon picker offers 39 original Hotkey Wheel icons and every installed mod's icon besides blocks and items, saved as `hotkey_wheel:icon/<name>` and `hotkey_wheel:mod/<modid>`
- **Settings from an open wheel** (U by default) opens the editor on the open wheel and folder
- the control chooser sorts controls into Minecraft controls, Mod settings, a folder per mod and Other controls, with an option for one Mod controls folder
- the editor has a General tab, and each wheel's tab starts with that wheel's own settings
- fixes: at GUI scale 3 the wheel's hovered name and key line no longer cover the hearts and hotbar, and the Move to… subtitle wraps and says "go" for a folder

## Results, 2026-11-11

Every run used the release JAR and the same fixture sources, on Xvfb with Mesa's software renderer. Inputs came from an isolated copy of the 1.1.1 record's mods with the same hashes; no run touched the user's launcher profiles or display.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none (no Mod Menu) | wheel 150, key management 88, moving slots 24, mod settings 7, icons 94, control folders 22, editor layout 60, GUI scale 32, upgrade 22, folders 122 | 621 passed |
| minimal, restart | the settings saved above | restart 8 | 8 passed |
| suite | Buildprint 0.1.39+26.3, Blocktone 0.1.39.1, Vanilla++ 1.5.3+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch and suite 206, BRBR 27, slot toggles 66, moving slots 24, mod settings 23, icons 96, control folders 49, editor layout 60, GUI scale 32, upgrade 22, folders 140 | 1,287 passed |
| suite, restart | the settings saved above | restart 8 | 8 passed |

Total: 1,924 passing checks. The input hashes are those of the 1.1.1 record: Buildprint `debca398…`, Blocktone 0.1.39.1 `75b40792…`, Vanilla++ `807083d8…`, BRBR `f02f61c6…`, Mod Menu `837812c6…`, Sorted `bf378221…`; each run's `provenance.json` lists every mod hash, including the five small fixture mods below.

**Icons** (`IconPickerTest`, both profiles). Installed mods that declare an icon are listed (Hotkey Wheel, Fabric API, Fabric Loader and, in the suite, Vanilla++, the Tool Pouch, Chalk, MapStitch and other mods it bundles, BRBR, Buildprint, Mod Menu and the libraries); Minecraft and Java are not; Fabric API's modules, whose icon is Fabric API's, are not listed separately; a mod without an icon is not listed. Five fixture mods test unusable icons: a 48×24 PNG loads into a 64×64 texture with transparent bands above and below; a file that is not a PNG, a PNG header claiming 9000×9000 pixels, and a declared icon missing from the JAR are refused without a crash and drawn as the puzzle piece; the texture is uploaded once, released, and loaded again when next needed. With no search the picker lists the 39 icons first, cog first, then mods' icons by name, then blocks and items, modded ones included; all 38 requested icons and the puzzle piece have sprites. Searches: **settings** and **gear** find the cog first, **x** finds Close first, **list** both lists, **book** gives the Book item, then the bookmark icon, then Bookshelf, then in the suite BRBR's icon before Enchanted Book; a mod's name and ID find its icon; **stone** and `minecraft:iron_pickaxe` still work. Through the editor, slots and folders take a Hotkey Wheel icon and a mod icon, including a slot inside a folder; Save writes them to the `icon` field, a reload keeps them, and a slot for a removed mod keeps `hotkey_wheel:mod/hkwqa_removed_mod`. On the wheel, screenshots are read pixel by pixel: the cog, the folder's star and the removed mod's puzzle piece draw as light glyphs, and the mod icon draws its own picture. Before joining a world the picker can already choose a Hotkey Wheel icon.

**Restart** (`RestartTest`, a second game in each profile). The settings file the first game saved loads at startup unchanged, with every icon; the cog draws on the wheel; selecting it opens the inventory; the settings key opens the editor from the wheel; and Save writes the same file. The client gametest harness starts every game with default options, so the saved key bindings are read back with Minecraft's own `Options.load` and the settings key's new binding (P) is checked after that.

**Upgrade** (`UpgradeTest`, both profiles). Settings files written by the published 1.0.11 and 1.1.1 JARs themselves (`qa/regressions/1.1.2-upgrade-from-1.0.11-and-1.1.1/`) load without being called unreadable and keep every setting, remembered key, pouch toggle, mod settings action, the instant-break control and folders three levels deep. A Save in the new editor, after visiting General and Wheel 1, writes each file back byte for byte and keeps the removed key removed. Giving two slots new icons changes only those two values. The control chooser opens on the upgraded settings.

**Control folders** (`ControlFolderTest`, both profiles). Every control is credited to the mod whose code created it: Minecraft's to Minecraft, Hotkey Wheel's to Hotkey Wheel, and in the suite Buildprint's 16 controls to Buildprint, Tool Pouch's to the Tool Pouch bundled in Vanilla++, and BRBR, MapStitch, Mod Menu, Sorted, Tiered Backpacks and Vanilla++ to themselves; Fabric API's registration helper is never credited, and no suite control lands in Other controls. Blocktone 0.1.39.1 registers no controls of its own. The folders come in order: Minecraft controls, Mod settings (with Mod Menu), each mod by name, then Other controls; every control is in exactly one folder; Minecraft controls holds only Minecraft's, under its categories; Tool Pouch's folder holds its controls and its slot toggles. Escape inside a folder goes back; paging through Minecraft controls and choosing Inventory saves `key.inventory`; a search lists matches from every folder with the folder's name. With one Mod controls folder the list is Minecraft controls, Mod settings, Mod controls, and Mod controls holds every mod's controls. The General setting reaches the picker opened from a slot before Save; Cancel discards it; Save writes `"modControlsInOneFolder": true`, which survives a reload and is left out of the file again when turned off.

**Editor and the settings key** (`EditorLayoutTest`, both profiles). The default U is shared with no other control in either profile, including Buildprint's (which uses K) and Vanilla++'s, and is not a key Safe mode reserves. The editor opens on Wheel 1; the tabs are General and each active wheel. A wheel tab shows its name, opening key, Open mode, Outside wheel and the slots, and none of the general settings; General shows active wheels, cycle, configure and settings keys, Safe mode, Restore keys, Mod controls and the three integrations, and no wheel settings. Edits on both tabs wait for Save, Cancel discards them, switching tabs keeps the draft, and Save applies and keeps them through a reload. The settings key may not share the cycle key or another wheel's opener, Safe mode refuses the left mouse button for it, and it may share Configure wheels. In a world, U pressed with wheel 1 open two folders deep opens the editor on Wheel 1 inside Tools › Deep; releasing the held wheel key leaves the editor open and uses no slot; Cancel returns to the game. From wheel 2 in Toggle mode it opens on Wheel 2. Outside a wheel U does nothing.

**GUI scale 3** (`LayoutScaleTest`, both profiles). At 1280×800 and GUI scale 3 (427×267 GUI pixels) the wheel's radius drops from 88 to 80 and its centre moves up 9 pixels, so the hovered name and the key line end at the top of the hearts row (228 of 228) and the title stays on screen. At GUI scale 2 the wheel is placed exactly as in 1.1.1, as are 640×360, 683×384, 720×450 and 960×540. The Move to… subtitle for a slot is one line at GUI scale 2, as before, and says "goes"; for a folder it says "go" and wraps to two lines at both scales; every line fits the screen and the levels start below it, at the same place as before on GUI scale 2.

**Smoke.** In both profiles the existing fixtures repeat unchanged apart from their editor navigation: wheels open, select, run controls and Hold actions, the editor opens and saves, folders, Move to…, mod settings, the Key Binds marker and Controlling's list work, and in the suite profile Vanilla++'s controls and configuration, the Tool Pouch radial and slot toggles, BRBR, and Buildprint and Blocktone menus closed with the original opener all pass as in 1.1.1. The fixtures now press General before Restore keys and the cycle key, the icon button is called **Choose icon…**, and Controlling's search finds the wheel's six keys.

Not covered in 1.1.2: the integrated, standalone Tool Pouch and Polymer profiles; the dedicated-server camera question; Blocktone 0.1.39; key bindings surviving a restart without the harness's option reset (read back with `Options.load` instead); GUI scales other than 2 and 3 in a running game; mods whose code creates other mods' controls; the Tool Pouch item radial at GUI scale 3, which shares the wheel's placement but was not screenshotted; hardware GPU rendering. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.1.1+26.3 verification (previous release)

**Status: release verified.** The exact release JAR passes every profile with the supported versions of all three integrations: Vanilla++ Quality of Life Suite 1.5.3+26.3, Buildprint 0.1.39+26.3 and Blocktone for Buildprint 0.1.39.1. It also passes the integrated profile with the previous Blocktone 0.1.39, whose instant-break is still there. It passes with a dedicated server, standalone Tool Pouch 1.2.0, BRBR 1.11.8, Polymer 0.18.7, Sorted 0.1.41, Controlling 26.3.4 and Mod Menu 21.0.0. The 1.1.0 record below is kept for reference.

Release JAR: `hotkey-wheel-1.1.1+26.3.jar`, SHA-256 `dd45d3f106071f61e48f0dd723bf9cd59caa2275514d5c9fca16dc63a4d686f2`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0; a second clean build gave the same bytes. Compared with 1.1.0, `ModSettingsActions` and `MoveSlotScreen` are new; `ControlPickerScreen`, `ControlsMarker`, `HotkeyWheelClient`, `WheelEditorScreen`, `WheelMenuReturn` and `WheelScreen` changed.

## What changed in 1.1.1

- **Move to…** moves a slot, or a folder with its contents, to another level of the wheel, refusing full levels, places too deep and a folder's own insides
- **Mod settings** wheel actions open a mod's settings screen through Mod Menu's public entrypoints, saved as `modmenu:config/<modid>`, and close with the original opener
- slots saved with Blocktone's removed Toggle instant-break act as Buildprint's Toggle Excavator, including Unbind normal key and recovery

## Results, 2026-11-10

Every profile used the release JAR and the same fixture sources, on Xvfb with Mesa's software renderer. Inputs came from an isolated copy of the 1.1.0 record's mods with the same hashes; no run touched the user's launcher profiles or display.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none (no Mod Menu) | wheel 150, key management 88, moving slots 24, mod settings 7, folders 122 | 391 passed |
| integrated | Buildprint 0.1.39+26.3, Blocktone 0.1.39.1 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, dedicated-server camera question 48, moving slots 24, mod settings 20, folders 140 | 774 passed |
| toolpouch | Buildprint, Blocktone + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch 191, slot toggles 53, moving slots 24, mod settings 20, folders 140 | 970 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.3+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 154, key management 88, Buildprint/Blocktone 233, Mouse 4 67, Tool Pouch and suite 206, BRBR 27, slot toggles 66, moving slots 24, mod settings 23, folders 140 | 1,028 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 1,028 passed |

Total: 4,191 passing checks. With Blocktone 0.1.39 in place of 0.1.39.1, the integrated profile passes 768 checks (Buildprint/Blocktone 227, the 1.1.0 instant-break checks; the rest as above); those reports are kept in the release folder under `qa/blocktone-0.1.39/`.

| Mod | Version | SHA-256 |
| --- | --- | --- |
| Buildprint (original developer release) | 0.1.39+26.3 | `debca39878adab6c8017b89ead5e1c196b609dfec1e925fc5ac957a09589901f` |
| Blocktone for Buildprint | 0.1.39.1 | `75b40792c5d998995ebf17a6907e549c9d73971ba03af89d92ba890da7c919d0` |
| Blocktone for Buildprint (second run) | 0.1.39 | `81f8d793380c340e800c657a418288cc817508c53d2a0c5b87cb09e9e28b8422` |
| Vanilla++ Quality of Life Suite | 1.5.3+26.3 | `807083d8c7fb232c7616004575f36145562b17b46477c870cf4c5888fe3a2b39` |
| Tool Pouch (standalone profile) | 1.2.0+26.3 | `fcc2f984c910c4002f9936bb5dcd2ee4f6a065b0bfee5d814325c425d0a9a1e1` |
| Better Recipe Book Rebetterered | 1.11.8+26.3 | `f02f61c6b710fc9ae04503dd245bb4283ef323ccfa278408fad58467ecbd9e16` |
| Polymer | 0.18.7+26.3 | `b18b0bb66fc8455fbf43f8a54e226952c630ab0cfee433e6585520c0e591538b` |
| Mod Menu | 21.0.0 | `837812c6c98d66141db7b5dcae668f27fb78d557e8f4c0c89912985fc26a5e6f` |
| Sorted | 0.1.41+26.3 | `bf378221dd17a81dd6985a3c1fb233ac5c465d5a0a32ae6917ae2d4b649368c1` |

Base set as for 1.1.0: Minecraft 26.3, Java 25, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3 and its client gametest module 6.0.12; integrated profiles add Controlling 26.3.4, Searchables 1.0.3, Sorted 0.1.41, Mod Menu 21.0.0 and YACL 3.9.7. Each profile's `provenance.json` has every mod hash.

**Moving slots** (`MoveSlotTest`, every profile, 24 checks). On a wheel with a slot that unbinds its key, folders three levels deep and a full folder: the picker lists the wheel and all six folders; the current level, the full folder, a place where a folder would end up four levels deep, a folder's own insides and a full top level are refused and say why,, and choosing a refused level does nothing; a slot may go into a folder three levels deep. A move changes nothing until Save, and Cancel discards it. Saved moves into a folder, out to the top level and of a folder with its contents into another folder keep the slot's control, icon, label, Hold action and Unbind normal key byte for byte, keep the removed key removed and its recovery key remembered, and leave the old level.

**Mod settings** (`ModSettingsTest`, every profile). With Mod Menu: the picker lists Hotkey Wheel, Buildprint (provided by its bundled settings library), Vanilla++ in the suite profiles and Minecraft (offered by Mod Menu itself), and not Fabric Loader, Fabric API, Searchables or Controlling; choosing Hotkey Wheel's entry saves `modmenu:config/hotkey_wheel`, which round-trips through the file. From a wheel, Hotkey Wheel's editor, Buildprint's settings and Vanilla++'s Fzzy Config screen open, and the original opener closes each back to the game; a Hold action in a folder opens Hotkey Wheel's settings the same way. A slot for a missing mod says so. Without Mod Menu (minimal, 7 checks): nothing is listed, the saved slot shows "Hotkey Wheel settings (needs Mod Menu)", selecting it opens nothing, and the setting stays saved.

**Blocktone 0.1.39.1** (`BuildprintMenuTest`, `FolderWheelTest`). A slot saved with `key.buildprint_toning.instamine` resolves to Buildprint's Toggle Excavator and is shown under its name; selecting it from the wheel, and from a folder, turns the excavator on and off, and the saved name is not rewritten. Unbind normal key removes and remembers the excavator's key and gives it back. A key remembered for instant-break stays remembered while the slot unbinds, goes to an unbound Toggle Excavator on recovery, and never replaces a key it already has. A slot saved with the removed Instant-break settings opens nothing. The rest of the Buildprint and Blocktone coverage repeats unchanged, including validated closing of Blocktone's spline settings. With Blocktone 0.1.39 the 1.1.0 instant-break checks pass unchanged: its settings open from a wheel and a folder, refuse an invalid value and close with the original opener.

**Vanilla++, Buildprint and Blocktone.** The 1.1.0 coverage repeats with Vanilla++ 1.5.3, Buildprint 0.1.39 and both Blocktone versions: the suite's registered controls and configuration hub, the contextual Tool Pouch radial, BRBR coexistence, wheel-opened menus, child screens and the selection editor closed with the original opener, save, cancel and validation, reserved editor keys, the walking camera and the dedicated-server camera question. Buildprint's default J for its materials list does not collide with the fixtures' wheel keys.

Not covered: Move to… across wheels (it moves within the wheel being edited), every installed mod's settings screen (four were opened), mod icons beyond a screenshot of the picker, the older Buildprint 0.1.16–0.1.19 fallbacks, hardware GPU rendering, a server on a separate machine, and Controlling's other views. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.1.0+26.3 verification (previous release)

**Status: release verified.** The exact release JAR passes every profile with the supported versions of all three integrations: Vanilla++ Quality of Life Suite 1.5.3+26.3, Buildprint 0.1.39+26.3 and Blocktone for Buildprint 0.1.39. The same JAR also passes the whole matrix, count for count, with Buildprint 0.1.38+26.3 and Blocktone 0.1.38. It passes with a dedicated server, standalone Tool Pouch 1.2.0, BRBR 1.11.8, Polymer 0.18.7, Sorted 0.1.41 and Controlling 26.3.4. The 1.0.11 record below is kept for reference.

Release JAR: `hotkey-wheel-1.1.0+26.3.jar`, SHA-256 `9ffff819d3b1e925050ddfeb1230e376c907b0b86cca9a7870a90e6f6dedb899`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0. An independent rebuild from exported commit `7669438` (no build cache, all tasks rerun) reproduces the JAR and the sources JAR byte for byte. Compared with 1.0.11, `ControlsMarker`, `KeyBindsEntryMixin` and `ControllingEntryMixin` are new. `HotkeyWheelClient`, `WheelBindings`, `WheelConfig`, `WheelEditorScreen`, `WheelScreen` and `WheelUi.IconButton` changed, along with the language file, `fabric.mod.json` and the mixin list.

## What changed in 1.1.0

Folders:
- a folder is a slot with a name, an icon and up to 12 slots of its own, three levels deep; ordinary slots inside it have every usual option
- it opens as its own radial, with its path above it and Back in the center; Escape and right click go up one level and close at the top
- Hold: a click opens a folder while the key stays held; a release over a folder opens it and switches to clicks; a release in the center always closes
- the editor adds Add folder, folder names and icons, Open folder, a path back to each level, and a question before removing a folder that holds slots
- unbinding, recovery keys, Safe mode, Restore keys, Tool Pouch and the original-opener closure of Buildprint and Blocktone menus all count slots inside folders

Key Binds marker:
- a small gold wheel left of the key button marks every control an active wheel uses
- its tooltip names each place, such as Wheel 1 › Tools › Bag, and says when Hotkey Wheel removed the key; the text comes from translation keys
- vanilla's key list gets it through a mixin on its row; Controlling's list through Controlling's public `IKeyEntry` interface, with an optional injection that is skipped if the row changes

## Results, 2026-11-10

Every profile used the release JAR and the same fixture sources, on Xvfb with Mesa's software renderer. Inputs came from an isolated copy of the profile's mods with the same hashes as the 1.0.11 record; no run touched the user's launcher profiles or display.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none | wheel 150, key management 88, folders 122 | 360 passed |
| integrated | Buildprint 0.1.39+26.3, Blocktone 0.1.39 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, dedicated-server camera question 48, folders 140 | 724 passed |
| toolpouch | Buildprint, Blocktone + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, Tool Pouch 191, slot toggles 53, folders 140 | 920 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.3+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, Tool Pouch and suite 206, BRBR 27, slot toggles 66, folders 140 | 975 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 975 passed |

Total: 3,954 passing checks. With Buildprint 0.1.38+26.3 and Blocktone 0.1.38 in place of 0.1.39, the same JAR passes the same 3,954 checks in the same reports; those reports are kept in the release folder under `qa/buildprint-0.1.38/`.

| Mod | Version | SHA-256 |
| --- | --- | --- |
| Buildprint (original developer release) | 0.1.39+26.3 | `debca39878adab6c8017b89ead5e1c196b609dfec1e925fc5ac957a09589901f` |
| Blocktone for Buildprint | 0.1.39 | `81f8d793380c340e800c657a418288cc817508c53d2a0c5b87cb09e9e28b8422` |
| Buildprint (second run) | 0.1.38+26.3 | `97f1d94530a42ea9632d848964d591aa94b7af9df526bb637d767b5fae39ecc8` |
| Blocktone for Buildprint (second run) | 0.1.38 | `929478a597b1b4ba1bddc5d73877ebf8ed98462dbd443d64b8d81522d1fed33c` |
| Vanilla++ Quality of Life Suite | 1.5.3+26.3 | `807083d8c7fb232c7616004575f36145562b17b46477c870cf4c5888fe3a2b39` |
| Tool Pouch (standalone profile) | 1.2.0+26.3 | `fcc2f984c910c4002f9936bb5dcd2ee4f6a065b0bfee5d814325c425d0a9a1e1` |
| Better Recipe Book Rebetterered | 1.11.8+26.3 | `f02f61c6b710fc9ae04503dd245bb4283ef323ccfa278408fad58467ecbd9e16` |
| Polymer | 0.18.7+26.3 | `b18b0bb66fc8455fbf43f8a54e226952c630ab0cfee433e6585520c0e591538b` |
| Sorted | 0.1.41+26.3 | `bf378221dd17a81dd6985a3c1fb233ac5c465d5a0a32ae6917ae2d4b649368c1` |

Base set: Minecraft 26.3, Java 25, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3 and its client gametest module 6.0.12. Integrated profiles add Controlling 26.3.4, Searchables 1.0.3, Sorted 0.1.41, Mod Menu 21.0.0 and YACL 3.9.7. Polymer came from `Minecraft/thenathe-mod-suite/libs/installation/`, which is now the runner's default. Each profile's `provenance.json` has every mod hash, and `callback-order.json` records the transformed input order.

**Folders** (`FolderWheelTest`, last in every profile). The fixture checks:
- settings: a 1.0.11 file with slot toggles, the old suite elytra mapping and remembered keys loads and saves unchanged, with no folder fields added; 1.0.8 is covered by the key-management fixture as before; three levels of folders round-trip; a hand-edited fourth level keeps the slot but not its contents; a folder keeps at most 12 slots; a malformed folder and runaway nesting are copied aside as unreadable
- editor: Add folder, rename, icon through the icon picker, controls through the control picker, Unbind normal key on a folder slot, the third-level limit, breadcrumbs back to each level, the remove question with Keep, Escape and Remove folder, Cancel after a removal, and an empty folder removed without a question
- keys: a folder use two levels deep unbinds; Restore keys reaches folders; a use in a folder keeps a key unbound after the top-level use goes; hiding the wheel that holds the folder restores it; Safe mode protects folder slots and disables their option
- Hold: click into a folder and release inside; release over a folder, then click; nested folders; Escape and right click go back; Escape at the top closes; the center click goes back; a release in the center closes with no action; outside the ring cancels; a Hold action in a folder stays down until the key is released; after a release, Hold slots tap; the cycle key and another wheel's key switch to that wheel's top level
- Toggle: click a folder, the opener over the center goes back, the opener over a folder opens it, nesting, right click and Escape go back, Escape at the top closes, and a click activates without leaking into Attack
- controls with no key: Toggle Perspective (polled through clicks) and Player List as a Hold action, unbound in Controls and unbound by Unbind normal key, from the top level and from folders one and two levels deep; Buildprint's menu control the same way with Buildprint installed
- Buildprint and Blocktone from a folder: the menu, the selection editor and Blocktone's instant-break settings open from folder slots and close with the original opener
- Key Binds marker: the tooltip names each place inside folders and says when the wheel removed the key; hidden wheels are not marked; the marker's pixels are read from screenshots beside a used control and absent beside an unused one; the key and Reset buttons keep their positions; hovering shows the tooltip; the conflict stripe and the marker show side by side; Reset still works on a marked row. Controlling replaces the vanilla list whenever Key Binds opens, so the minimal profile checks the vanilla list and the other four check Controlling's, including its search

**Tool Pouch in folders.** `ToolPouchClientTest` opens Contextual Open from inside a folder and chooses a shulker from the item wheel. `ToolPouchToggleTest` toggles a pouch slot from inside a folder, removes its Tool Pouch key with Unbind normal key, and restores it when the folder is removed.

**Downgrade.** `DowngradeTest` loads a 1.1.0 settings file with folders into the published 1.0.11 JAR (11 checks): no error and no unreadable copy, the file on disk unchanged, the folder shown as an unassigned slot that does nothing, other slots working, and no key changed. A Save in 1.0.11 keeps the folder's slot but drops the slots inside it, and gives back keys that only folder slots had removed. See `qa/regressions/1.1.0-downgrade-to-1.0.11/`.

**Vanilla++, Buildprint and Blocktone.** The 1.0.11 coverage repeats unchanged with Vanilla++ 1.5.3 and both Buildprint/Blocktone pairs: the suite's registered controls and configuration hub, the contextual Tool Pouch radial, BRBR coexistence, wheel-opened menus, child screens and the selection editor closed with the original opener, save, cancel and validation, reserved editor keys, the walking camera and the dedicated-server camera question.

Not covered: the older Buildprint 0.1.16–0.1.19 fallbacks, hardware GPU rendering, a server on a separate machine, and Controlling's sort orders and its Show Unbound, Show Conflicts and Toggle Free views; only its default list and search were checked. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.0.11+26.3 verification (previous release)

**Status: release verified.** The exact release JAR passes every profile with the supported versions of all three integrations: Vanilla++ Quality of Life Suite 1.5.2+26.3, Buildprint 0.1.38+26.3 and Blocktone for Buildprint 0.1.38. It also passes with a dedicated server, standalone Tool Pouch 1.2.0, BRBR 1.11.8, Polymer 0.18.7 and Sorted 0.1.41. The 1.0.10 record below is kept for reference.

Release JAR: `hotkey-wheel-1.0.11+26.3.jar`, SHA-256 `02ea7a0b77bbf723a348baa42ebbdce2e4f4e394da606cb65cd72a2d0388d28b`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0. An independent rebuild from exported commit `5116d07` (no build cache, all tasks rerun) reproduces the JAR and the sources JAR byte for byte. Compared with 1.0.10, the changed classes are `ControlPickerScreen`, `HotkeyWheelClient`, `WheelBindings`, `WheelEditorScreen` and `WheelScreen`, plus `fabric.mod.json`; `ToolPouchToggles` is new.

## What changed in 1.0.11

Tool Pouch 1.2.0 slot toggles are wheel actions:
- the control picker lists **Toggle pouch Elytra** and each filled or key-bound slot of the active pouch, with its item, on/off state and Tool Pouch key
- selecting one uses Tool Pouch's own slot toggle and `C2SToggleSlotPayload`
- **Unbind normal key** removes and remembers a single slot's Tool Pouch key, and restoring puts it back

Vanilla++ 1.5.2 removes its `key.toolpouch.toggle_elytra` control. Wheel slots saved with it:
- keep their saved string and now toggle the pouch elytra slots
- if the wheel had removed that control's key, it returns as the Tool Pouch toggle key of free elytra slots when the option is turned off, the slot is removed or keys are restored
- an existing key is never replaced; without a free elytra slot, the key stays remembered

## Results, 2026-11-08

Every profile used the release JAR and the same fixture sources, on Xvfb with Mesa's software renderer. None of them touched the user's profile or display.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none | wheel 150, key management 88 | 238 passed |
| integrated | Buildprint 0.1.38+26.3, Blocktone 0.1.38 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, dedicated-server camera question 48 | 584 passed |
| toolpouch | Buildprint, Blocktone + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, Tool Pouch 180, slot toggles 47 | 763 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.2+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, Tool Pouch and suite 195, BRBR 27, slot toggles 60 | 818 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 818 passed |

Total: 3,221 passing checks.

| Mod | Version | SHA-256 |
| --- | --- | --- |
| Buildprint (original developer release) | 0.1.38+26.3 | `97f1d94530a42ea9632d848964d591aa94b7af9df526bb637d767b5fae39ecc8` |
| Blocktone for Buildprint | 0.1.38 | `929478a597b1b4ba1bddc5d73877ebf8ed98462dbd443d64b8d81522d1fed33c` |
| Vanilla++ Quality of Life Suite | 1.5.2+26.3 | `490cd993ee52d8bdaa868554c257d73dc9989b3470f4b0a583c979332b162d65` |
| Tool Pouch (standalone profile) | 1.2.0+26.3 | `fcc2f984c910c4002f9936bb5dcd2ee4f6a065b0bfee5d814325c425d0a9a1e1` |
| Better Recipe Book Rebetterered | 1.11.8+26.3 | `f02f61c6b710fc9ae04503dd245bb4283ef323ccfa278408fad58467ecbd9e16` |
| Polymer | 0.18.7+26.3 | `b18b0bb66fc8455fbf43f8a54e226952c630ab0cfee433e6585520c0e591538b` |
| Sorted | 0.1.41+26.3 | `bf378221dd17a81dd6985a3c1fb233ac5c465d5a0a32ae6917ae2d4b649368c1` |

Base set: Minecraft 26.3, Java 25, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3 and its client gametest module 6.0.12. Integrated profiles add Controlling 26.3.4, Searchables 1.0.3, Sorted 0.1.41, Mod Menu 21.0.0 and YACL 3.9.7. Each profile's `provenance.json` has every mod hash, and `callback-order.json` records the transformed input order.

**Slot toggles** (`ToolPouchToggleTest`, natively and with Polymer). The fixture checks:
- the picker lists, labels and searches toggles
- slot and elytra toggles change the server's `toolpouch:disabled_slots`, and Tool Pouch stops finding a glider while the elytra slot is off
- Tool Pouch's own toggle key keeps working outside the wheel, and a wheel key on the same physical key takes precedence
- Unbind normal key removes, remembers and restores the slot's Tool Pouch key
- with Vanilla++ 1.5.2 the old elytra mapping is absent (`suite_elytra_mapping: false`), the saved slot keeps its string and toggles the pouch elytra, and a remembered key moves to the free elytra slot without replacing an existing key
- the Pouch Magnet, Pouch Collector and MapStitch atlas slots, toggled from the wheel, switch the suite's own `PickupUpgrades.hasMagnet`/`hasCollector` and `AtlasBridge.atlases` off and on

**Vanilla++.** The suite profiles also cover:
- the suite's registered controls and shared configuration hub with Tool Pouch settings navigation
- the contextual Tool Pouch radial with disabled slots
- BRBR coexistence
- every wheel, key-management, Buildprint/Blocktone and Mouse 4 scenario with the suite installed

**Buildprint and Blocktone.** Every Buildprint profile covers:
- wheel-opened menus, child screens and the selection editor, closed with the original opener
- save, cancel and validation, and native-opened menus left independent
- reserved editor keys and the walking camera
- the Blocktone scenarios, plus the six dedicated-server camera-question scenarios in the integrated profile

**Older Tool Pouch.** A supplementary run with Vanilla++ 1.4.5 (Tool Pouch 1.1.10) on the release JAR passes 185 Tool Pouch checks. No slot toggles are offered, and a saved toggle stays, labelled as needing Tool Pouch 1.2; see `qa/regressions/1.0.11-toolpouch-1.1.10-degrade/`.

Not covered: the older Buildprint 0.1.16–0.1.19 fallbacks, hardware GPU rendering, a server on a separate machine, and Vanilla++'s own carry-over of keys from `options.txt`, which belongs to the suite's QA. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.0.10+26.3 verification (previous release)

**Status: release verified.** The exact release JAR passes every profile with the supported versions of all three integrations: Vanilla++ Quality of Life Suite 1.5.1+26.3, Buildprint 0.1.38+26.3 and Blocktone for Buildprint 0.1.38. It also passes with a dedicated server, standalone Tool Pouch 1.2.0, BRBR 1.11.8 and Polymer 0.18.7. 1.0.9 was packaged locally but never published; its folder and records are kept as they were.

Release JAR: `hotkey-wheel-1.0.10+26.3.jar`, SHA-256 `88639ec136fac83078680635acc64cf3969d6f1287593ec3d0eda0809747d4c0`. Built with Microsoft OpenJDK 25.0.4.1, Fabric Loom 1.17.20 and Gradle 9.6.0. An independent rebuild from exported commit `1989cbf` (no build cache, all tasks rerun) reproduces the JAR and the sources JAR byte for byte. Compared with 1.0.9, only `BuildprintApiIntegration`, `BuildprintEditorReturn` (with their nested classes) and `fabric.mod.json` changed.

## What changed in 1.0.10

The first time the Buildprint editor opens on a multiplayer server, Buildprint 0.1.38 asks whether to use freecam or the player's own camera. 1.0.9 dropped the wheel's claim when `open()` returned false for that question, so the editor started from the answer could not be closed with the wheel opener. 1.0.10 keeps the claim while that exact question is shown. The original opener also closes the question itself, and Escape still cancels it. Editors opened with Buildprint's own key are never claimed, and singleplayer, which never asks, behaves as before.

## Results, 2026-11-08

Every profile used the release JAR and the same fixture sources, on Xvfb with Mesa's software renderer. None of them touched the user's profile or display.

| Profile | Inputs beyond the base set | Reports | Checks |
| --- | --- | --- | --- |
| minimal | none | wheel 150, key management 88 | 238 passed |
| integrated | Buildprint 0.1.38+26.3, Blocktone 0.1.38 | wheel 154, key management 88, Buildprint/Blocktone menus 227, Mouse 4 67, dedicated-server camera question 48 | 584 passed |
| toolpouch | integrated + standalone Tool Pouch 1.2.0+26.3, Fzzy Config 0.7.7+fix3 | wheel, key management, Buildprint/Blocktone, Mouse 4, Tool Pouch 179 | 715 passed |
| suite | Buildprint, Blocktone + Vanilla++ 1.5.1+26.3 (bundles Tool Pouch 1.2.0), BRBR 1.11.8+26.3 | wheel 154, key management 88, Buildprint/Blocktone 227, Mouse 4 67, Tool Pouch and suite 194, BRBR 27 | 757 passed |
| suite-polymer | suite + Polymer 0.18.7+26.3 | same as suite | 757 passed |

Total: 3,051 passing checks.

**Dedicated server.** `ServerCameraChoiceTest` starts Minecraft 26.3's dedicated server in the test JVM through the Fabric client gametest API (offline mode, isolated world, `eula=true` in the QA game folder), then joins it as a multiplayer client. Buildprint asks its camera question there. The fixture covers six scenarios:
1. first wheel opening, answered with free camera, closed with the wheel opener
2. second wheel opening with no question, closed with the opener
3. question cancelled with Escape, then a native opening that the wheel does not claim
4. question closed with the original opener, no editor, no leftover key state
5. first opening answered with the walking camera, closed with the opener
6. a native opening on an answered server, not claimed

Unpublished 1.0.9 fails scenario 1; see `qa/regressions/1.0.9-server-camera-question/`. Singleplayer behavior is covered unchanged by the existing Buildprint fixture.

Exact inputs, SHA-256:

| Mod | Version | SHA-256 |
| --- | --- | --- |
| Buildprint (original developer release) | 0.1.38+26.3 | `97f1d94530a42ea9632d848964d591aa94b7af9df526bb637d767b5fae39ecc8` |
| Blocktone for Buildprint | 0.1.38 | `929478a597b1b4ba1bddc5d73877ebf8ed98462dbd443d64b8d81522d1fed33c` |
| Vanilla++ Quality of Life Suite | 1.5.1+26.3 | `00aa245b80aa62cdca2cee5a7a3cbdf30ec0c7e0df37b71cea8a146ba9f8328c` |
| Tool Pouch (standalone profile) | 1.2.0+26.3 | `fcc2f984c910c4002f9936bb5dcd2ee4f6a065b0bfee5d814325c425d0a9a1e1` |
| Better Recipe Book Rebetterered | 1.11.8+26.3 | `f02f61c6b710fc9ae04503dd245bb4283ef323ccfa278408fad58467ecbd9e16` |
| Polymer | 0.18.7+26.3 | `b18b0bb66fc8455fbf43f8a54e226952c630ab0cfee433e6585520c0e591538b` |
| Sorted | 0.1.41+26.3 | `bf378221dd17a81dd6985a3c1fb233ac5c465d5a0a32ae6917ae2d4b649368c1` |

**Vanilla++.** The suite profiles cover:
- the suite's registered controls, including the unbound settings binding opened from a wheel
- the shared configuration hub and its Tool Pouch settings navigation, with saved wheel settings unchanged
- the contextual Tool Pouch radial with the bundled Tool Pouch 1.2.0, including disabled slots
- BRBR pin and settings coexistence
- every wheel, key-management, Buildprint/Blocktone and Mouse 4 scenario with the suite installed, natively and with Polymer

**Sorted.** Sorted 0.1.41 is loaded in every Buildprint profile, including both suite profiles with 1.5.1's Sorted integration. Buildprint 0.1.38's settings screen opens and closes normally with it. Base set: Minecraft 26.3, Java 25, Fabric Loader 0.19.5, Fabric API 0.165.2+26.3 and its client gametest module 6.0.12. Integrated profiles add Controlling 26.3.4, Searchables 1.0.3, Sorted 0.1.41, Mod Menu 21.0.0 and YACL 3.9.7. Each profile's `provenance.json` has every mod hash, and `callback-order.json` records the transformed input order.

Not covered: the older Buildprint 0.1.16–0.1.19 fallbacks and hardware GPU rendering. The dedicated server runs in the test JVM, not as a separate machine. Earlier 1.0.9 runs are not counted as evidence for 1.0.10; 1.0.9's own records are in its release folder. Hotkey Wheel is an original client mod with no ported counterpart.

# Hotkey Wheel 1.0.8+26.3 verification (previous release)

The focused native Mouse Button 4 regression passes **67 checks across seven owned-editor scenarios**, with exit status 0. The fresh release matrix passes **2,188 checks** against the exact final JAR. Version 1.0.8 sets the existing mouse injector's order to 900 while retaining ordinary mixin priority; transformed-bytecode inspection confirms that it runs before Buildprint's grabbed editor callbacks. A priority-only candidate failed and remains separately identified. No additional editor API bridge or menu-to-editor ownership transfer was added.

Exact final JAR SHA-256: `ed47efefe6f06e7940a5250974b022228a2b61b441ca704571f9a44d3134d4ca`. An independent, cache-disabled Java 25 build from exported source reproduced this JAR and its source JAR byte for byte. The release folder `Builds/Minecraft/Hotkey Wheel/Main Plugin/1.0.8+26.3/` keeps the full 1.0.8 verification record, including its 0.1.19 Buildprint, Blocktone 0.1.24, Vanilla++ 1.4.4 and Polymer inputs.
