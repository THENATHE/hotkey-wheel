# Changes

## 1.5.0+26.4

- **Carried containers:** a new wheel action under **Hotkey Wheel actions**, for servers running Vanilla+ Features. It opens a wheel of what you carry: your ender chest first, if you carry one (the one Open ender chest would use: straight in the inventory before one inside a box or bundle), then every shulker box in your inventory and offhand, A to Z and then by slot, drawn and named as in **Shulker boxes in the inventory**. Click the ender chest to open it, or a box to open that box. Like the shulker box wheels its slot is marked », and the control chooser notes "opens a wheel of them". With only an ender chest carried it is a wheel of one entry, as the box wheels are for one box; with nothing carried it says "No ender chest or shulker boxes in the inventory." above the hotbar. It closes when the inventory changes, pages by 12, and is unavailable with the reason on servers without Vanilla+ Features.
- **Ender chest boxes in Carried containers**, a new setting on the **General** tab, off at first. Switched on, Carried containers also lists the shulker boxes inside your ender chest, after the inventory's, while you carry an ender chest. The last list from the server is then kept in memory for the connection, so the wheel opens at once while your inventory is unchanged; the server is asked again every time, and its answer replaces the wheel's entries if anything differs. A box clicked before that answer opens only if the answer still lists it unchanged in the same place, so a box that moved or was taken out of the ender chest elsewhere never opens, nor does another one in its place. Nothing about the ender chest is written to disk, the list is dropped when you leave the server or switch the setting off, and it is saved in the settings file only while on.
- Built from the list Vanilla+ Features already sends, so the container messages are unchanged (protocol 1) and it works with every Vanilla+ Features release that speaks it. Open ender chest and the three shulker box wheels are unchanged, and settings saved by 1.4.0 and earlier load and save back byte for byte; the new action is only stored in a slot you assign it to.
- Hotkey Wheel now has unit tests (`gradlew test`, part of `build`): the Carried containers list, its remembered copy, and settings files written by 1.3.0 and 1.4.0.
- Verified in a game on Vulkan in the light lane: on its own, with Buildprint 0.2.0+26.4 and Sorted 0.2.0+26.4, against a dedicated server running Vanilla+ Features 1.3.0+26.4 with and without Vanilla+ Features on the client, and on a server without it; 23 unit tests and 5,486 checks in the game pass. See [QA.md](QA.md).
- **Known faults:** a long Description is cut off at the bottom of its box at GUI scale 3 in a 1280×800 window, as in 1.4.0. In windows narrower than about 850 pixels at GUI scale 2 the new setting's button label is shortened with an ellipsis, like the other long labels; the Description box shows it in full. The QA packager (`qa/package_release.py`) still expects the 26.3 matrix, so this release was filed without it.
- **Not tested:** servers with opening shulker boxes or ender chests switched off, the five-second timeout closing a remembered wheel, more than twelve entries in Carried containers, Vanilla+ Features releases other than 1.3.0+26.4, singleplayer, the dedicated-server camera question with Buildprint (it needs more memory than the light lane allows), Mod Menu, Controlling, Tool Pouch and Polymer (no 26.4 release), OpenGL, Sodium, Windows and macOS.
## 1.4.0+26.4

- **Minecraft 26.4.** Hotkey Wheel now runs on Minecraft 26.4 with Fabric Loader 0.20.1 or newer and Fabric API 0.169.2+26.4 or newer, and no longer on 26.3; 1.3.0 stays the release for 26.3. Everything 1.3.0 does works as before: the three wheels and their folders, the editor in both looks, the control chooser and icon picker, the Key Binds marker, the elytra flight switch, Mod settings slots, the Buildprint menus closed with the original opener, and the shulker box and ender chest wheels on servers running Vanilla+ Features.
- Settings and keys saved by 1.3.0 and earlier on 26.3 load on 26.4 and save back byte for byte. Slots whose mod is not installed on 26.4 keep their setting and show as unavailable, as before.
- Mod icons in the icon picker are uploaded through 26.4's new texture system and still freed when no screen or saved slot needs them.
- Fabric API 0.167 added a Mod Protocol API module with an icon of its own; the icon picker still lists Fabric API once.
- Works with Buildprint 0.2.0+26.4 and with Vanilla+ Features 1.3.0+26.4 on the server, on the client, or both. The container messages are unchanged (protocol 1).
- Verified in a game on Vulkan: on its own, with Buildprint 0.2.0+26.4 and Sorted 0.2.0+26.4, against a dedicated server running Vanilla+ Features 1.3.0+26.4 with and without Vanilla+ Features on the client, and on a server without either mod. The upgrade checks loaded settings from 1.0.11, 1.1.1, 1.2.1 and the released 1.3.0 jar, and a launcher profile last saved by 1.2.1. See [QA.md](QA.md).
- **Known faults:** a long Description is cut off at the bottom of its box at GUI scale 3 in a 1280×800 window. 1.3.0 does the same. The QA packager (`qa/package_release.py`) still expects the 26.3 matrix with Vanilla++, Blocktone and Polymer, so this release was filed without it.
- **Not tested:** Mod Menu, Controlling, Tool Pouch and Polymer, which have no 26.4 release yet; their integrations stay in the code and switch on when they update. Vanilla++ is retired and Blocktone for Buildprint is not being ported, so neither is checked any more. The OpenGL backend, Sodium, macOS and Windows were not run.

## 1.3.0+26.3

- **Shulker box wheels:** **Open shulker box…** is now **Shulker boxes**, a wheel of shulker boxes only; ender chests are no longer listed in it. Two new actions, **Shulker boxes in the inventory** (hotbar, inventory and offhand) and **Shulker boxes in the ender chest**, list only the boxes in that place. The ender chest's boxes are only listed while you carry an ender chest, and the ender chest's wheel is unavailable when the server has switched nested opening off. Slots saved by 1.2 with Open shulker box… keep their setting and open the new Shulker boxes wheel.
- Boxes are sorted A to Z by name, without regard to case, and boxes with the same name by slot in the order the inventory screen shows them: the three inventory rows, the hotbar, the offhand, then the ender chest's rows. The hovered box is named by its place, such as **Inventory row 2, slot 4**, **Hotbar slot 3**, **Offhand** or **Ender chest row 1, slot 9**.
- With nothing to list, each wheel says so above the hotbar: "No shulker boxes within reach.", "…in the inventory." or "…in the ender chest.". When no ender chest is carried, the first and last add "Carry an ender chest to reach the boxes inside it."
- The three shulker box actions are marked » in the wheel like folders, and their hovered name ends in », since each opens a wheel of its own. The control chooser notes "opens a wheel of them".
- **Open ender chest** stays a plain button and now opens your ender chest through the one with the shortest path: one carried straight in the inventory wins over one inside a shulker box or bundle.
- The box wheel's check for a changed inventory no longer copies the whole inventory every tick; it only compares a slot whose stack has been replaced.
- Works with every Vanilla+ Features release of protocol 1. Vanilla+ Features 1.1.1 sends each listed box without its contents, which makes the list much smaller; 1.1.0 and earlier, which send them, work as before.
- Verified in a game across the full matrix with Vanilla++ 1.5.3, Buildprint 0.1.41 and Blocktone for Buildprint 0.1.41, each with a restart, and against dedicated servers running Vanilla+ Features 1.1.1 and 1.1.0. See [QA.md](QA.md).

## 1.2.1+26.3

- Fix: with Vanilla+ Features installed on the client as well, Hotkey Wheel took the three messages both mods listen for, so Vanilla+ Features' own client never heard the server. Its tooltip hint, opening from the creative inventory and its refusal messages stopped working. Hotkey Wheel now starts listening once every mod has started and passes each message on to the receiver already there, so both mods hear the server. Its request numbers also start far above the ones Vanilla+ Features' client uses on the same connection, so neither mod takes the other's answer for its own.
- Fix: the remove-folder question ran past the right edge of its panel when the folder had a long name, at GUI scale 2 and 3. The title now wraps like the message.
- Fix: on light panels (House light, and the Minecraft look) the page counter and the "No matching…" line in the control chooser and the icon picker, and in House light the text typed into text fields, were drawn with a dark drop shadow that smeared them. They now follow the look's rule: no shadow on light panels.
- 1.2.1 is the first 1.2 release tested in a game. See [QA.md](QA.md).

## 1.2.0+26.3

- **House look:** the editor, the control chooser, the icon picker, **Move to…** and the remove-folder question are rebuilt in a new look, **House**: flat bevelled panels in dark or light with an accent colour of your choice. The footer's **Look: House** button switches to a **Minecraft** look drawn from the game's own buttons and panels. The look is saved in Hotkey Wheel's settings as soon as it changes. The editor's tabs move to a column on the left, with a **Description** box under them for the setting under the pointer. The radial menus keep their own design.
- **Elytra flight switch:** a wheel action, a key (**Hotkey Wheel: Toggle elytra flight**, unbound) and `/hotkeywheel elytra [on|off]` stop you from starting a glide. It works on any server, since it only stops the client from asking to glide, and covers anything with the `glider` component: elytras, Vanilla+ Features' armored chestplates, Armored Elytra's items and gliders other mods provide. The state shows above the hotbar and is saved. It is not offered with Vanilla++, which has its own pouch elytra toggle.
- **Open ender chest** and **Open shulker box…** wheel actions for servers running Vanilla+ Features (protocol version 1). The second opens an item radial of every shulker box and ender chest within reach, including those the server finds inside the ender chest, bundles and shulker boxes. Without Vanilla+ Features on the server the actions show as unavailable with the reason, and their slots are kept. Hotkey Wheel sends nothing before the server's hello, one request at a time, at most four a second, and closes the radial when the inventory or ender chest changes.
- **Missing mods:** every optional integration was audited. A Tool Pouch whose methods have changed now switches the Tool Pouch integration off with one log line instead of failing, and the Tool Pouch widget mixin no longer requires its target. Buildprint's camera question is recognised by its dialog's class name and title key ending.
- The control chooser has a **Hotkey Wheel actions** folder.
- Settings from 1.0.x and 1.1.x load and save unchanged. The new settings (look, light mode, accent, elytra flight off) are left out of the file at their defaults.
- 1.2.0 was compiled and its integrations with Buildprint 0.1.39, Blocktone 0.1.39.1, Sorted 0.1.42 and 0.1.44, Vanilla++ 1.5.3 and the Vanilla+ Features protocol were reviewed by reading their code and APIs. At the user's request no game client or server was run for this release. See [QA.md](QA.md).

## 1.1.3+26.3

- The hint under the wheel, its folders and the Tool Pouch item radial ("Release to select · …") now sits with the hovered name and the key line, just under the radial, instead of over the hotbar at the bottom of the screen. All three lines stay above the hearts and hotbar at every GUI scale and window size; on short screens the radial moves up, and if needed shrinks, to make room, and on narrow screens the hint wraps.
- `fabric.mod.json` describes the new icon choices.
- Verified again across all five profiles with Vanilla++ 1.5.3, Buildprint 0.1.39 and Blocktone 0.1.39.1, each with a restart, which also covers 1.1.2's features in the profiles 1.1.2 skipped. See [QA.md](QA.md).

## 1.1.2+26.3

- **Icons:** the icon picker adds 39 icons of Hotkey Wheel's own, such as a cog, check mark, X, bulleted and numbered lists, arrows, a lock and a map pin, and the icon of every installed mod that has one. With no search, Hotkey Wheel's icons come first, then mods' icons, then blocks and items. A search looks through all three, best matches first: an exact name or alias, then names starting with the search, then words starting with it. Each of Hotkey Wheel's icons has aliases, so **settings** and **gear** find the cog. Slots and folders save them in the usual icon field as `hotkey_wheel:icon/<name>` or `hotkey_wheel:mod/<modid>`. A slot whose mod has been removed keeps its setting and shows a puzzle piece.
- Mod icons are read from each mod's `fabric.mod.json`, fitted into a 64-pixel square texture once, and released when the picker closes unless a wheel uses them. Missing, unreadable, non-PNG and oversized icons show the puzzle piece instead.
- **Settings from an open wheel:** a new key, **U** by default, opens the editor on the wheel and folder that are open. It only acts while a wheel is open. Its key is shown under the wheel next to the cycle key.
- **Control chooser folders:** controls are sorted into **Minecraft controls**, **Mod settings**, a folder for each mod that adds controls, and **Other controls**. Tool Pouch's slot toggles are in Tool Pouch's folder. A search still covers every folder and names each match's folder. A general setting puts every mod's controls in one **Mod controls** folder instead.
- **Editor:** a **General** tab holds the settings all wheels share: active wheels, the cycle, configure and settings keys, Safe mode, Restore keys, the control chooser and the integrations. Each wheel's tab starts with that wheel's own settings (name, opening key, Open mode and Outside wheel), followed by its slots. Save and Cancel work as before.
- Settings from 1.0.x and 1.1.x load and save unchanged. The new control chooser setting is only written when it is on.
- Fix: at large GUI scales, such as 3 at 1280×800 or 4 at 1080p, the name of the hovered slot and the key line under the wheel drew over the hearts and hotbar. On screens that short the wheel and the Tool Pouch item radial are now slightly smaller and higher, so the text ends above the hearts; wherever it already fitted, the radials are placed exactly as before.
- Fix: the **Move to…** subtitle ran off both edges of the screen at GUI scale 3 and said "goes" for a folder and its slots. It now wraps to fit and says "go".
- At the user's request, 1.1.2 was smoke-tested and targeted-tested in the minimal and Vanilla++ suite profiles, not put through the full five-profile matrix. See [QA.md](QA.md).

## 1.1.1+26.3

- **Move to…** in the editor moves the selected slot, or a folder with everything in it, into a folder, up to the level above, or into another folder of the same wheel. A small picker shows the wheel and its folders as a tree with their slot counts. Full levels, places too deep for the three-level limit, and a folder's own insides are greyed out and say why. The slot keeps all its settings and Hotkey Wheel's remembered keys; as with every edit, nothing changes until Save.
- **Mod settings** in the control picker: a slot can open any installed mod's settings screen, the one Mod Menu opens, with no key needed. The searchable group lists each mod that has a settings screen, with its icon. Slots save the action as `modmenu:config/<modid>`. The screen returns to the game when it closes, and the original wheel opener closes it, like the Buildprint menus, through the screen's own save and cancel. Without Mod Menu the slots stay saved and show as needing Mod Menu.
- The option for that is now called **Wheel key closes menus it opened**; its saved setting is unchanged.
- Blocktone for Buildprint 0.1.39.1 replaced instant-break with Buildprint's excavator. Wheel slots saved with **Toggle instant-break** keep their saved setting and act as Buildprint's **Toggle Excavator** once Blocktone no longer registers the old control. Unbind normal key then applies to the excavator's key; a key Hotkey Wheel had removed from instant-break is given to Toggle Excavator on recovery, never over a key it already has. Blocktone 0.1.39 and 0.1.38 keep working as before, including their instant-break settings.
- QA adds `MoveSlotTest` and `ModSettingsTest` to every profile and checks the instant-break slots with the new Blocktone and the old one. See [QA.md](QA.md).

## 1.1.0+26.3

- Folders: a slot can be a named folder with its own icon and up to 12 slots, each with the usual control, icon, label, Tap / Hold and Unbind normal key. Folders can hold folders, three levels deep.
- A folder opens as its own radial with the same look. The path is shown above it, and its center is **Back**. Escape and right click go up one level and close the wheel at the top. In Hold mode, click a folder and release inside it, or release over a folder to keep it open and then click, as in the Tool Pouch item radial.
- The editor adds **Add folder**, folder names and icons, **Open folder**, and a path back to each level. Removing a folder that holds slots asks first.
- Unbind normal key, Safe mode, **Restore keys unbound by Hotkey Wheel**, Tool Pouch, and the Buildprint and Blocktone menus closed with the original opener all work for slots inside folders. A use inside a folder counts when deciding whether to restore a key.
- **Options → Controls → Key Binds** marks each control a wheel uses with a small wheel beside its key button. Its tooltip names each place, such as Wheel 1 › Tools › Pickaxe, and says when Hotkey Wheel removed the key. Controlling's key list shows the same marker.
- Settings from 1.0.x load and save unchanged. 1.0.11 can still load settings with folders; see the README for what a Save there keeps.
- QA adds `FolderWheelTest` to every profile and a downgrade check that loads 1.1.0 settings into the 1.0.11 JAR. Activation of controls with no key at all is now covered for a vanilla control, a Buildprint control and Hold actions, at the top level and in folders. See [QA.md](QA.md).

## 1.0.11+26.3

- Tool Pouch 1.2.0 slot toggles can be chosen as wheel actions. Each shows its item, on/off state and Tool Pouch key. **Toggle pouch Elytra** switches all elytra-like pouch slots. Toggles use Tool Pouch's own slot toggle and server message.
- **Unbind normal key** also works for single-slot toggles: Save removes and remembers the slot's Tool Pouch key, and restoring puts it back.
- Wheel slots saved with Vanilla++'s **Toggle Tool Pouch Elytra** control keep working. Once Vanilla++ 1.5.2 removes that control, they toggle the pouch elytra through Tool Pouch, and the saved setting is unchanged. A key Hotkey Wheel had removed from that control is restored to the pouch's free elytra slots as their Tool Pouch toggle key, never over an existing key; without a free slot it stays remembered.
- With Tool Pouch before 1.2.0, saved slot toggles stay in the wheel and are shown as needing Tool Pouch 1.2.

## 1.0.10+26.3

- Fix: on a multiplayer server where Buildprint first asks whether the editor uses freecam or the player's camera, the editor started from the answer now belongs to the wheel that opened it, so the original opener closes it. Pressing the opener while the question is shown closes the question. Escape still cancels it, and editors opened with Buildprint's own key stay independent.
- QA joins a real dedicated 26.3 server, started in the test JVM, where the question appears.
- Verified with Vanilla++ 1.5.1+26.3, Buildprint 0.1.38+26.3, Blocktone for Buildprint 0.1.38, standalone Tool Pouch 1.2.0, BRBR 1.11.8 and Polymer 0.18.7: 3,051 checks across five profiles. See [QA.md](QA.md).

## 1.0.9+26.3

Packaged locally but never published; 1.0.10 includes all of its changes.

- Built against Buildprint 0.1.38+26.3, Tool Pouch 1.2.0+26.3 and Fabric API 0.165.2+26.3. The requirements stay at Fabric API 0.161.0 or newer, Tool Pouch 1.1.10 or newer, and any Buildprint with the existing fallbacks.
- Fix: a wheel bound to a key that Buildprint 0.1.38 reserves in the editor, such as C or E, now closes the editor it opened. Buildprint's own shortcuts are unchanged in editors the wheel did not open.
- Fix: an unreadable `hotkey-wheel.json` is copied to `hotkey-wheel.json.unreadable` before a later Save can replace it.
- Tool Pouch 1.2.0 disabled slots are left out of the item radial, as in Tool Pouch's own menu, and choosing an item still opens the right shulker box.
- Buildprint's walking-camera editor works with the original-opener closure.
- The build pins Modrinth version IDs. The version number alone resolved to the NeoForge Tool Pouch file.
- The radial looks up icons and controls once per wheel instead of every frame.
- Verified with Vanilla++ 1.5.0+26.3, Buildprint 0.1.38+26.3, Blocktone for Buildprint 0.1.38, standalone Tool Pouch 1.2.0, BRBR 1.11.8 and Polymer 0.18.7: 3,003 checks across five profiles. See [QA.md](QA.md).
- QA runs on a virtual display, adds a standalone Tool Pouch profile and checks that 1.0.8 settings load and save without loss. See [AUDIT-2026-11-08.md](AUDIT-2026-11-08.md).

## 1.0.8+26.3

- Use explicit mouse injector order 900 for the existing wheel ownership handler, ahead of default-order editor mouse injectors. The focused native `key.mouse.4` regression passes without changing editor ownership or public API behavior; the complete fresh release matrix passes 2,188 checks.
- Add native side-mouse press/release regression coverage and repeat the complete minimal, Buildprint, and four-mod native/Polymer acceptance matrix against the exact final JAR.
- Include every freshly captured acceptance screenshot in the release evidence. Keep the original 1.0.7 release and its reviewed source/evidence separate.

## 1.0.7+26.3

Adopted Buildprint 0.1.19's public editor open/close and registered-screen ownership APIs. The separately dated review added all-four integration checks and the full documented API audit while preserving the original production JAR and tag.
