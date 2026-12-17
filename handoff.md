# COLDSTEEL's Sprite Studio: Handoff Notes

This file is for whoever (human or agent) continues work on Sprite Studio. It covers:

1. How the codebase works.
2. How to build, run and test it from the command line.
3. Gotchas, especially in the STEEL Core library.
4. Everything fixed so far.
5. Bugs that are still open.
6. The plan for the next two features: translucency blending (**done**, Steps 1–2) and the unified Select Area brush (**done**, Steps 3–4; visual testing closed, complete, 2026-10-30).
7. Artboard Break Apart, which cuts a sprite sheet into artboards (**done**; visual testing closed, complete, 2026-10-30).
8. Text: rasterized text in artboards and floating text notes (**done**; visual testing closed, complete, 2026-10-30).
9. Python scripting: the scripting API contract, cleaned up on 2026-12-04 (four script types, `scriptApiVersion`, errors reported instead of crashing). **The owner's testing is pending.**
10. STEEL's Sprites JS, the JavaScript `.ctsa` player in `STEELs-Sprites-JS/`.
11. Testing status as of 2026-10-22: what the owner still has to check by hand, open decisions, and candidates for next work.
12. Changes from the owner's first hands-on session (later on 2026-10-22): zoom toward the cursor, outline fixes, the Nuklear scroll workaround, per-group break apart animations, and artboard reflect/rotate.
13. The animation panel overhaul and the later editor changes (2026-10-23 to 2026-10-24).
14. Time and space complexity of each code change (the owner asked for this on 2026-10-24).
15. Shapes and lines drawn into layer pixels, the Curve line and the inspector list (2026-10-26). It sits before §14 so the complexity list stays last.
16. The palette as a texture: the palette editor, subregions, variant palettes, the painter's palette and the CTSP3 format (2026-10-27). Also before §14.
17. NVQ in Sprite Studio: typed nonvisual data, tags, origins, `.nvq` export, and the previews of NVQ queries (2026-10-27). Also before §14.
18. **Start here:** status at the end of 2026-10-27. It covers what the owner has tested, the questions they asked, the STEEL Core memory work, the open issues, the environment, and how to verify. Also before §14.
19. Artboard layout overhaul (2026-10-31). Also before §14.
20. Tile sets and live tile placement (2026-11-01): the `cs.csss.tileset` library-ready package, the Tile Sets panel, and placements as live references. Superseded by §21. Also before §14.
21. Sprite Studio on STEEL's Tiles (2026-11-08): the Tile Set Editor (permanent tile IDs, the size rule, Break Apart groups, terrains, `.ctst` export), loading sets into the project, and Level Tiles, which builds levels on artboards. Later changes to the terrain editor: thumbnails, the coverage chart, and the "any" trap fix (2026-12-10 to 12-12). The owner's testing is closed, complete (2026-12-12). Also before §14.
22. Steam Workshop flow (2026-12-10): Steam as the record of your items, callback-driven uploads, checking before upload, the `API 1` tag, the trust prompt for downloaded scripts, and the deployment order for replacing the old items. **The owner's testing is pending.** Also before §14.
23. Resizable panels (2026-12-11): the Animation Panel, Tile Set Editor and Level Tiles share a top edge the user can drag (STEEL's unidirectional resizer); the owner's testing of that is closed, complete. The color panel's right edge can be dragged too; its testing is closed, complete. Also before §14.
24. RHS panel refactor (2026-12-11, in progress): the inspector window got a title bar and a minimize button, and it follows the tree's window up when that is minimized; the owner's testing of that is closed, complete (2026-12-12). Step 2 (2026-12-13): while the Inspector is minimized, the bottom slot's right edge can be dragged into the empty corner. **The owner's testing of step 2 is pending.** Also before §14.
25. 1.0 release review and dead code removal (2026-12-12): a review for dead code, repeated logic and agent-written code ahead of the 1.0 Steam release; 31 unreachable files, the old vector text feature and `Artboard.putColorInImage3` were removed. The other findings wait on the owner. Also before §14.
26. Command line mode (2026-12-13): `SpriteStudioCLI.bat` runs Sprite Studio without its window, driven by single-dash switches on the command line or piped in from a batch file, so scripts and AI agents can process images with Jython scripts. `-find-sprites` and `-dump` (2026-12-14) give agents exact pixel positions as text, and PNG and JPEG imports are no longer upside down. Later the same day: `-verbose` and the full reference, name suggestions, quiet logs, and a grid finder in `-find-sprites`, all from agents' feedback. Implemented, tested by harness, and **owner-tested: all tests closed complete 2026-12-14.** After a tile set agent's report (2026-12-14): `-rename-tile-group` and `-break-apart`'s `-group-name`; **their owner tests (14-18) are pending.** A future agent should start at "Continuing work on the CLI". Also before §14.

**Testing status (2026-12-12):** the owner's testing of everything up to and including §21 (STEEL's Tiles, tests 1–14, closed 2026-12-12) is **closed, complete**, apart from §9. Visual test checklists in the older sections are kept as a record of what was checked. The open testing is §9 (the scripting API cleanup of 2026-12-04), §22 (the Workshop flow, 2026-12-10) §25 (the dead code removal, 2026-12-12) and §26's picker group names (tests 14-18, 2026-12-14; the rest of §26 is closed, complete); each has its checklist at the end of its section. §24's step 1 testing is closed, complete; its step 2 (2026-12-13) is pending.

**Read sections 1–3 before touching code, then §18 and §21.** If the owner reports test results, they will be for §9, §22, §24 step 2, §25 or §26.

---

## 0. Working agreements with the owner

- **Git:** the owner manages git in a separate directory. Don't run git or suggest `git init` or backups. Treat this directory as a feature branch you can change freely.
- **Complexity notes:** for every code change, add its time and space complexity to §14, or "NA" where it doesn't apply.
- **Testing:** done by running the app and checking the result visually. There's no unit test suite. With every change, give the owner concrete visual test steps. Headless harnesses (§2.4) are fine for your own verification.
- **Unfinished code:** some code is intentionally incomplete (`Artboard.putColorInImage3` was one example; it was finished in §6 and removed as a duplicate of `putColorInImage2` in §25). Ask before "fixing" something that may be work in progress.
- **Code style** (match it):
  - tabs;
  - a space before commas in argument lists: `foo(a , b)`;
  - blank lines just inside method bodies and around blocks;
  - javadoc on public members;
  - short `//` comments that explain *why*.
- **Encoding:** 32 source files are **Windows-1252**, not UTF-8. They contain characters like `—` in javadoc. Examples: `SetActiveColorEvent`, `SwitchToVisualLayerEvent`, `ChangeBackgroundCheckerSizeEvent`, `MoveLayerRankEvent`, `CSSSModifyingBrush`, `ByteBufferUtils`, `CollisionUtils`, `FloatReference`.
  - Some edit tools refuse to write these files. Edit them with the byte-safe Python edit below, or ask the owner to convert them. **Don't use `sed -i`:** in this Git Bash it silently rewrote `handoff.md` from CRLF to LF (2026-12-04).
  - To list them: `for f in $(find src -name '*.java'); do iconv -f UTF-8 -t UTF-8 "$f" >/dev/null 2>&1 || echo "$f"; done`
- **Line endings differ by file.** Check before editing and keep what's there (`tr -cd '\r' < f | wc -c` counts CRs).
  - **CRLF:** `Artboard`, `CSSSProject`, `Animation`, `Control`, `ControlChord`, `Hotkey`, `SelectionAreaRender`.
  - **LF:** `Engine` (UTF-8, with `—` in a header comment), every file added in §6–§8, and everything in `STEELs-Sprites-JS/`. *(As of 2026-12-11, `RHSPanel` is LF. As of 2026-11-03, `Editor`, `handoff.md`, `BreakApartLayout`, `BreakApartMenu` and `BreakApartRender` are CRLF; `Place_TileBrush`, `Select_SelectorBrush` and `BreakApartBrushTarget` are LF. Check with the command below.)*
  - `CTSAFile` is CRLF; so are the Python scripts (§9).
  - The Edit tool keeps CRLF.
  - **Byte-safe Python edit** (keeps the encoding and line endings): read and write in binary, match bytes, and give the new text the file's own line ending. Write it to a script file rather than a heredoc (§2.4), and run it with the file's path as its argument:
    ```python
    import sys
    p = sys.argv[1]
    b = open(p , 'rb').read()
    eol = b'\r\n' if b'\r\n' in b else b'\n'
    old = 'exact old text'.encode('cp1252')   # or 'utf-8', matching the file
    new = 'replacement text'.encode('cp1252')
    old , new = (s.replace(b'\r\n' , b'\n').replace(b'\n' , eol) for s in (old , new))
    assert b.count(old) == 1 , b.count(old)
    open(p , 'wb').write(b.replace(old , new))
    ```
    Afterwards, check the endings: on a CRLF file, `tr -cd '\r' < f | wc -c` must equal `wc -l < f`.

---

## 1. Architecture

### 1.1 Top level
- **`cs.csss.engine.Launch.main`** calls `Engine.preinitialize(args)`, then `new Engine()`, `run()`, `shutDown()` and `Engine.finalShutDown()`.
- **Launch arguments:**

  | Argument | Effect |
  |---|---|
  | `-d` | debug mode: an "add debug proj" button in the left panel, plus extra try/catch logging |
  | `-ns` | no Steam |
  | `-mt` | threaded renderer (see §3.1) |

- **`Engine`** (`src/cs/csss/engine/Engine.java`, about 2,300 lines) owns:
  - the `SCDisplay` (window, Nuklear UI, camera, renderer) and NanoVG;
  - the `Editor`, the current `CSSSProject`, user settings, themes and Steam;
  - roughly 30 `start*()` methods that open dialogs.
- **Main loop (`Engine.run`):**
  1. `awaitFrame()`: wait for the previous frame.
  2. `getInputs()`: `glfwWaitEvents` (event-driven); `pollEvents` in realtime mode, which is used while an animation plays.
  3. `controlEvents()`
  4. `editor.update()`
  5. `runProjectFreemove()`
  6. `THE_TEMPORAL.updateAllEvents()`
  7. `renderScene()`
  8. cursor drag
  9. Steam callbacks
  10. `realtimeFrameLockup()`
- **`renderScene` → `enqueueRender`:**
  - `display.nuklear().update()` runs on the main thread. **This is where all UI layout lambdas run.**
  - Then one render task is posted: clear, artboards, brush overlays, NanoVG callbacks, Nuklear render, palette UI, animation preview, swap buffers.
- **`Engine.THE_TEMPORAL`** (`SCConcurrentTemporal`): `onTrue(predicate, code)` runs `code` on the main thread once `predicate` is true. Dialogs use it to act when they close. `onTrue(() -> true, x)` means "next frame, outside the current UI layout pass".
- **`Engine.THE_THREADS`:** a cached thread pool.

### 1.2 Editor, brushes and events
**`Editor.update()`**, once per frame, in order:
1. `findCurrentArtboard`
2. `updateCurrentBrush`: stateful brushes' `update()` runs on the render thread, and the main thread waits for it.
3. `editArtboardOnControls`: `brush.canUse()` then `brush.use()` on the render thread (waited on), which returns a `CSSSEvent` that goes to `eventPush`.
4. `updateEditorControls`: undo/redo, arrow keys move a selection, brush size.
5. `updateSubregionOverlay` and `RHSPanel.updateWindows` (was `updatePaletteEdits`, removed with the floating palette window, §16)
6. `handleEvents`: render events are posted (not waited on); the others run right away.
7. `playAnimation`

**Brush types** (`cs.csss.editor.brush`):
- **`CSSSBrush`:** the base; the static `allBrushes` list builds the left-panel UI automatically.
- **`CSSSModifyingBrush`:** has a radius; pencil, eraser.
- **`CSSSSelectingBrush`:** removed on 2026-12-04 (§9). `Select_AreaBrush` extends `CSSSBrush` and holds the shared `render` preview itself; brush scripts extend `CSSSBrush` or `CSSSModifyingBrush`.
- **`CSSSObjectBrush<T>`:** shapes, lines.
- **UI names** come from class names: `Select_AreaBrush` shows as "Select Area".
- **Brushes forced while something is open:** `Add_FrameBrush` (animation panel), `Place_TileBrush` (tile set panel) and `Select_SelectorBrush` (a Break Apart group with Select By Brush, §7). `setBrushTo` refuses every other brush while one of them applies.

**Events** (`cs.csss.editor.event`):
- **`CSSSEvent(isRenderEvent, isTransientEvent)`** with `_do()` and `undo()`. Transient events aren't undoable.
- **`CSSSMemoryEvent`** owns native memory and is shut down when it falls off the undo or redo stack, according to its `SHUTDOWN_ON_REMOVE_FROM_UNDO`/`_REDO` flags, via a `ShutDownEventEvent`.
- **Constructors capture "before" state.** Most events act on `artboard.activeLayer()` *when they run*, not on the layer active when they were created. This is safe because switching layers is itself an undoable event (`SwitchToVisualLayerEvent`, `SwitchToNonVisualLayerEvent`).

**Undo/redo:**
- `UndoRedoStack` wraps `CSLinkedRingBuffer`. `get()` pops the newest (LIFO), and `put` returns the evicted oldest.
- Capacity is 1024.
- `size()` and `empty()` walk all 1024 slots.
- A new non-transient event **clears the redo stack** (`Editor.clearRedoStack`).
- **Undo granularity:** one undo entry per frame of brush use. There's no stroke grouping yet.

### 1.3 Data model (`cs.csss.project`)
- **`ArtboardPalette`:** a 256×256 GPU texture plus a CPU copy, `paletteMemory`, with 1–4 channels per pixel.
  - Slots (0,0) and (1,0) are the two checkerboard background colors.
  - New colors fill in sequentially from `currentCol`/`currentRow`. *(Superseded by §16: cells are tracked by occupancy, and appends take the lowest free cell the layout allows.)*
  - `putOrGetColors` looks the color up and appends it if it isn't found. When the palette is full it returns the **nearest existing color**; it never overwrites.
  - **Color lookup is a hash index** (`colorSlots`: packed color → lowest used slot holding it). Every write keeps it in sync: sequential `put(ColorPixel)`, direct `put(x , y , color)` on a used slot, and `popRecentColor`. With duplicates it returns the lowest slot, like the old linear scan.
  - **The checker slots (0,0) and (1,0) are never in the index.** A user color equal to a checker color gets its own slot, because export hides the checker by zeroing those slots' alpha. Background lookups must use the slots directly: `Artboard.backgroundColorIndexForPixelIndex` / `getBackgroundColorIndices`. **Never write the background through its color** (for example `writeToIndexTexture(… , getBackgroundColor(…))`): that adds an opaque duplicate that won't hide on export.
  - `popRecentColor` steps back and clears the slot, and undo relies on palette growth behaving like a stack (see §3.4 for the guard). *(Since §16 it pops the newest entry of the append log.)*
  - Only the used portion is saved. *(Since §16: every cell up to the last occupied one, free cells included, plus the occupancy in CTSP3.)*
- **Palettes per project:** one visual palette (shared by all visual layers of all artboards), plus a data palette and a display palette per nonvisual layer type (§17). The four nonvisual palettes indexed by bytes per pixel are gone.
- **`IndexTexture`:** the artboard image, a 2-channel, 1-byte-per-channel texture. Each pixel stores a palette **(x,y) lookup**, and the shader resolves the real color. One byte per coordinate is why the palette is capped at 256×256.
- **Layers:** `Layer`, `VisualLayer`, `NonVisualLayer`.
  - They're CPU-only and are the source of truth.
  - They store `LayerPixel`s (texture x/y plus palette lookup) in an `AtomicLayerDataStore`. (`StaticLayerDataStore` and `DynamicLayerDataStore` were unused and were removed in §25.)
  - **Visual layer rank:** index 0 in `Artboard.visualLayers` is the **top** layer.
  - **Nonvisual layers** are shown only while active and ignore rank. Their values draw over the art, which an underlay texture keeps visible (§17).
  - Layers also own shapes (`ShapeManager`) and lines (`LineManager`).
  - `put` and `remove` do nothing on a locked layer.
- **`Artboard`** (about 3,100 lines): one index texture, a VAO, visual and nonvisual layer lists, and the active layer. The image is the texture; layers are the record.
  - **The compositor is the only thing that decides what the image shows.** Layers store the **unblended** pixels (that's what gets saved); the texture holds the composite.
    - `compositeLookupAt(x , y)` returns the displayed lookup. With a nonvisual layer active it's that layer's pixel or the background. Otherwise it walks the non-hidden visual layers from rank 0 down and blends them with non-premultiplied "over" (`blendOver`) until the result is opaque. Alpha-0 pixels are skipped (they're still stored). Locked layers still contribute. An opaque top pixel, or a single translucent one, returns its own lookup with no palette search; multi-layer blends go into the visual palette via `putOrGetColors`. 1- and 3-channel projects don't blend. The checker is never blended in: a translucent pixel with nothing under it replaces the checker.
    - `compositeLookupAt(x , y , excludedLayer)` is the composite with one layer left out. `hidePixel` uses it, and the Select Area lift (Step 4) should too.
    - `refreshImage(region)`, `refreshImage()` and `refreshLayer(layer)` (the bounding box of a layer's modifications) recompute composites and upload a row at a time.
    - **Rule for new code: update the layer data, then call a refresh.** Don't write composites to the texture by hand. All the existing paths (`putColorInImage*`, `putColorsInImage`, `replace`, `removePixel(s)`, `writeToTextureIfLayersAllow`, `VisualLayer`/`NonVisualLayer` `show`/`hide`, `showAll*VisualLayers`, `MoveLayerRankEvent`, the palette events, `PasteRegionEvent`/`TransformRegionEvent`) already follow it.
  - **Copying between artboards:** lookups can be copied as they are, because palettes belong to the project, not the artboard. `Artboard.copyRegion` (§7) and `deepCopy` both rely on this. Shape and line pixels live in layer data, so call `withdrawAllObjects()` on the source before reading layers and `showAllObjects()` afterwards, as `deepCopy` and `CSSSProject.breakApart` do (§15).
    - `VisualLayer.show`/`hide` set the `hiding` flag **before** refreshing, because the compositor skips hidden layers.
- **Shallow copy ("alias"):** an artboard shared between animations. It **shares** the source's `IndexTexture` and layer lists but has its own VAO and active-layer field.
  - `ArtboardCopier` tracks source → copies.
  - `Artboard.shutDown()` on a shallow copy frees only its VAO.
  - Switch-layer events propagate the active layer to copies and the source.
- **`CSSSProject`:**
  - palettes;
  - layer *prototypes* (layer names shared across all artboards);
  - `allArtboards`, `looseArtboards` (not in any animation), animations and text notes (§8). The unused old vector text was removed in §25.
  - **Layout (`arrangeArtboards`):** loose artboards in a row centered on y = 0, then each animation's row above, sorted by width, with 25-unit gaps.
  - **Names:** artboard names must be **unique** because saved files refer to artboards by name (`uniqueArtboardName`, `nextDefaultArtboardName`).
- **`Animation`:** a `Vector<AnimationFrame>`.
  - A frame's time and update count are **shared reference objects**: a frame using the defaults points at the animation's own default object.
  - Swap type is a supplier (`swapTypeGetter`).
  - `validateIndex` allows `size` (for inserting); `validateExistingIndex` doesn't.
  - **All frames are assumed to be the same size.** `frameWidth()`/`frameHeight()` read frame 0 only, and nothing enforces this.
  - **Creating an animation isn't undoable** through the UI (`Engine.startNewAnimation` calls `createAnimation` directly). `CSSSProject.removeAnimation(animation)` removes any animation, returning its frames to loose; `deleteAnimation()` calls it for the current one. `addAnimation` is public so events can re-add on redo.
- **Save formats:** `CTSPFile` (old) and `CTSP2File` (current; adds shapes and lines, and text notes from version 20261022, §8). Layers are saved unblended.
- **Export formats:** images through `ProjectExporter` and `ExportCallback`, plus `.ctsa` animation files (`CTSAFile`, version 2 since 2026-10-22, §4). Nothing in Sprite Studio reads `.ctsa`; STEEL's Sprites does (§10).

### 1.4 UI
- **Nuklear** through STEEL Core's `SCNuklear`/`SCElements`: `SCUserInterface`, rows, buttons, `attachedLayout(lambda)`.
- **Panels:** `LHSPanel` (brushes, colors, palettes, the painter's palette), `RHSPanel` (project tree and inspector, two windows since §16; both titled and minimizable since §24), `FilePanel`, `AnimationPanel`. `ArtboardPaletteUI` was removed (§16).
- **The bottom slot:** `AnimationPanel`, `TileSetEditorPanel` and Level Tiles take turns in one space, `editor/ui/PanelSlot`, which positions them and owns their top edge resizer (§23), and their right edge resizer while the Inspector is minimized (§24 step 2). A new panel for that space is placed with `panelSlot.attach(ui)` and added to `Editor.slotPanelUI`.
- **Dialogs** are in `cs.csss.ui.menus` and extend `Dialogue`, which keeps a static open count that blocks camera keys and hotkeys. **What isn't blocked:** scroll zoom (`Engine.setOnScroll` doesn't check dialogs) and middle-drag panning. That's why the camera stays usable while the Break Apart menu is open.
- **`RHSPanel` active-artboard buttons:** under the active artboard's name are **Copy** and **Remove** (or **Go To Source** for a shallow copy), then a full-width **Break Apart** row, then the "Artboard Stats" dropdown and the layer lists.
- **Dynamic dialogs** with a variable number of rows (like `BreakApartMenu`) use `ui.attachedLayout(context -> …)` with raw `nk_*` calls, as `RHSPanel` does, instead of fixed `SCElements` rows.

### 1.5 Controls
- **`Control`:** rebindable keys and buttons, saved in `program/user settings2` **by `name`**.
- **`ControlChord`:** a key plus modifiers. `PRELIM` is Ctrl and `PRELIM2` is Left Shift.
- **`Hotkey`:** maps a key to a brush. `Hotkey.updateHotkeys` ignores keys while Ctrl or Shift is held.
- **Renaming a control** loses users' saved bindings unless you add the old name to `UserSettings2.RENAMED_CONTROLS`. Unknown saved names are skipped.

---

## 2. Build, run, test

### 2.1 Maven and STEEL Core (2026-10-27)
- **Sprite Studio is a Maven project** (`pom.xml`, `net-steelsoftworks:cs-sprite-studio`). Sources stay in `src/` (`<sourceDirectory>src</sourceDirectory>`), and classes build to `target/classes`. The old `libs/` folder and `bin/` are no longer used by the build.
- **Dependencies:**
  - `net-steelsoftworks:steel-core:1.0.0`, the workspace `steel-core` project, from `~/.m2` (run `mvn install` in `steel-core` after changing it). It brings LWJGL 3.4.2 with Windows natives and JOML.
  - Its Steamworks and `lwjgl3-awt` dependencies are excluded, as in `steels-sounds`.
  - Sprite Studio adds `lwjgl-lz4` (with natives), `org.python:jython-standalone:2.7.4` and `steamworks4j:1.9.0`.
- **Java 25:** STEEL Core is compiled for 25, so the POM sets `maven.compiler.release` to 25. The command-line `mvn` runs on JDK 17 through `JAVA_HOME`, so set `JAVA_HOME` to `C:/Program Files/Java/jdk-25.0.2` for a build.
- **All sources are UTF-8.** 28 files had Windows-1252 em dashes (0x97) in their header comments. They were re-encoded as UTF-8 em dashes; nothing else changed.
- **Porting from the May 2025 `libs/STEEL Core.jar`:**
  - `CSSSRenderer` wraps `SCRenderer` and uses `submit`.
  - Keyed posts are counted in `CSSSRenderer` itself (`isInQueue`).
  - Screen-to-world conversion goes through `Engine.screenToWorld` / `Editor.screenToWorld`, using STEEL Core's `SCWorldToScreenCoordinateConverter` and the framebuffer size, which the camera's projection uses. The new camera has no `X/YscreenCoordinateToWorldCoordinate`.
  - LWJGL 3.4 made `NkContext.ndraw_list`/`nactive` package-private, so `Engine` reads them at `NkContext.DRAW_LIST`/`ACTIVE`.

### 2.2 Compile and run from the command line
```
JAVA_HOME="C:/Program Files/Java/jdk-25.0.2" mvn compile            # build
JAVA_HOME="C:/Program Files/Java/jdk-25.0.2" mvn compile exec:exec  # run, with -ns by default
JAVA_HOME="C:/Program Files/Java/jdk-25.0.2" mvn compile exec:exec -Dapp.args=-d   # one other flag (-d debug, -mt threaded)
mvn dependency:build-classpath -Dmdep.outputFile=<scratch>/cp.txt   # module path for harnesses
```
- Running by hand: `java <native.access from the POM> --module-path "target/classes;<cp.txt>" --add-modules ALL-MODULE-PATH -m CS_Sprite_Studio/cs.csss.engine.Launch -ns`.
- `--add-modules ALL-MODULE-PATH` is required. Without it the natives jars aren't resolved and `lwjgl.dll` fails to load.
- **A normal shutdown overwrites `program/user settings2`.** Back it up before any automated run that closes the app, and restore it afterward.
- **The window opens on the owner's second monitor.** Don't drive the mouse or keyboard on the owner's desktop while they're using it; prefer headless harnesses.

### 2.4 Headless test harnesses
Put a scratch class `cs.csss.engine.DebugLaunch` **outside the project**. Being in the `cs.csss.engine` package gives it access to `Engine`'s package-private constructor and `preinitialize`. Compile and run it with `--patch-module`:
```
javac --release 25 -encoding UTF-8 --module-path "target/classes;<cp.txt>" --patch-module CS_Sprite_Studio=<harnessSrc> -d <harnessOut> DebugLaunch.java
java ... --patch-module CS_Sprite_Studio=<harnessOut> --add-modules ALL-MODULE-PATH -m CS_Sprite_Studio/cs.csss.engine.DebugLaunch -ns
```
Patterns used so far:
- Build a project with `engine.renderer().make(() -> { new CSSSProject(...); initialize(); }).get()` and then `engine.currentProject(p)`.
- Do artboard work inside `engine.renderer().post(() -> {...}).get()`.
- Construct events directly and call `_do()`/`undo()`, then assert pixel counts (`layer.mods()`) or bounds (`leftX`/`rightX`/`bottomY`/`topY`).
- Finish with `System.exit(0)` (skips shutdown, which protects the settings file), or close with `engine.exit(); GLFW.glfwPostEmptyEvent();` to exercise shutdown.
- For hangs, take thread dumps with `jps -l` and `jstack <pid>` (from the JDK 25 `bin`).
- **To inspect the image texture,** add a helper class in package `cs.csss.project` to the same patch. Package access gives it `artboard.indexTexture().getPixelByIndex(x , y)` (reads the GPU texel) and `artboard.activeLayersPalette()`. Note that `Artboard.getIndexPixelAtIndices` reads *layer data*, not the texture.
- The blending harness (`DebugLaunch` + `Step2` + `Probe`, 75 checks) lived in a session scratchpad and may be gone; the checks are listed in §6 Verification. Run it with `-ea`.
- The Select Area harness (`DebugLaunch` + `Probe`, 68 checks: transforms, paste/move/rotate/scale/delete events, merge rule, clipping, cross-artboard and nonvisual paste rules, re-blending, locked layers, exact undo/redo) also lived in a session scratchpad. Note that `CSSSProject.createVisualLayer` appends the new layer at the **lowest** rank.
- The same harness was extended to **109 checks** with the Break Apart layout math and `BreakApartEvent` (§7). `BreakApartLayout` is pure Java, so its checks run before any project exists.
- **Current harness set (2026-10-22), all passing:** `DebugLaunch` + `Probe` + `ExportProbe` (**233 checks**), `ScriptLaunch` (**25**; rebuilt 2026-12-04 with 80 checks, §9), and `AxeLaunch` + `AxeExport` (exports the Axe Spin demo, §10). The sources were in the session scratchpad under `harness/src/cs/csss/{engine,project,project/io}/` and are probably gone; this file lists what each one checked, so rebuild from that.
- **Harness compile details:**
  - Compile the harness with `-encoding UTF-8`, and pass Windows paths (`cygpath -w`) to `javac`/`java`. POSIX paths give "module not found".
  - **Clicking the real UI from a harness:** in a `THE_TEMPORAL` callback (after input, before layout), call `nk_input_motion` every frame, `nk_input_button` down on one frame, then down and up again on the next. The real input pass releases at the real cursor, which moves Nuklear's click position, and buttons fire on release. This doesn't touch the owner's mouse. `BreakLaunch` (§7) does this.
  - Bash heredocs containing Java often fail on quoting in this shell. Write files with the Write tool, or write a small Python patch script to a file and run it.

---

## 3. Gotchas and STEEL Core quirks

### 3.1 Renderer threading (`-mt`)
- **STEEL Core's renderer:**
  - single-threaded: `SCOpenGLRenderer.post`/`make` run the code **inline**;
  - threaded: they **queue** it to the render thread.
- **Sprite Studio was written against the inline behavior.** Code already running on the render thread often posts more work and waits on it with `.get()`. In threaded mode that deadlocks, and it was the original "-mt locks up" bug.
- **Fix:** all renderer access goes through **`cs.csss.engine.CSSSRenderer`** (`Engine.renderer()` returns it). It runs code **inline when called on the render thread** and queues it otherwise. **Never call `display.renderer()` directly.**
- **`Engine.awaitFrame()`** waits for the previous frame before the main loop touches input, UI, camera or project state, which avoids data races. Because of this the threaded mode gives little real speed-up yet. True parallelism would need the main loop to hand the renderer a per-frame snapshot.
- **In threaded mode only the render thread has a GL context.** Any OpenGL call from the main thread throws ("No GLCapabilities"). Not every feature has been tested in `-mt`: export, palette UI, image import, scripts and themes are the ones to check.
- **STEEL Core's render thread spins** with `wait(0, 1000ns)` while idle, about 4% of a core. That needs a fix in STEEL Core.
- **`Engine.shutDown`** detaches and re-attaches the GL context on the main thread. It works in both modes (verified), but it's unusual.

### 3.2 Known bugs of the old STEEL Core jar (fixed in steel-core 1.0.0)
- **`SCIntReferencer(int)` ignores its argument and always starts at 0.** The bytecode does `this.value = this.value`. Sprite Studio used `new SCIntReferencer()` and then `.set(x)`; since the port it uses `new SCIntReferencer(x)` again. This had broken artboard layout, custom frame update counts, and loading update counts. The other `SC*Referencer` classes and Sprite Studio's own `FloatReference` are fine.
- **`SCFunctionHook2.unhook(key)` never removes anything.** Its `HashMap` maps callback → key, but `unhook` calls `remove(key)`. So every `SCGLFWWindow.unhookX(key)` returns `null` and leaves the callback hooked, and `SCNuklear.setCallbacks`'s own unhooks do nothing either. Don't build workarounds on unhooking.
- **`SCNuklear` never resets its scroll offsets.** `inputScrollX`/`inputScrollY` are set only by its scroll callback, and `updateInput` sends them to Nuklear every frame, so one wheel tick scrolled UI windows forever. (The `NkVec2` it passes through the `MemoryStack` is safe: LWJGL passes it to C by value during the call.)
  - The old workaround in `Engine.getInputs` (the `scrolledSinceInputUpdate` flag) was removed in the port.
  - **Kept, because it isn't a STEEL Core bug:** `getInputs` still zeroes a nonzero `scroll_delta` unless the cursor is over Nuklear's focused window, since Nuklear scrolls the focused window wherever the cursor is.
- **All three are fixed in `steel-core` 1.0.0**, which Sprite Studio uses since the Maven move. Their workarounds were removed on 2026-10-27. There never was one for unhooking.

### 3.3 UI (Nuklear / `SCElements`)
- **Windows kept out of Nuklear's list while closed are not freed by `SCNuklear.shutDown`**, which only frees the windows in its list. Their owner must call `ui.shutDown()` itself; `SCUserInterface.shutDown` is idempotent, so it's safe even if the window is open. `ColorCustomizer` and `BrushOptionsMenu` do this through `LHSPanel.shutDown`, which `Editor.shutDown` calls (2026-10-27, found with `-d`, LWJGL's debug allocator). Persistent `calloc`/`memCalloc` buffers in panels (`RHSPanel`, `PaintersPalette`) are freed the same way.
- **Never free (`shutDown`) a UI from inside its own layout pass.** That includes button callbacks and `attachedLayout` lambdas. The layout continues to the next element and throws `SCDanglingPointerException`. Use `nuklear.removeUserInterface(ui); Engine.THE_TEMPORAL.onTrue(() -> true , ui::shutDown);`. All menus now follow this pattern.
- **`MemoryStack`** (LWJGL, 64 KB per thread): every `stackPush()` needs a pop on **every** path, including early `return`s. A missed pop leaks each frame until "Out of stack space", and that crash shows up in an unrelated place (it surfaced in font measurement). Helpers like `UIUtils.asByte` and `RHSPanel.checkBox`/`radio` allocate on the *caller's* frame.
- **Dialog completion pattern:** `THE_TEMPORAL.onTrue(menu::finished, () -> {...})`. Always check that the result is valid (non-null, not cancelled) before acting. Cancel also marks a menu finished.
- **`nk_propertyi` names are IDs.** A name starting with `#` hides the `#` and gives each call its own state, so repeated groups can share labels like `"#Width:"`. Without the `#`, two properties with the same label in one window share their edit state.
- **`nk_checkbox_text(context , text , toByte(stack , state))`** returns `true` when clicked; flip your own boolean (see `RHSPanel`, `BreakApartMenu`).
- **Text fields** (`nk_edit_string`) need a `memCalloc` buffer and a `memCallocInt(1)` length. Free them in the deferred shutdown, as `BreakApartMenu` does.

### 3.3.1 NanoVG (`SCNanoVGFrame`)
- **`SCGLSL.activate()` caches the active shader** (a thread-local) and skips `glUseProgram` when it thinks the shader is already active. NanoVG and Nuklear bind their own programs without updating that cache, so after a NanoVG frame that drew something, `updatePassVariables` can upload uniforms into NanoVG's program. Call `shader.deactivate()` first to force a real bind. `Animation.renderCurrentFrame` does this. Before, the animation preview broke whenever the Add Frame hover outline was drawn.
- **`SCNuklear.update` calls `focus()` on every UI whose `hovered()` is true when the mouse is clicked, in list order.** `hovered()` is purely geometric, so a big panel under a dialogue jumps above it just before the dialogue lays out, and the dialogue is read only for that click frame. Text fields (`nk_edit_*`, `SCTextEditor`) only activate on the press frame, so they can never be clicked into; buttons and property fields activate on release and still work. `AnimationPanel` overrides `hovered()` to return false while any `Dialogue` is open. Do the same for any other large panel that can sit under a dialogue (likely the palette UI).
- **Nuklear scrolls the focused window wherever the cursor is.** For a top-level window, `nk_panel_end` only checks `window == ctx->active`, not hover (groups and popups do check hover). `Engine.getInputs` zeroes `scroll_delta` after `updateInput()` unless the cursor is inside the focused window's bounds or its open popup/menu/combo (`NkContext.nactive(address)`, which returns null safely; the popup pointer is read with `memGetAddress(popup().address() + NkPopupState.WIN)` because LWJGL's `popup().win()` **throws a NullPointerException** when there is no popup, which crashed every scroll). A consequence is that scrolling over a window that isn't focused does nothing until it is clicked.
- **Nuklear's draw command buffer is fixed size** (`Engine.NUKLEAR_COMMAND_BUFFER_CAPACITY`, allocated by STEEL on the render thread's `MemoryStack`, 40 bytes per command; one command per clip or texture change). When it fills, everything after is merged into the last command and clipped to its rectangle, so the last-drawn UIs (dialogues) lose parts. It was 12 KB (307 commands); it's now 64 KB, and `Configuration.STACK_SIZE` is set to 256 KB in `Engine.preinitialize` to make room. With `-d`, "Nuklear draw command buffer is full" is logged when it fills. The vertex and element buffers (512 KB / 128 KB) are made once in STEEL's constructor and can't be resized from here.
- **Color ints are RGBA (`0xRRGGBBAA`), not ARGB.** `color(int)` passes `>>24, >>16, >>8, low byte` to `nvgRGBA`.
- The frame the engine passes to overlay renderers uses **world coordinates**. Build shapes with `moveTo`/`lineTo`, as `SelectionBox` and `BreakApartRender` do; `rectangle`'s handling of world coordinates hasn't been checked.
- **Only positions are converted.** `moveTo`/`lineTo` take world coordinates and convert them to screen coordinates, but `strokeWidth` is passed to NanoVG as is, in **screen pixels**. So:
  - for an outline that stays the same thickness at every zoom, pass a plain pixel width (don't scale it);
  - for lengths measured *along* world-space positions (such as `SelectionBox`'s dashes), multiply screen pixels by world units per screen pixel: `abs(camera.XscreenCoordinateToWorldCoordinate(1) - camera.XscreenCoordinateToWorldCoordinate(0))`.
  - Scaling stroke widths by that value was a bug: outlines got thinner when zoomed in and thicker when zoomed out. It was fixed in `SelectionBox` and `BreakApartRender` (§12).
- Text needs a typeface (`setCurrentFont`) and hasn't been tried in world coordinates, where it may draw upside down. Nothing in §6–§7 draws text.
- **Overlay order** in `Engine.enqueueRender`: `renderSelectingBrushRender`, `renderSelectingBrushBounder`, `renderBreakApartPreview`, then `renderModifyingBrushBounder`.

### 3.4 Misc
- **Color bytes are signed.** Use `Byte.toUnsignedInt` (or `ur()`/`ug()`...) before doing math.
- **Lookups are signed too.** `LookupPixel.lookupX()`/`lookupY()` return bytes, so palette indices of 128 and up come back negative. Use `unsignedLookupX()`/`unsignedLookupY()` when indexing. (`ArtboardPalette.get(LookupPixel)` had this bug and crashed once a palette passed column 127.) `ColorPixel.pixelAsInt()` sign-extends its alpha byte, so don't use it as a key.
- **Palette pops on undo are guarded.** `ModifyArtboardImageEvent` records how many colors its `_do` added (counted with `ArtboardPalette.appendCount()` since §16, since a blended stroke can add hundreds). Undo pops them only if the palette's used count still equals what it was right after `_do`. Refreshes outside the undo stack (layer toggles, palette edits, loading) can append blends after it, and popping those would leave pixels pointing at cleared slots. When the guard skips, the colors just stay in the palette.
- **Palette edits recomposite.** `ModifyPaletteEvent` calls `CSSSProject.refreshArtboardsAfterPaletteEdit` after `_do`/`undo`, since blends derived from the edited color go stale. It only does anything for the visual palette of 2- or 4-channel projects. It has a constructor that takes the project; the old constructor still works but refreshes less (one artboard). (`ModifyPaletteDirectEvent` did the same and was removed in §25; nothing used it.)
- **The owner's editor trims trailing whitespace on save**, so exact-match edits against text read earlier in a session can fail. Re-read before editing.
- **`Artboard.getHighestRankingColorForLayerModification`** returns `null` for "no color". Flood fill's border rule: an empty pixel only matches another empty pixel.
- **The palette search depends on sequential filling.** Colors written elsewhere through direct palette editing aren't found by `getIndicesOfColor`, and aren't saved if they're beyond the used region. *(Superseded by §16: every occupied cell outside a subregion is indexed and saved.)*
- **`Engine.loadProject`** builds the project on the render thread with `make().get()` and calls `currentProject(...)` on the main thread. `currentProject(...)` shuts down the old project **and clears undo/redo**; keep that order.
- **`CSSSBrush.allBrushes`** is static. Choosing a script brush forgets the previous one (`CSSSBrush.forget`, §9), so it no longer grows.
- **Image orientation:** `Engine.preinitialize` calls `stbi_flip_vertically_on_write(true)`, so PNGs written through `ExportCallback.stbPNG` are top row first even though the GPU download is bottom row first. `.ctsa` V coordinates are measured from the bottom.
- **Exporter camera:** STEEL's `SCOrthographicCamera(int , int)` takes **half**-sizes as whole numbers. For exact pixel mapping set the projection yourself (`setOrtho`), as `ProjectExporter.render` does.
- **Sprite Studio's default frame length is 0** (`Animation.swapTime` and `swapOnUpdates` start at 0). An animation without custom frame times changes frame on every update, in the editor and in players.

---

## 4. Work completed so far (for context)
The IDs match the review notes.

**Palette, undo and layers**
- **B, C, M:** the palette search covers every used slot; a full palette maps to the nearest color instead of overwriting; `popRecentColor` order fixed.
- **N:** `ArtboardCopier.CopyEntry.remove` ran only inside an `assert`. **O:** shallow copies no longer free the shared texture or layers. **P:** a swapped-in source isn't also loose. **Q:** `replaceFrame` keeps the slot index and timing. **R:** unique artboard names.
- **S:** deleting the active layer is handled, including for aliases; inactive layers aren't "hidden" onto the image.
- **E1:** the redo stack clears on a new action. **E4:** switching layers or changing the checker size no longer un-hides hidden layers. **E6:** locked layers can't be erased or moved.
- **6:** loading a project clears undo/redo. **4:** a failed save restores lines and notifies the user.

**Brushes**
- **E9 + J:** flood fill borders, plus the nonvisual inverted check. Flood fill was **rewritten as a scanline fill**: about 90 ms for 636k pixels, verified with undo/redo.
- **E11:** Replace All ignores the background and stops repeating every frame. **E2:** the eyedropper's undo copies the color and stops repeating every frame. **F:** shapes draw on visible layers.
- **E12:** the brush-size controls were mislabelled, now "Brush Size Up/Down", with migration in `UserSettings2`. Brush size is capped.

**UI fixes**
- **8:** palette row off-by-one. **1:** theme colors were treated as signed. **5:** generic input dialog centered.
- The `RHSPanel` `MemoryStack` leak (an early `return` with no pop).
- 13 menus plus the UI customizer freed themselves during layout; now deferred.
- Cancelling New Animation created a null-named animation; blank names are rejected now.

**Crash guards**
- **2:** FPS 0 / divide by zero. **3:** scroll with no project. **10:** parsing ".". **11:** `-ns` Steam menus. **12:** null project. **U/V:** animation index checks and empty animations. **L:** edge clamp. **E8:** reversed assert.

**Translucency blending (§6 Steps 1–2)**
- The compositor, corrected blend math and refresh functions (§1.3). `putColorInImage3` is finished. Removed: `blend4Channel`, `blend2Channel`, `putColorInImage3Internal`, `bulkIsUpperRankLayerModifying`. Fixes **A, D, E7, G, H**.
- `ArtboardPalette` hash index; checker slots excluded from color lookup (checker-colored paint no longer vanishes on export).
- `ArtboardPalette.get(LookupPixel)` reads lookups unsigned. `writeToIndexTexture(… , LookupPixel)` writes the lookup directly instead of re-searching by its color.
- `ModifyArtboardImageEvent`: slot-based added-color count and the pop guard (§3.4).
- `MoveLayerRankEvent` records and moves the layer itself, then refreshes it. Moving a hidden layer doesn't reveal it.
- `VisualLayer.hide` restores line pixels into *its own* layer (it used to use the active layer). `NonVisualLayer.show` no longer resets every line once per pixel.
- `removePixels` does one refresh per region instead of one texture upload per pixel.
- Measured on an 800×800 artboard: a translucent fill over another layer takes about 90 ms, and a full refresh about 80–110 ms.

**Select Area brush (§6 Steps 3–4)**
- `Select_AreaBrush` replaces the Move, Copy, Delete, Scale and Rotate region brushes.
- It uses the new `SelectionBox`, `RegionClipboard`, `RegionTransforms` (since replaced by `TransformMap`, §6), `PasteRegionEvent` and `TransformRegionEvent`, with copy, cut and paste chords. Details are in §6, "What Part 2 actually built".

**Artboard Break Apart (§7)**
- `BreakApartMenu` with groups and a live preview; `BreakApartEvent` as a single undo step, with the skip-empty, remove-source and make-animation options.
- New helpers: `Artboard.copyRegion`/`regionIsEmpty`, and `CSSSProject.breakApart`/`removeAnimation`.

**Saving**
- Projects with more than one visual layer saved only the last layer name, so they failed to load ("Default Layer does not name a layer."). The cause was `i.mutate(x -> x++)` in `CTSPFile.visualLayerNamesToArray`: a postfix increment returns the old value, so the counter never advanced. It is now `x -> x + 1` (2026-10-22). Projects saved before the fix have lost their other layer names and can't be repaired by loading.

**Bug pass (2026-10-22)**, all covered by the harness (185 checks) unless noted:
- **E10, `LinesBrush`:**
  - A move-click now resets the stale `controlPoint`, which caused a `ClassCastException` on linear lines.
  - A left drag that started off the artboard no longer moves the previous line's endpoint (new `draggingNewLine` flag).
  - Not in the harness, since it depends on mouse input.
- **K and E5:** confirmed fixed by the compositor work. A nonvisual `replace` shows its pixels, and undoing a switch from one nonvisual layer to another shows the first one again.
- **I:** `Artboard.bulkReplaceInActiveLayer` reads `source[row][col]`.
- **T:** `Animation.setFrameTime(int,float)`/`setFrameUpdates(int,int)` give a frame still on the shared default its own container, instead of changing the default for every frame.
- **W:** `CSSSProject.sizeAndPositions` starts the maximums at `-Integer.MAX_VALUE`, so bounds are right when everything is at negative coordinates. An empty project returns all zeros.
- **7:**
  - `Editor.handleEvents` polls the queue, so events pushed while it runs are handled instead of being cleared unhandled.
  - `updatePaletteEdits` reads the palette on the render thread but pushes `ModifyPaletteDirectEvent` from the main thread, since the undo stack isn't thread safe.
- **E3:** `DeleteShapeEvent` (shut down on removal from **undo**) and `TransferShapeEvent` (from **redo**) are now `CSSSMemoryEvent`s, so removed shapes get freed. Before, the editor never shut them down because it only shuts down `CSSSMemoryEvent`s. *(Superseded 2026-10-26, §15: shapes no longer own GPU memory, so both are plain `CSSSEvent`s again.)*
- **Deleting a layer type** (`deleteVisualLayer`/`deleteNonVisualLayer`) shuts down the removed layers, freeing their shapes. It can't be undone; `Shape.shutDown` ignores repeat calls from old events. *(Shapes have nothing to free since §15.)*
- **`Engine.initializeNanoVGFonts`** creates fonts one at a time on the calling thread, not concurrently on pool threads.
- **Scroll while a dialog is open:** `Engine.setOnScroll` no longer gives Ctrl/Shift+scroll to the Select Area brush while a dialog is open. Zoom still works.
- **`AtomicLayerDataStore.put`** counts with one `getAndSet`.
- **`CSLinkedRingBuffer.size()`** is O(1), with a count kept by `put`/`get`.
- **E, `Layer.encode` (not a bug, comment added):** the handoff said incompressible layers save empty. They don't: `encode` returns an empty buffer when LZ4 can't fit the output in the input's size, and `CTSPFile.writeLayerPixelData` then writes the layer uncompressed. Sizing the output with `LZ4_compressBound` was tried and reverted, because an empty layer then "compresses" to a stub that `decode`'s `assert bytes > 0` rejects on load.

**Animation export (2026-10-22)**
- **`.ctsa` UVs were wrong whenever the exported image was bigger than the artboards.** That happens with power-of-two sizes and with text notes. `CTSAFile` computed UVs from `getProjectSizeAndPositions()` (artboards only), but the image is `exportWidth × exportHeight`, centered on the export bounds.
  - It now receives the image's own world area from `ProjectExporter.imageBounds()`.
  - Verified in the harness: before the fix, the left U, width U and V range checks failed (for example, a 5-pixel frame read as 24 pixels wide).
- **Export camera:** it was built with `new SCOrthographicCamera(exportWidth / 2 , exportHeight / 2)`. STEEL treats those arguments as whole half-sizes, so an odd size lost a pixel of view and every sample drifted by up to half a pixel.
  - `render()` now sets the projection exactly with `setOrtho(±exportWidth / 2f , ±exportHeight / 2f)`. `translate` doesn't reset the projection.
  - The drift rarely changed a pixel in tests, so the harness can't prove this one.
- **Harness: `ExportProbe`** (scratchpad, package `cs.csss.project.io`) runs a real `ProjectExporter` with a capturing export callback. The project has a two-frame animation of 5×3 artboards with per-column colors, plus a text note.
  - It runs three ways: an even-width image, an odd-width image and a power-of-two image.
  - It checks the image size, that every frame pixel lands on its image pixel, and the `.ctsa` UVs.
  - The main harness is now at **233 checks**.
- **Not changed:** the `.ctsa` V is measured from the **bottom** of the image (OpenGL order, as the download is). Whether that matches a top-down PNG depends on the exporter callback; the format wasn't changed.
- **`.ctsa` version 2: magic number and fixed byte order.** The full layout is in `CTSAFile`'s class javadoc.
  - Files start with the ASCII magic `CTSA`, then an `int` version (2), and **every multibyte value is big endian**.
  - Version 1 had no magic or version, and wrote everything after the name in the writing machine's byte order (little endian on x86). That made the file depend on the machine and gave a reader no way to tell.
  - `CTSAFile.read` still reads version 1. If the magic is missing, it rewinds (`BufferedInputStream` mark/reset) and reads the rest in native order. It refuses files with a version newer than it knows.
  - The name still uses `FileOperations.putString`: a 1–4 byte big-endian size prefix, where the top two bits of the first byte give the number of extra prefix bytes (see `writeSize`), then UTF-16 characters, 2 bytes each.
  - `AnimationSwapType.byteValue` is 0 for `SWAP_BY_TIME` and 1 for `SWAP_BY_UPDATES`. Each frame stores both its time and its updates; only the one its swap type names is used.
  - Nothing in Sprite Studio reads `.ctsa` files; they're for external tools. `CTSAFile.read` is used by the harness.
  - `ExportProbe` checks the magic, version and big-endian layout byte by byte, plus the exact file length. It also reads a hand-built version 1 file and refuses a version 3 file.
- **Unrasterized shapes are no longer exported** (owner's decision: they are editing aids, not art). *(Superseded 2026-10-26 by the owner's choice of live pixel shapes, §15: shapes are always in their layer's pixels, so exports and thumbnails include them, and `Artboard.draw` no longer draws shapes at all. The `ExportProbe` check below no longer applies.)*
  - `ProjectExporter.render` calls `CSSSProject.renderAllArtboardsForExport(shader)`, which draws artboards with `artboard.draw(null)`; `Artboard.draw` skips shapes when it has no camera. The editor uses `renderAllArtboards`, which draws shapes. (It used `renderEverything`, which also drew vector text, until §25.)
  - Before, exports drew them with the **editor** camera, so they landed in the wrong place.
  - The old, unused NanoVG `VectorText` boxes are no longer drawn into exports either.
  - `ExportProbe` checks that an unrasterized shape on a frame puts none of its pixels in the image. The old export path leaked one.

**Infrastructure**
- `CSSSRenderer` and `awaitFrame` make `-mt` work.
- The `-mt` flag.
- The `SCIntReferencer` workaround, and the artboard layout with even 25-unit gaps.
- `UserSettings2` skips unknown control names instead of aborting.

---

## 5. Remaining known bugs and issues (not fixed)
A, D, E7, G and H were fixed by the blending work (§4).

**Introduced or exposed by blending:**
- **Popped blends can still be referenced, rarely.** The undo guard (§3.4) covers colors *appended* after a stroke, but not a stroke's blended color that a later non-undoable refresh *found and reused* elsewhere (for example, showing a hidden layer reveals the same color combination at another position). Undoing the stroke pops that slot, and those pixels show white (the cleared slot's color) until they're redrawn. A full fix would be to stop popping blended colors on undo; the owner hasn't decided.
- **Palette edits refresh every affected artboard in full,** about 90 ms per 800×800 artboard. In direct palette-edit mode that can run every frame while a color is dragged. A cheaper option is to refresh only positions where two or more layers contribute.
- **Old saves:** pixels painted in checker colors before the fix point at the checker slots and still export as transparent until repainted.
- **Lines and unrasterized shapes** don't blend (out of scope, as planned). A known edge case: hiding a visual layer that has lines while a nonvisual layer is active can composite the visual layers into the image briefly, because `Line.putModsInArtboard(artboard , layer)` temporarily switches the active layer. *(Since §15 objects write their layer directly and never switch the active layer, so that edge case is gone. They still write plain palette lookups, without blending.)*

**Still open:**
- **`ShapesBrush` side handles:** shrinking from the left or bottom appears to move the opposite edge. Unverified; depends on `Shape` anchoring. *(Rewritten in §15: handles now move their edge by how far the cursor moved since the drag began.)*
- **Performance:** `Layer.containsModificationTo` streams over all lines just to return `false`. It looks like a placeholder for line-aware checks, so it was left for the owner.
- **Dead or odd code:**
  - `ArtboardPalette.getColorByIndicesFromTexelBuffer` ignores its buffer argument and reads `paletteMemory`, the CPU copy of the palette, which gives the same result. Nothing calls the `Artboard` overload that uses it.
  - `ArtboardPalette.resizeAndCopy` ignores its new size. Its only caller (`loadPalette`) passes the current size, so it's harmless today. A real resize would also have to remap the slot index (`colorSlots`/`usedSlots`), which is keyed by `paletteWidth`.
  - `Select_ArtboardBrush.canUse` effectively never fires;
  - `CSSSProject.resizeIndexTextures` does nothing;
  - *(`Engine.getCreatedWorkshopItems` was finished on 2026-12-10, §22.)*
  - several commented-out blocks remain.
- **Data and UX:**
  - Projects saved before the uniqueness fix may contain duplicate artboard names.
  - Every frame of brush use is one undo step; grouping strokes would be a significant UX improvement.
  - On startup, the auto-load of the previous project checks that the file exists first (`UserSettings2`), so a missing file is skipped quietly. "Load Failed" only appears for a file that exists but won't load. Multi-layer projects saved before the `CTSPFile` fix (§4) are one way to get one.
- **Library:** `SCIntReferencer(int)` (§3.2) and the render-thread spin (§3.1) should be fixed in STEEL Core. All three §3.2 bugs are fixed in `steel-core` 1.0.0 and their workarounds are removed.

---

## 6. Plan: translucency blending and the unified Select Area brush
The design below was worked out with the owner, and the owner's answers to the open questions are marked **[decided]**.

**Status:** Part 1 (Steps 1–2) is **implemented**, passes the headless harness, and the owner has **visually confirmed** it. Part 2 (Steps 3–4) is **implemented** and passes the headless harness; the owner's visual testing is **closed, complete** (2026-10-30).

**Decisions for Part 2 (2026-10-22) [decided]:**
- Steps 3 and 4 are built together in one pass, then handed over for a single visual test.
- Shift+scroll scaling: **1 px on the longer side** per notch, as planned.
- Paste compatibility: nonvisual layers never exchange pixels with visual layers or with other nonvisual layers. Allowed: visual → visual (any artboard), and nonvisual layer N → the **same** nonvisual layer N (same prototype) on this or another artboard. Anything else is a **silent no-op**.
- **New selection box class** (don't reuse `SelectionAreaBounder`'s scheme, where right-drag moves the nearest corner, the default box is fixed, and it snaps to the artboard each frame). It works like a standard selector: left-press anchors, the drag stretches anchor → cursor in any direction, snapped to whole pixels, and a click without a drag clears it. It's **clamped to the edges of the artboard the drag started on**. Keep `SelectionAreaBounder` for Jython scripts.

**Decisions made while implementing Part 1 [decided]:**
- A translucent pixel with nothing beneath it replaces the checker; it isn't blended with it.
- Alpha-0 pixels are stored in the layer, skipped when compositing, and still count for flood fill (for now).
- Locked layers still composite; hidden layers are ignored.
- Palette lookups use a hash index, and the checker slots are excluded from color lookup.

### Context
1. **Translucency.** A translucent pixel on a higher layer should blend with the visible layers beneath it, and the blended color should go into the image (and so the palette). Today `Artboard.putColorInImage3` is unfinished (bugs A and D). Every other path that recomputes visible pixels (show/hide, erase, undo, rank moves) just copies the top layer's color, so blending would be lost the first time anything else touches those pixels.
2. **Selection.** Replace the clunky Move, Copy, Delete, Scale **and Rotate** region brushes with one **Select Area** brush:
   - left-drag draws a selection;
   - Ctrl+X cut, Ctrl+C copy, Ctrl+V paste, Delete deletes;
   - right-drag moves;
   - Shift+scroll scales;
   - Ctrl+scroll rotates **[decided]**.

### Part 1: Translucency blending

**Core idea: one compositor everything uses.** Layers keep storing the **unblended** pixel, which is what's saved. The image texture shows the **composite**. All display updates go through one function, so blending survives every operation.

**New in `Artboard`:**
- `LookupPixel compositeLookupAt(int x, int y)`
  - **Nonvisual active layer:** the active layer's pixel, or the background (current behavior).
  - **Visual layer active:** walk the visual layers top to bottom (rank 0 first), skipping hidden ones, and composite with "over" until alpha reaches 255 or the layers run out.
    - Nothing modifies the pixel: background lookup.
    - Top contributing pixel is opaque: its lookup unchanged, with no palette add (fast path).
    - Otherwise: blend, then `visualPalette().putOrGetColors(result)` (reuses existing entries, falls back to the nearest color when full).
  - Only 2-channel (gray + alpha) and 4-channel (RGBA) projects blend; 1- and 3-channel projects have no alpha, so the top pixel wins.
- `void refreshImage(int leftX, int bottomY, int width, int height)`: composite each pixel and upload row by row with `indexTexture.putSubImage` (same pattern as `IndexTexture.putSubImage(LookupPixel[][])`).
- `void refreshImage()`: the whole artboard.
- **Blend math:** replace `blend4Channel`/`blend2Channel` with correct non-premultiplied over:
  - `outA = sA + dA·(1−sA)`
  - `outC = (sC·sA + dC·dA·(1−sA)) / outA`
  - rounded and clamped.

**Route existing paths through the compositor.** Each of these updates the layer data first, then calls `refreshImage(region)` instead of its own top-layer texture logic:
- **`putColorInImage(…, LookupPixel)`, visual branch.** This also removes `bulkIsUpperRankLayerModifying`.
- **`putColorInImage3`:** finish it. Color → `putInPalette` → bulk-put **every** pixel of the region into the active layer → refresh. Remove `putColorInImage3Internal`.
- **`putColorsInImage`, `replace(LookupPixel[][])`, `removePixel`/`removePixels`, `writeToTextureIfLayersAllow`:** layer update, then refresh. This removes G and H.
- **`VisualLayer.show`/`hide`:** set `hiding` *first*, then refresh each of the layer's modified pixels.
- **`showAllVisualLayers`/`showAllNonHiddenVisualLayers`:** reset to the checkerboard, then refresh the whole artboard.
- **`MoveLayerRankEvent`:** move the rank by the recorded layer (not "active"), then refresh the moved layer's pixels. This fixes E7. It's a Windows-1252 file; edit with `sed` or ask the owner to convert it.
- **Palette changes** (`ModifyPaletteEvent` / Replace All, `ModifyPaletteDirectEvent`): blended entries derived from the edited color go stale, so refresh all artboards after `_do`/`undo`.

**Unchanged on purpose:**
- **Save format and loading:** loading already calls `showAllNonHiddenVisualLayers`, which will recomposite.
- **Eyedropper, flood fill and selection:** they read layer data (unblended), which is the right input for editing.
- **Export:** renders the index texture, so it outputs the composites. The checkerboard is never blended into a composite; it stays display-only so export transparency is preserved.
- **Out of scope:** translucent line and unrasterized shape previews. These draw through their own paths; once a shape is rasterized it goes through the compositor. *(Since §15 shapes and lines are always in layer pixels and go through the compositor.)*
- **Palette growth:** blended colors add palette entries. Undo only pops colors within `ModifyArtboardImageEvent`, and only when they're still the newest (§3.4); other events leave blended entries behind. That's acceptable, since the palette holds 65k colors and falls back to the nearest one.

### Part 2: Select Area brush

**New brush: `src/cs/csss/editor/brush/Select_AreaBrush.java`.** It extends `CSSSSelectingBrush` so it reuses `selectionBounder` and the shared `render` preview, plus the Editor hooks `renderSelectingBrushBounder`/`renderSelectingBrushRender` and the arrow-key nudge in `Editor.updateEditorControls`. The left panel lists brushes from `CSSSBrush.allBrushes()`, so the new brush appears and the removed ones disappear automatically.

It's a stateful brush with a state machine in `update(...)`, which runs on the render thread through `Editor.updateCurrentBrush`. All edits go through events via `editor.eventPush(...)`.

| Input | Behavior |
|---|---|
| Left-press + drag (inside an artboard) | Anchor at the press point; the rectangle runs from anchor to cursor, snapped to the artboard (`selectionBounder.snapBounderToCoordinates`). A click with no drag clears the selection. |
| **Ctrl+C** | Copy the active layer's pixels in the selection to the clipboard. No event. |
| **Ctrl+X** | Copy, then `DeleteRegionEvent` (existing). |
| **Delete** | `DeleteRegionEvent`. |
| **Ctrl+V** **[decided]** | Start a **floating paste**: a `SelectionAreaRender` preview of the clipboard follows the cursor, centered on it, over whichever artboard is under it. **Left-click** places it as one `PasteRegionEvent`, and the pasted rectangle becomes the selection. **Escape**, or switching brushes, cancels. While floating, left-click places instead of starting a new selection. |
| **Right-press inside the selection + drag** | Lift: build a `SelectionAreaRender` preview of the contents (existing `newRender`) and hide the originals. Drag the preview with the cursor. On release, one `MoveRegionEvent`; the selection follows. |
| **Shift + scroll** (selection exists) | Start or continue a scale session: capture the original contents once; each notch grows or shrinks the longer side by 1 px, keeping the aspect ratio, about the center. The preview is rebuilt from the **original** contents with CPU nearest-neighbor, so repeated steps don't degrade it. Releasing Shift commits one `ScaleRegionEvent`. |
| **Ctrl + scroll** (selection exists) **[decided]** | Start or continue a rotate session: each notch turns the original contents 90° clockwise or counter-clockwise about the center. It's a lossless CPU index remap. The preview updates live; releasing Ctrl commits one `RotateRegionEvent`. Free-angle rotation is dropped. |
| Switching away from the brush | Cancel any active lift, scale, rotate or floating paste, and restore the hidden pixels. |

**Clipboard** (new `cs.csss.editor.RegionClipboard`, owned by `Editor`):
- Stores **colors** (`ColorPixel[][]`) plus the channel count, not palette lookups.
- On paste, colors are resolved into the target layer's palette with `putOrGetColors`, so pasting works across layers, artboards, and nonvisual layers of matching size.

**Events** (all on the active layer, all undoable, coordinate-based instead of `SelectionAreaRender`-based):
- **Reuse** `DeleteRegionEvent`.
- **New** `MoveRegionEvent(artboard, srcX, srcY, w, h, dstX, dstY)`: remove the source, then write the moved pixels at the destination. Empty pixels leave the destination untouched (merge, via `putColorsInImage`, which already skips nulls). Undo restores both regions from snapshots.
- **New** `PasteRegionEvent(artboard, x, y, ColorPixel[][])`: clip to the artboard (`Artboards.worldCoordinatesToCorrectArtboardCoordinates` / `CorrectedResult`), snapshot the destination, merge-write, and support undo.
- **Rewrite** `ScaleRegionEvent` and `RotateRegionEvent` as one shared "transform region" event: remove the original rectangle, then merge-write the precomputed transformed `LayerPixel[][]` (clipped). This replaces the GPU render-and-download and `editor::swapBuffers` path.
- **Merge rule everywhere [decided]:** moved, pasted, scaled and rotated pixels never erase the destination where the selection is empty.

**Input plumbing:**
- **New rebindable controls:**
  - `ControlChord.SELECTION_COPY` (C + `PRELIM`), `SELECTION_CUT` (X + `PRELIM`), `SELECTION_PASTE` (V + `PRELIM`);
  - `Control.SELECTION_DELETE` (`GLFW_KEY_DELETE`) and `Control.SELECTION_CANCEL` (`GLFW_KEY_ESCAPE`).
- **Existing controls reused:** `MOVE_SELECTION_AREA` (right mouse) for move, `PRELIM2` (Left Shift) for scale, `PRELIM` (Ctrl) for rotate.
- **Scroll:** in `Engine.setOnScroll`, if the current brush is `Select_AreaBrush` with a selection:
  - Shift held: call `brush.scaleStep(up)`;
  - Ctrl held: call `brush.rotateStep(clockwise)`;
  - either way, don't zoom the camera.
- **Hotkeys (`Hotkey.java`):** replace the Move, Delete, Rotate, Scale and Copy region hotkeys with a single `SELECT_AREA_HOTKEY` (M). `Hotkey.updateHotkeys` already ignores keys while Ctrl or Shift is held. Saved bindings for the removed hotkeys are skipped by `UserSettings2`.

**Removed:**
- `Move_RegionBrush`, `Copy_RegionBrush`, `Delete_RegionBrush`, `Scale_RegionBrush`, `RotateBrush`, their `Editor` statics (`theRegionSelect`, `theCopyBrush`, `theDeleteRegion`, `theScaleBrush`, `theRotateBrush`) and their hotkeys. Also remove the reference in `Engine.shutDown` if it no longer applies.
- `CopyArtboardRegionEvent` and `MoveArtboardRegionEvent`, once nothing uses them.
- `SelectionAreaRender`'s rotation and render-and-download helpers, if nothing else uses them; keep its plain preview drawing.
- **Kept:** `CSSSSelectingBrush`, because Jython selecting-brush scripts depend on it.

### Order of work
1. ~~Compositor, blend math and the `refreshImage` wiring; finish `putColorInImage3`.~~ **Done.**
2. ~~Route show/hide, remove/replace, rank-move and palette-edit paths through it.~~ **Done.**
3. ~~Clipboard, the new events, and the new controls and scroll hook.~~ **Done** (2026-10-22).
4. ~~`Select_AreaBrush`, then remove the old brushes and hotkeys.~~ **Done** (2026-10-22). Passes the headless harness (68 checks); **the owner's visual testing is closed, complete** (2026-10-30).

### What Part 2 actually built (differences from the plan above)
- **`cs.csss.editor.SelectionBox`:** the new selection (left-press anchor, drag in any direction, inclusive whole pixels, clamped to the starting artboard, click without drag clears). Stored in artboard pixel coordinates. Draws a dashed black/white outline whose thickness is fixed in *screen* pixels (the brush computes world units per screen pixel from the camera each update).
- **`cs.csss.editor.RegionClipboard`** (owned by `Editor`, `editor.clipboard()`): stores `ColorPixel`s plus the source layer kind; `canPasteInto(layer)` enforces the paste rule; `paletteIn(project)` + `toLookups(palette)` resolve the colors once when Ctrl+V starts the floating paste.
- **`cs.csss.editor.TransformMap` / `TransformMapBuilder` / `ExactMapBuilder`** (replaced `RegionTransforms`, 2026-10-29): a builder makes one index map for a source size, scale steps and angle steps; `TransformMap.apply` remaps any `T[][]` (or a `boolean[][]` mask) with it. `ExactMapBuilder` is the only builder: quarter turns (one angle step = 90° clockwise) plus nearest-neighbor scale (longer side ± steps, aspect kept, min 1 px, capped at twice the artboard's longer side). Always built from the *original* lifted size. It matched the old `rotate`/`scaledSize`/`scale` code on 651,749 checks before that class was deleted. A free-angle builder (RotSprite-style) is planned to replace it behind the same interface.
- **Events:** `PasteRegionEvent` (clip, snapshot, merge-write via `putColorsInImage`, undo via `replace`) and `TransformRegionEvent extends PasteRegionEvent` (also removes the source rectangle first). Move, scale and rotate all use `TransformRegionEvent`; there is no separate `MoveRegionEvent`. `DeleteRegionEvent` is reused for Delete and Ctrl+X.
- **Brush state machine** (`Select_AreaBrush`): `IDLE`, `SELECTING`, `MOVING`, `TRANSFORMING`, `FLOATING`. All edits are pushed from `update()`; `canUse` is always false. Lifting writes `compositeLookupAt(x , y , activeLayer)` to the texture for the selection (layer untouched); cancelling refreshes that region; committing lets the event's own refreshes restore it. Moving and transforming are refused on locked or hidden layers; a move dropped entirely off the artboard is cancelled.
- **Scroll:** `Engine.setOnScroll` asks `Select_AreaBrush.scroll(up)`; notches are queued in atomics on the main thread and applied in `update()` on the render thread. Scroll up = grow / clockwise. A scale and a rotate can be combined in one session, which commits once **both** Shift and Ctrl are released.
- **Cancelling:** `Editor.setBrushTo` (on a brush change) and `Editor.undo()`/`redo()` post `Select_AreaBrush.cancel()` to the renderer, so lifted contents are never placed onto a state that changed underneath them. Escape cancels a floating paste, move or transform; otherwise it clears the selection.
- **Controls:** `ControlChord.SELECTION_COPY/CUT/PASTE`, `Control.SELECTION_DELETE/CANCEL`. One `Hotkey.SELECT_AREA_HOTKEY` (M); `UserSettings2.RENAMED_CONTROLS` carries a saved "Move Region Brush Hotkey" binding over to it.
- **Removed:** the five region brushes, their `Editor` statics and hotkeys, `CopyArtboardRegionEvent`, `MoveArtboardRegionEvent`, `ScaleRegionEvent`, `RotateRegionEvent`, and `SelectionAreaRender`'s `drawDirect`, `removeSectionFromArtboard`, rotation helpers, `draw(camera , shader , swapBuffers)` and `renderAndDownload`. `CSSSSelectingBrush.renderBounder` is no longer `final` (the new brush overrides it). `Editor.swapBuffers`/`resetViewport` are now unused but kept.
- **Known limits:** the arrow-key nudge (`Editor.updateEditorControls`) still calls `translate` from the main thread, like the old brushes did. Floating-paste preview colors are added to the palette when Ctrl+V is pressed (outside undo), like other non-undoable palette growth (§3.4).

#### Select Area overhaul (2026-10-29 to 10-30): layer sets, selection shapes, lasso and free-angle rotation done; owner testing closed, complete
Goals: region operations on **Active Layer Only** or **All Unlocked Layers** (visual and nonvisual together, hidden layers included and left hidden; chosen in the brush's options menu), a rectangle/lasso selection, and later free-angle rotation. Painting stays on the single active layer. Design notes are in the owner's auto-memory (`region-ops-overhaul-design.md`). Done so far, none of it changes behavior except the last bullet of B:
- **A, layer-parameterized primitives:** `Artboard.removePixelsFrom`, `putColorsInLayer` and `replaceInLayer` edit one `Layer`'s data without touching the texture (the caller then calls `refreshImage` once); hidden layers can be edited this way. `compositeLookupAtExcluding(x , y , Layer[])` and `visualCompositeLookupAt(x , y , excluded , excludedSet)` leave a set of layers out. `cs.csss.editor.RegionLayerMode` (`ACTIVE_ONLY`, `ALL_UNLOCKED`) with `layersOf(artboard)`. Nothing uses the mode yet.
- **B, `PixelSelection`:** interface over `SelectionBox` (`begin`/`dragTo`/`end`, bounds, `contains`, `translate`, `set`, `render`, and a nullable `mask()` that a lasso will return). `SelectionOutline` holds the dashed outline drawing. `Select_AreaBrush` and `Editor.selectAreaSelection()` use the interface. `SubregionBrush` now drags a `SelectionBox`, so its preview is the Select Area dashed outline (owner-tested 2026-10-30).
- **C, `TransformMap` seam:** see the `TransformMap` bullet above. The brush's `quarterTurns` is now `angleSteps`, and it places nothing when `map.identity()`.
- **D, layer-set events:** `DeleteRegionEvent`, `PasteRegionEvent` and `TransformRegionEvent` have constructors taking `Layer[] layers` (hidden layers included; `null` means the active layer when the event runs, which is what the old constructors still do) and per-layer pixel grids `[layer][row][column]`, plus nullable masks (`[row][column]`; false positions are skipped on write and kept on source removal). Each event snapshots every layer at construction, writes with the A primitives and refreshes once per rectangle. On do and undo, a layer that left the artboard (layer-type deletion is not undoable) or was freed is skipped (`EventLayers.live`). Locked layers are left alone. The active-layer form still skips a hidden active layer on write, as `putColorsInImage` did. Nothing in the brush uses the layer-set forms yet. Harness: 36 checks (set delete/paste/transform, locked and hidden layers, masks, overlap, clipping, null grid, freed nonvisual layer, exact undo).
- **E, multi-slice `RegionClipboard`:** the clipboard holds one `Slice(type , visualOrdinal , colors , cells)` per copied layer (`type == null` is visual); the first slice (the active layer's when it was copied) is the primary slice behind all the old single-layer methods, so their behavior is unchanged. New: `copy(artboard , l , b , w , h , Layer[] layers , boolean[][] mask)` (hidden layers copy too, a mask nulls colors outside it and is kept in `mask()`), `colorsOf(artboard , layer , ...)`, `sliceCount()`, and `toLookups(Artboard target , Layer[] targets , CSSSProject project)`, which returns grids parallel to `targets` (nonvisual by layer type, visual by ordinal among the target's visual layers, each slice into its own palette; a one-slice clipboard fills only the active target, else the first compatible; a single target with no pairing takes the first visual slice). `canPasteInto(layer)` is true if any slice fits that kind of layer. The brush does not use the new methods yet. Harness: 59 checks in all.
- **F, brush wiring and the Layer mode option (owner-tested 2026-10-30):** `Select_AreaBrush.layerMode()` (`RegionLayerMode`, default `ACTIVE_ONLY`, chosen with two option rows in `BrushOptionsMenu` by double clicking the brush icon, saved in `user settings2` Stats as `RegionLayerMode`). `effectiveMode(project)` forces `ACTIVE_ONLY` in the palette editor. Lift records `liftedLayers` and a grid per layer (`lifted[layer][row][col]`), hides them with `compositeLookupAtExcluding`, scale/rotate maps every grid with the one `TransformMap`, and place pushes a layer-set `TransformRegionEvent` (the palette canvas keeps the legacy single-layer event). Copy/cut/delete use `layersOf(artboard)` once (cut shares the array); paste uses `clipboard.toLookups(floatingOver , targets , project)` and does nothing when no slice pairs (the paste keeps following the cursor). The palette editor paste path (`ImportToPaletteEvent`, primary slice) is untouched. `RegionPreview.stack` gives the grids the preview draws, one quad each, and `RegionClipboard.previewStack(project)` does the same for a floating paste (see "Preview blending" below). `editable()`: ACTIVE_ONLY unchanged; ALL_UNLOCKED needs at least one unlocked layer (hidden layers are fine). If a lifted layer is freed mid-session (layer type deleted) the session is abandoned. Harness: 71 checks in all (RegionPreview, previewLookups, mode names and `layersOf`); the brush's input and render paths are not headless-testable.
- **Lasso (owner-tested 2026-10-30, "perfect"):** `Select_AreaBrush.selectionShape()` (`SelectionShape` `RECTANGLE`/`LASSO`, two more option rows in `BrushOptionsMenu`, saved in `user settings2` as `SelectionShape`). `LassoSelection` makes a loop of **pixel corners** (`0..width`, `0..height`, clamped): a press snaps to the nearest corner, holding the button adds a straight line to the corner under the cursor whenever it changes, releasing **pauses** (`end()`), and pressing again on the same artboard carries on from the last point. A new point equal to an earlier one closes the loop from there (the lead-in before it is dropped), except: the last point again adds nothing, the point before the last takes the last back (retracing), and a loop whose points are all on one line backs up to that point. A pixel is selected if its center is inside the loop or on its edge (even-odd, so a crossing path leaves its overlap out); the fill is exact integer math (`fill`). Ctrl+Z takes back one point while a lasso is in progress (`Editor.undo` checks `Select_AreaBrush.lassoInProgress()` and posts `undoLassoPoint`), clears when the last point goes, and goes back to undoing events once the loop is closed. Escape discards an unclosed lasso; picking Rectangle in the menu does too. The closed selection has a `boolean[][] mask`, drawn as the mask boundary (`SelectionOutline.segments`, runs built once at close); an open lasso is drawn as a solid line with a rubber band to the corner under the cursor and boxes on the first and last points. The mask goes through `lift` (unselected cells stay put and visible), `TransformMap.apply(mask)`, the layer-set events (source and destination masks), the clipboard (`copy(... , mask)`), paste, and re-selection (`reselect` with `RegionMasks.clip`, so a placed or pasted shape stays a lasso). **It works on the palette editor canvas too:** with a mask the canvas uses the masked layer-set events (active layer only); without one it keeps the legacy events. A lasso copy pasted into the palette goes in as just its shape, and `ImportToPaletteEvent.findRemapped` skips source pixels outside it (`PasteRegionEvent.pastesAt`); `Editor.importSelectionInto` ("Copy Selection Here") masks the same way. Harness: 101 checks in all.
- **RotSprite rotation about a movable pivot (owner visual test closed, complete, 2026-10-30):** Ctrl+scroll turns the selection clockwise by the **rotation step** (menu: 90, 45, 15 or 5 degrees, default 15, saved as `RotationStep`); Ctrl+Shift+scroll turns by 1 degree. `Select_AreaBrush` keeps `angleDegrees` and `pendingAngleDegrees`. A **crosshair** (`PivotCrosshair`: circle and cross, fixed screen size) is drawn at the pivot whenever a selection is active (idle or transforming). **Right-pressing inside its circle (8 screen pixels) and dragging moves the pivot** (`draggingPivot`, snapped to the half-pixel grid, may leave the sprite and the artboard) instead of moving the contents; during a transform it re-applies the transform. The pivot starts at the center of the selection's bounds and is re-set whenever the selection changes (`syncPivot`), but follows arrow-key nudges. `RotSpriteMapBuilder` (the brush's `transformBuilder`, `SCShutDown`) does the work: `startTransforming` calls `prepare(width , height , RegionSignature.of(lifted , ...))` once, which runs `Scale2x.expand` three times on **source indices** (equality is by a signature of the lookups across every lifted layer, so layers stay registered; empty is just another value) and keeps the 8x index grid (`passes()` drops to 2, 1, 0 for big regions, limit 4 million indices); `build(TransformRequest)` then samples that grid once per destination pixel by undoing the rotation about the pivot and the scale about the center. Multiples of 90 degrees and scale alone go to `ExactMapBuilder` (bit-identical pixels as before). `TransformMapBuilder.build` now takes a `TransformRequest` (size, scale steps, degrees, max side, pivot in region-local pixels) plus default `prepare`/`release`, and `TransformMap` has `offsetX()/offsetY()`, so the brush places the result by `liftLeftX + map.offsetX()` instead of centering (for the default pivot the Exact builder gives the same position as the old `floorDiv` centering, checked for sizes 1 to 7). Scale steps now mean pixels added to the longer side of the **unrotated** region (same as before at quarter turns). After placing, a turned rectangle is re-selected as the mask of the cells it covers (`map.apply` of an all-true mask), so it can be turned again. `endSession` calls `transformBuilder.release()`. Harness: 130 checks in all.
- **Gotcha, `Position.moveTo` and odd sizes:** `Position.midX()/midY()` use integer division (`left + width / 2`), so `moveTo(centerX , centerY)` leaves a quad with an odd width or height half a pixel off its target. The Select Area preview therefore positions by its bottom left corner (`placePreview`, translating by `target - positions.leftX()/bottomY()`), which keeps it on pixel boundaries. Other `moveTo` users with odd-sized quads may have the same offset.
- **Preview blending (fixed 2026-10-30, owner visual test closed, complete, 2026-10-30):** the in-flight preview used to flatten the lifted layers into one grid by taking the first non-null pixel in rank order, ignoring alpha, so a higher layer's pixel (alpha 0 or translucent) hid the lower layers until release. Now each lifted visual layer is drawn as its own quad, lowest rank first, and the GPU blends them (`GL_BLEND` is on globally). `SelectionAreaRenders` (`cs.csss.editor`, `SCShutDown`) holds the quads and moves them all by their bottom left corner (`moveCornerTo`); `CSSSSelectingBrush.render` is now this type (the script-facing `newRender` wraps its single render in one). `RegionPreview.stack(layers , grids , active)` returns the grids bottom to top: hidden layers are skipped (they used to show while moving), a nonvisual active layer shows only itself. `RegionClipboard.previewStack(project)` and `previewPalette(project)` do the same for a floating paste (visual slices by descending ordinal; a nonvisual-primary clipboard now also gets the right palette). `RegionPreview.composite` and `previewLookups` are gone. **Remaining approximation:** layers that are not lifted but sit between lifted layers in rank (a locked layer in All Unlocked mode) draw under the moving layers in the preview, and the GPU blend can differ from the CPU compositor by about a shade; both are right once placed. Harness: 106 checks in all (stack order, hidden skipped, nonvisual, previewStack, quads placed exactly for odd sizes, freed).
- **Preview with nonvisual layers (fixed 2026-10-30, owner visual test closed, complete, 2026-10-30):** the preview was invisible in two ways once a nonvisual layer was active, and the lifted art stayed on the board. (1) `SelectionAreaRender.draw` used the layer's palette as is, but a data palette's cells hold values (32 bits, least significant byte first), so any value below 2^24 has alpha 0. It now draws `palette.displayed()`, as `Artboard.drawWithUnderlay` does, which also makes visual previews follow a shown alternate palette. It skips hide/show of the checkered background when `palette.hasDisplayPalette()`, since `showCheckeredBackground` would make the display palette's clear background cells opaque. (2) `RegionPreview.stack` showed only the active nonvisual layer, so in All Unlocked the lifted art was not drawn, and with no value in the selection nothing was. It now returns `RegionPreview.Quad(grid , palette)`: the non-hidden visual layers, then the active nonvisual layer if it is lifted and not hidden. A hidden active nonvisual layer is left out, and nonvisual layers that are not active are still not previewed. `RegionClipboard.previewStack` returns quads too and adds a nonvisual primary slice over the art; `previewPalette` is gone. (3) `Artboard.hideFromUnderlay(l , b , w , h , layers , mask)`, called at the end of `lift`, takes lifted visual layers out of the underlay, which is the texture the art is drawn from while a nonvisual layer is active. `refreshImage` restores it, on both cancel and place. The old harness missed (1) because it stored a nonvisual "value" with alpha 255. Harness: 57 checks using real values and `glReadPixels`, for both modes, visual and nonvisual active, the value inside and outside the selection, move and rotate, cancel, lasso mask, floating paste.

### Verification
- **Compile:** CLI `javac` against `libs/` (§2.2).
- **Headless harness** (§2.4):
  - 4-channel project with two layers: a 50%-alpha red pixel over an opaque blue one. Check the image texel's palette color is the expected blend, that hiding the top layer shows pure blue, and that showing it again shows the blend.
  - Erase the top pixel: the image shows blue. Undo: the blend comes back.
  - Move the rank so the translucent layer is lowest: the image shows blue.
  - *Done for Part 1 (all passing):*
    - blend values in 2-, 3- (no blend) and 4-channel projects, including three-layer stacks;
    - alpha-0 skipped but stored; locked layers composite; hidden layers ignored;
    - hide/show of either layer and `showAll*`; erase, delete-region and undo from either layer;
    - rank moves and their undo, including undo with a different layer active and moving a hidden layer;
    - Replace All and direct palette edits re-blending, plus undo;
    - checker-colored paint getting its own slot and surviving export hiding;
    - the hash index through put/pop/direct edits and duplicates;
    - a 400-blend stroke's undo popping every color, and the pop guard;
    - nonvisual switch, paint, hide/show and switching back.
  - Selection events: copy/paste, cut, delete, move, scale and rotate on known rectangles, with exact pixel counts and positions, plus undo/redo round trips.
  - Merge rule: moving a sparse selection over existing pixels leaves the pixels under its empty cells intact.
  - Rotating four times returns the original exactly.
- **Manual (owner, visual):**
  - Translucent strokes over other layers blend.
  - Hide/show, layer reorder, Replace All on a blended source color, save/reload, and export all keep the blend.
  - The selection workflow end to end, in both normal and `-mt` modes:
    - drag-select;
    - Ctrl+C, then Ctrl+V: the paste floats with the cursor, left-click places it, Escape cancels;
    - Ctrl+X;
    - Delete;
    - right-drag move;
    - Shift+scroll scale and Ctrl+scroll rotate, each committing on key release as one undo step.

## 7. Artboard Break Apart (implemented, visual testing closed, complete, 2026-10-30)

Cuts an artboard (usually an imported sprite sheet) into many new artboards.

**Status (2026-10-22):** implemented and passing the headless harness (109 checks). The owner has used it on a real sheet and it "works exactly as wanted". Per-group animations, group colors and animation name checks were added afterward (§12) and haven't been run through the harness or tested by the owner yet.

**Entry point:**
- Expand **Artboards** in the Project panel (`RHSPanel`) and click an artboard to make it active.
- The **Break Apart** button is on its own row under that artboard's Copy/Remove buttons (`Editor.startBreakApart` → `Engine.startBreakApart`).
- There's no hotkey and no menu-bar entry yet.
- Only one menu can be open at a time (`BreakApartMenu.isOpen()`). On a shallow copy, the copy's source is broken apart.

**Menu contents, top to bottom:**
- **One block per group:**
  - a "Group N" heading, with Remove Group when there's more than one group;
  - a Start combo (groups after the first);
  - X/Y Offset (every group since 2026-11-03), then an **Offset in Widths/Heights** checkbox;
  - **Select By Brush**, a checkbox that only one group can have ticked; the brush then adds and removes that group's selectors (see "Select By Brush");
  - since 2026-11-03, five two-column rows, toggle on the left and size on the right: **Rectangular | Width**, **Auto V Gap | Height**, then (only with Auto V Gap off) **blank | V Gap**, **Make Animation | H Gap**, **Add to Tile Set | Count**, **Create Tile Set | Columns** (Columns only when Rectangular is ticked; see "Rectangular groups");
  - the destination radios: a group has at most one, and pressing the chosen radio clears it, leaving the pieces loose. See "Tile set destinations" below. Under the rows is a name field (animation, new set) or a drop-down (existing set, or another group's new set), and a red line if the choice can't be used.
- The "Group N" heading is drawn in the group's color, which is also the color of its selectors in the preview.
- **Add Group** copies the last group (including its Make Animation setting), starting After Previous.
- **Copy N Previous Groups** (2026-10-29) is under Add Group, with a 1..group-count slider below it (hidden with one group). A press appends copies of the last N groups in order; the first copy starts After Previous and the rest keep their start modes. Animation names count up as with Add Group. For sheets that repeat one schema of groups per orientation. Not yet compiled or tested by the owner.
- Checkboxes: Skip Empty Selectors and Remove Source Artboard.
- A status line, in order of priority:
  - a red count of selectors off the source;
  - a red "Group N: ..." for the first animation name that can't be used;
  - otherwise the artboard count, with empties skipped.
- **Break Apart** (reads "Can't Break Apart" and does nothing when invalid) and **Cancel**.
- **Defaults on first open:** one group of 32×32 selectors (smaller on a small source), as many as fit. Later opens restore the last settings for this session.

### Decisions (owner)
- Mixed sprite sizes are handled with **groups**. Each group has its own count, width, height, horizontal gap and vertical gap. It starts at its own x/y offset, right after the previous group (same line), or on a new line below the previous group.
- **All layers** are copied (visual and nonvisual, ranks, hide state, active layer). Lines and shapes are not copied, and their pixels are excluded (`withdrawAllObjects`/`showAllObjects` around the copy).
- Selectors that run off the source are **red and block** the Break Apart button.
- Extras:
  - skip empty selectors (on by default);
  - remove the source artboard in the same undo step;
  - **one animation per group** (each group has its own Make Animation checkbox and name). A group's selectors are all one size, so the old rule that every selector must be one size is gone;
  - remember the last settings for the session (static fields in the menu). Animation names aren't remembered; they're rebuilt from the defaults on each open.
- **Group colors:** cyan, yellow, magenta, green, orange, blue, purple, repeating (`BreakApartRender.groupColor`). Red and gray are left out because they mean off-source and empty.
- **Animation names:**
  - Group 1 defaults to `<source> Animation 1`. Each later group defaults to the previous group's *current* name with its ending number counted up (`Walk 3` → `Walk 4`), or with ` 2` added if it doesn't end in a space and a number (`Walk` → `Walk 2`). See `BreakApartMenu.nextAnimationName`.
  - A ticked group's name can't be empty, the name of an animation already in the project, or the same as an earlier group's. Any of these **disables Break Apart**. The owner asked for a warning; blocking was my choice and was flagged to them (`BreakApartMenu.animationNameProblems`).

### Tile set destinations (2026-11-01)
The owner's rule: artboards shouldn't make up both animations and tile set tiles, so `Group.makeAnimation` became `Group.destination`, a `BreakApartLayout.Destination`.
- **Add to Tile Set** shows a drop-down of the sets that accept the group's size under `TileRules.acceptsTileSize`. Empty sets accept any size. If two groups choose a set that's empty now, the first one's size counts as its base for the later group's check (`BreakApartMenu.tileSetFits`).
- **Create Tile Set** shows a name field, defaulting to `<source> Tile Set 1` and counting up like animation names. A name can't be blank, an existing set's, or an earlier group's new set's.
- **Any problem disables Break Apart**, as with animation names. A chosen set stays chosen if the size stops fitting, so stepping through sizes doesn't lose it; a red line says it doesn't fit. A set removed while the menu is open is dropped from the choice.
- **Add Group and Copy Previous Groups** keep the chosen set. Chosen sets and names aren't remembered between opens; the radio is.
- **For one new set with several tile sizes (2026-11-03):** Add to Tile Set's drop-down also lists **"Group N's Tile Set"** for every other group with Create Tile Set chosen, earlier or later (owner's choice). Choosing one sets `DestinationFields.newSet` to the creator's fields; at most one of `tileSet` and `newSet` is set.
  - **Base size:** tiles go in by group order, so the first group, creator or joiner, that adds to a new set gives its base. `BreakApartMenu.fits` / `addsTo` apply that rule to existing sets and new ones alike. A creator that doesn't fit an earlier joiner gets a red "Group N adds to this set first…" line.
  - **When the creator changes:** a joiner keeps its choice when the creator switches to another radio, and shows "Group N no longer creates a tile set." Removing the creator clears the choice. Copy Previous Groups maps a copied joiner onto the copy of its creator when both are copied together, so a repeated schema makes its own sets.
  - **`GroupOutput.addToNewSetOf(group)`** (a new record component, `newTileSetOfGroup`, which is -1 otherwise). `BreakApartEvent.makeTileEvents` now **creates every new set first**, if it gets any pieces from its creator or a joiner, then adds tiles in group order. Undo still runs the events in reverse.
- **`BreakApartEvent`** takes a `GroupOutput` per group. The first `_do` makes `CreateTileSetEvent`s and `AddTileEvent`s one at a time, since each records what the last left. Redo runs the same ones, undo runs them in reverse **before** the pieces are removed, because `removeArtboard` would otherwise take tiles out of their sets itself.
- A group with no pieces (all skipped as empty) creates no set.
- **Known limit:** the menu's size check assumes every group makes pieces. If skipping an empty first group leaves a different piece setting an empty set's base (32 empty, then 96, then 64), a piece that no longer fits stays a loose artboard, without a message.
- **Tested** by a temporary harness (57 checks) covering the event's undo and redo, and clicks injected into the real menu's radios, drop-down and Break Apart button. The window captures were inspected. Typing into the name field wasn't exercised; its buffers were set directly.

**Verification of shared new sets (2026-11-03):** `BreakLaunch` (111 checks) covers:
- the event with three groups joining one new set (a 24-pixel group is left out of a 16-based set), undo and redo;
- a joiner before its creator setting the base size;
- an empty creator still making its set for a joiner, and no set when nothing has art;
- the menu's problems for a misfit, a creator that doesn't fit an earlier joiner, and a creator that stopped creating;
- the copy remap;
- injected clicks that opened the drop-down, picked "Group 2's Tile Set" and gave no problem.

Removing a creator by its button wasn't clicked.

**Owner's visual tests (shared sets; closed, complete):** set Group 1 to Create Tile Set and Groups 2 and 3 to Add to Tile Set. Their drop-downs list "Group 1's Tile Set"; choose it in both and Break Apart. One new set holds all three groups' tiles in the Tile Sets panel; undo and redo. Make a joiner's size not fit and check the red line. Switch Group 1 to another radio: the joiners say it no longer creates a set; switch it back. Remove Group 1: the joiners go back to "Choose a Tile Set". Check the new rows line up and V Gap appears under Auto V Gap when unticked.

**Owner's visual tests (closed, complete):** on a sheet, try each radio and see the field under it change, and press the chosen one to clear it. In the Add to Tile Set drop-down, check that a set of the wrong size is missing, and that changing Width to a size that doesn't fit gives a red line and "Can't Break Apart". Break apart into a new set and an existing one, check them in the Tile Sets panel, then undo and redo.

### Layout rules (`cs.csss.editor.BreakApartLayout`, pure Java)
- Coordinates are from the **top left** of the source, with y down. `Selector.bottomY(sourceHeight)` converts to artboard indices.
- Selectors go left to right with the group's H gap. If a selector would cross the right edge (and isn't already at the line start), it is line-fed to the line start x. The new line's top is the lowest bottom of the current line plus the V gap.
- **Auto V gap:** every group inherits the previous group's effective V gap; the first group's is 0. *(Until 2026-11-03 an offset group used its own y offset as the gap, so Y Offset also spaced its lines. The owner reported that as a bug: Y Offset only moves the boxes.)*
- The first group is always treated as an offset group.
- A selector is invalid if it crosses any edge of the source. Before 2026-11-03 only the right and bottom edges could be crossed, since offsets couldn't be negative.
- **Offsets (2026-11-03):** every group's start place, from its Start mode, is moved by its offset (see "Offsets on every group").

### Select By Brush (2026-11-03, revised the same day)
**Owner's decisions:**
- **Select By Brush** is a plain checkbox, and ticking it on one group unticks every other group. It says which group the brush edits.
- A brushed group still lays out from **all** its settings (Start, Count, gaps, Rectangular, Columns, all shown). The brush edits on top of that: clicking one of the group's selectors removes it, whether the settings made it or the brush added it, and clicking a cell with no selector of the group adds one. **Dragging paints**, and the stroke's first cell decides whether it adds or removes.
- **Edits keep applying after unticking**, so several groups can each carry their own edits (`Group.added`, `Group.removed`).
- **Added selectors land on the group's own grid:** cell (0, 0) is the group's first selector (after Start and offset), stepping Width + H Gap across and Height + effective V Gap down. `compute` sets `gridX`, `gridTop`, `gridStepX` and `gridStepY` on the group each time it runs; `rowAt` and `columnAt` turn pixels into cells.
- **A brushed group's selectors are in reading order** (top, then left) once it has any edits. That's the frame order for Make Animation.
- The brush is transient, with no undo.
- (The first version, earlier the same day, had independent brush-only groups with hidden settings and a Brushing radio. The owner replaced it with this.)

**Decisions made by the implementer, told to the owner:**
- **Later groups lay out from what the settings make, not from the edits,** so nothing moves while you brush. `compute` keeps After Previous's `lastRight` and the other running state from the settings' placements, and applies the edits at the end of each group (`applyBrushEdits`).
- **Only cells that change are recorded:** removing records a cell only if a selector of the group is there, and adding only if none is. A removed cell is given back by adding it again, and an added cell the settings later fill isn't doubled.
- **Cells are matched by grid position** (`floorDiv` from the first selector). For a wrapping group started After Previous mid-line, later lines start at the line start, which may not fall on the first line's grid. Removals there still match each selector's own cell, but added cells line up with the first line.
- **Copies keep the edits, not the tick.** Remembered settings keep edits for the session. On another sheet, edits outside it go red.
- **The brush itself:** `Select_SelectorBrush` (`Editor.theSelectSelectorBrush`) is modeled on `Place_TileBrush`. It's stateful, `canUse` is false, and it calls the menu through `BreakApartBrushTarget` (`press`, `drag`, `hover`) from its update.
  - The menu starts it with `Editor.beginBreakApartBrush(menu)` while a group is ticked, and stops it with `endBreakApartBrush()` when none is or when the menu closes. That brings back the previous brush, or the pencil.
  - While it's on, `setBrushTo` refuses other brushes and the animation and tile set panels can't be opened (begin closes them). `findCurrentArtboard` skips it, and `brushAllowed` allows it in any mode while the menu uses it.
  - It isn't in the brush strip, which would need icon assets.
  - **Hover outline:** a 2.5 px outline in the group's color on the cell under the cursor (`BreakApartRender.hover`), replaced only when the cell changes, with no per-frame allocation. `drag` makes a `Cell` only when the cell changes.

**Verification:** `BreakLaunch` passes 143 checks with the brush run (`-DbrushClick=1 -Dclicks=410,271;410,657`):
- layout: removed and added cells, reading order, the grid with gaps, no doubling, a moved group's grid, negative cells, `hasSelectorIn`, copies, and an off-sheet edit going red;
- later After Previous, Beside Previous and New Row groups unmoved by edits;
- real clicks on two checkboxes: the second unticks the first, other brushes and the tile set panel are refused;
- press on a settings selector removes it and a drag over empty cells records nothing; press on a removed cell gives it back and the drag adds; press on an added selector takes it away;
- hover, edits still applying after unticking, and the brush coming back on untick and on close.

The capture showed every field on a ticked group and no Brushing radio. **The leak report wasn't reached:** since 2026-11-03 every harness that shuts down, including the older `TileExit`, aborts in STEEL Core's final shutdown (see §18 "Open issues").

**Owner's visual tests (closed, complete):** set up a group with its fields, tick Select By Brush, click one of its selectors (it disappears) and click it again (it's back). Click past the group's last selector, gaps included, and the new selector lines up with the others. Drag to add or remove many. Tick another group: the first unticks and keeps its edits. Change Count or the gaps and see the edits follow the grid. Make Animation gives reading order. Break Apart, undo, redo. Untick, or close the menu, and the previous brush comes back.

### Offsets on every group (2026-11-03)
**Owner's decisions:** every group has X/Y Offset, and the Start mode gives only the **starting place**: the sheet's top left for At Offset, otherwise where After Previous, Beside Previous or New Row put it. The offset then moves every selector of the group from there. A per-group checkbox, **Offset in Widths/Heights**, switches the units: one X unit is Width + H Gap, one Y unit is Height + the group's effective V Gap (inherited when Auto V Gap is on). Toggling it converts the numbers so the group doesn't move, with pixels rounded to the nearest unit. Offsets can be negative, and selectors left of or above the sheet go red and block.

**Decisions made by the implementer, told to the owner:**
- A wrapping group that feeds to the line start feeds to the line start **plus** its X offset, so the whole group moves.
- A group that starts a row (At Offset or New Row) sets the row's left to where it actually is, so a later New Row lines up under the moved group. This is what At Offset's x already did.
- **Add Group / Copy Previous Groups:** the first copy gets a 0 offset when the copied group started At Offset (its numbers were a sheet position). Copies of relative groups keep their offsets, so a repeated schema keeps its nudges.
- Changing a group's Start mode keeps its offset numbers; they're on screen.
- `Group.offsetPixelsX()`/`offsetPixelsY(gap)` give pixels, `Group.offsetInSizes(boolean , gap)` converts, and `BreakApartLayout.effectiveVerticalGap(groups , index)` is the gap rule `compute` uses, for the menu's conversion.

**Verification:** `BreakLaunch` (below) passes 95 checks. Its offset checks cover every Start mode, units with gaps and an inherited gap, wrapping with an offset, a moved New Row setting the next row's left, negative offsets, conversion round trips and rounding, and the gap helper agreeing with `compute`. In the real menu, an injected click on Group 2's checkbox turned 16 px into 1 unit with the preview unchanged, and the copy rule was called through reflection.

**Owner's visual tests (closed, complete):** set an offset on a group of each Start mode in pixels, then tick Offset in Widths/Heights. The preview mustn't move, and the numbers become units. Step the units and the group should move by whole cells, gaps included. Set a negative offset that pushes a group off the sheet's left or top: it goes red. Press Add Group under an At Offset group with an offset: the new group starts beside or after it with 0 offset.

### Rectangular groups (2026-11-01)
**Owner's decisions:**
- A group has **Rectangular** and **Columns**, and keeps Count, so the last row can be partial (Columns 4, Count 7 makes rows of 4 and 3).
- Reaching the right edge before the columns run out **doesn't feed early**. Those selectors go red and block Break Apart, because feeding would change the rectangle's shape.
- The new Start mode **Beside Previous** puts a group on the previous group's **top row**, to the right of its widest row, after this group's H Gap. Chaining it keeps a whole set of groups on one row. After Previous couldn't do this: it lands on the previous group's last row.
- **New Row** after a set started by a rectangular group goes **right below that first group** (its bottom plus the V Gap), at the set's left edge (`lineStartX`, which rectangular and Beside Previous groups don't change). Changed 2026-11-03: it used to go below everything in the set, which left the space under a short first group, beside taller ones, unreachable. A row started by a group that isn't rectangular still goes below everything (`lineBottom`). In `compute`, a group starts a row when it starts At Offset or New Row (`rowFirstGroup`, `rowFirstBottom`).
- **Don't Copy Overlapping Groups** (2026-11-03): a checkbox under Skip Empty Selectors, shown only while some selector overlaps one of an earlier group. When ticked, those selectors make no artboards and disappear from the preview. The setting is remembered for the session and kept while the checkbox is hidden.
  - `BreakApartLayout.overlapsEarlierGroup` checks selectors in order against earlier groups' **kept** selectors, so one overlapping only a dropped selector stays. Touching isn't overlapping, and selectors of the same group are never compared. These two rules were the implementer's choice.
  - The menu filters the list before the preview and the event (`selectorsToBreak`), so the event is unchanged. Dropped selectors don't count as red, and the pieces are numbered without them.
  - **Mixed rows:** a rectangular group followed After Previous by a group that wraps fills the lines under the rectangle, and a New Row then overlaps those lines. Drop overlaps, or use At Offset.

**Decisions made by the implementer, told to the owner:**
- A rectangular group's rows always return to the x where the group started, whichever Start mode it uses. So does a group that isn't rectangular but starts Beside Previous, which still feeds at the right edge.
- Rows of these groups feed under their own height, not under `lineBottom`, or a group beside a taller one would jump below it. `lineBottom` keeps the set's bottom for New Row.
- The widest row is measured from the selectors actually made, not from Columns, so a group of 2 with Columns 4 leaves no empty space beside it.
- **Add Group** and the first copy of **Copy N Previous Groups** start Beside Previous when the copied group is rectangular, otherwise After Previous as before.
- Columns starts at 1 and is kept while Rectangular is off.
- Groups that aren't rectangular and don't start Beside Previous lay out exactly as before.

**Verification:** `BreakLaunch`, in `C:/Users/littl/AppData/Local/Temp/claude/C--Users-littl-OneDrive-Desktop-Programming-Eclipse-Workspace-2026-7-CS-Sprite-Studio/36086fe7-6a07-4d8c-b0ef-51dcc46790fd/scratchpad/break/` (run with the `tile/run.sh` from §20, `HARNESS=` that folder), passes 72 checks: 63 on the layout and overlaps (old behaviors, the Y Offset fix, New Row under the first rectangle, kept-only overlap chains), 3 on the real menu (it finds the overlap, the preview goes from 9 selectors to 8 when the setting is set through reflection; the checkbox itself sits below the visible part of the menu in the capture and wasn't clicked), and 6 on `BreakApartEvent` over rectangular selectors (artboard counts and sizes, undo, redo, skip empty). It then opened the real menu and clicked Columns, Rectangular and the Start combo. The captures were inspected, and shutdown reported no leaks. Pressing Add Group, Copy Previous Groups and the menu's Break Apart button with rectangular groups wasn't exercised, and neither was choosing an item in the combo.

**Owner's visual tests (closed, complete):** on a sheet, tick Rectangular on Group 1 and set Columns and Count: rows stop at Columns and return to the group's left, with a partial last row. Raise Columns past the right edge: those selectors go red and the button reads "Can't Break Apart". Press Add Group: the new group starts Beside Previous on Group 1's top row, and extends downward. Add a taller third group beside it, then a New Row group, which should land right under Group 1 at the set's left, even where it then overlaps the taller group. "Don't Copy Overlapping Groups" should appear under Skip Empty Selectors; tick it and the overlapping selectors leave the preview and the count, untick it and they come back. Make the layout overlap-free and the checkbox disappears. Check H Gap and V Gap, then Break Apart and check the pieces, undo and redo. Reopen the menu: Rectangular, Columns and the start modes are remembered. Also try a sheet with no rectangular groups and confirm it looks as it did.

### Files
- `editor/BreakApartLayout.java`: `Group` (with `makeAnimation`), `StartMode`, `Selector` (with the index of the `group` that made it), the immutable `Preview` record, and `compute`.
- `ui/menus/BreakApartMenu.java`: a `Dialogue` built with `attachedLayout` and raw Nuklear. Property names start with `#` so every group can reuse them. It publishes a new `Preview` to the editor only when the selectors or the skip-empty flag change.
- `editor/BreakApartRender.java`, owned by `Editor`: draws the selectors (group color = becomes an artboard, gray = empty and skipped, red = off the source) after the selecting-brush bounder. Emptiness is computed on the render thread once per `Preview`. The menu reads the count back for its status line.
- `editor/event/BreakApartEvent.java` is one undo step:
  - It takes a list of animation names, one per group, with `null` for groups that make none.
  - The first `_do` calls `CSSSProject.breakApart` and sorts the pieces by group. For each group with a name and at least one piece it calls `createAnimation` + `appendArtboardToAnimation`. Optionally it runs an inner `RemoveArtboardEvent` (built at first `_do`).
  - `animations()` (formerly `animation()`) returns each group's animation, or `null`.
  - Redo re-adds the same objects.
  - Undo reverses all of it; `CSSSProject.removeAnimation` puts the frames back to loose before the pieces are removed.
  - It is registered with both shutdown flags. An `applied` flag decides what `shutDown` frees: the removed source while done, the pieces while undone.
- `Artboard.copyRegion` (modeled on `deepCopy`), `Artboard.regionIsEmpty`, and the shared `matchVisualLayerRanks` helper.
- `CSSSProject`:
  - `breakApart` names pieces `"<source> <selector number>"`, made unique, without rearranging. Its result lines up with the regions, with `null` for each region skipped as empty, so the event can tell which group made each piece.
  - `removeAnimation(Animation)`: `deleteAnimation` now delegates to it.
  - `addAnimation` is now public.

### Verification
- The headless harness passes 109 checks:
  - layout math (wrap, max-height lines, all three start modes, auto gap inheritance, edge validity);
  - the event (y-flip pixel copy on visual and nonvisual layers, skip empty, names, hide/rank/active kept, textures, undo/redo, remove source and make animation with undo/redo, and freeing on shutdown).
- **Manual (owner, visual), normal and `-mt`:**
  - live preview while editing every field;
  - wrap at the right edge;
  - mixed-size groups with each start mode;
  - red selectors disabling the button;
  - resulting artboards and their layers;
  - undo/redo;
  - remove source;
  - make animation;
  - remembered settings on reopen.

### Known limits and ideas
- Preview rectangles have no number labels (NanoVG text in world coordinates is untested). Selector numbers run in layout order, and the artboard names use them.
- Layer **lock** state is not copied (`deepCopy` doesn't copy it either). Lines, shapes and vector text are not copied.
- New artboards are loose and placed by `arrangeArtboards`. With Remove Source on, the first piece becomes the current artboard only if none is current.
- Two groups' animations, or an animation and an existing one, can't share a name (the menu blocks it). `createAnimation` itself doesn't check names.
- Large sheets: emptiness is checked per pixel on the render thread whenever the selectors change, which is fine for typical sheets but untested on very large ones.
- **Possible follow-ups:**
  - a hotkey or menu-bar entry;
  - "fit count to sheet" and "auto-detect sprites" buttons;
  - per-selector nudging;
  - showing selector numbers.

---

## 8. Text: rasterized text in artboards and floating notes (implemented, visual testing closed, complete, 2026-10-30)

Text is typed in a dialog, rasterized to hard-edged pixels, and then either **pasted into an artboard** (it becomes pixels of the active layer) or placed as a **text note**. A note floats at a fixed world position outside the artboards and is part of exported images. This replaces the unfinished NanoVG `VectorText` idea. The old `VectorText`, `VectorTextMenu`, `Engine.startAddText` and the commented-out RHSPanel "Text Boxes" block were left in place at first (owner's decision); on 2026-12-12 the owner had the vector text removed (§25).

### Decisions (owner)
- **Rasterizer: stb_truetype** (`lwjgl-stb`, already in `libs/` and readable through STEEL Core's module), not NanoVG. It runs on the CPU on any thread, needs no GPU read-back, and the harness can test it.
- **Notes keep a fixed world position.** `arrangeArtboards` never moves them, so a rearrange can leave a note overlapping artboards.
- **Notes stay editable.** They store their `TextSettings` and rasterize again when edited. Text pasted into an artboard is plain pixels.

### How it works
- **`cs.csss.engine.TextRasterizer.THE_RASTERIZER`:**
  - Loads every `.ttf`/`.otf` in `assets/fonts` the first time it's needed. Fonts are named by file name without the extension, and that name is what gets saved.
  - `rasterize(TextSettings)` returns `boolean[][]` indexed `[row][col]` from the **bottom left**, cropped to the inked pixels, or `null` when nothing is inked. Coverage at or above `cutoff` counts as a pixel.
  - It is synchronized and freed in `Engine.shutDown`.
- **`cs.csss.engine.TextSettings`** (record): text, font, size in px, color as `0xRRGGBBAA`, line spacing, alignment and cutoff.
  - `colorFor(channels)` gives the color in a palette's format: gray+alpha for 2 channels, red as gray for 1.
  - `colorOf(pixel , channels)` reverses it.
- **Dialog, `cs.csss.ui.menus.TextMenu`:**
  - Opened from **Edit → Add Text** (`FilePanel`, only shown with a project open), or from the Project panel's **Text Notes** section (**Add Text**, or **Edit** on a note).
  - It goes through `Editor.startTextMenu()` / `startEditTextNote(note)`, which call `Engine.startTextMenu(note)`. Only one can be open at a time.
  - It re-rasterizes when a setting changes. The live preview is an `nk_image_id` of a nearest-filtered texture built on the render thread; the previous texture is freed one change late because Nuklear may still be drawing it.
  - Settings other than the text are remembered for the session.
- **Place in Artboard:**
  - `Editor.floatIntoArtboard(colors)` puts the pixels in the clipboard (`RegionClipboard.setVisual`), switches to the Select Area brush and calls `Select_AreaBrush.floatClipboard()`. That sets a flag, and the brush's next update starts a normal floating paste.
  - From there it is the existing paste: left-click places it with `PasteRegionEvent`, and Escape cancels.
  - **Side effect:** it replaces the clipboard contents, so Ctrl+V pastes the text again.
- **Notes:**
  - **`cs.csss.project.TextNote`:** settings, integer `leftX`/`bottomY`, `hidden`, and the pixels. Its RGBA texture and VAO are rebuilt lazily on the render thread when the pixels change (`dirty`).
  - **Storage:** `CSSSProject.textNotes` is a `CopyOnWriteArrayList`, because the UI iterates it while the render thread changes it.
  - **Drawing:** `renderTextNotes(projection , view)` draws notes after the artboards. The engine calls it through `Editor.renderTextNotes`, which also draws a note being placed.
  - **Placing:** `cs.csss.editor.TextNotePlacer` (owned by `Editor`) makes a new note, or a moved one, follow the cursor.
    - Left-click pushes `AddTextNoteEvent` or `MoveTextNoteEvent`, and Escape cancels.
    - While it is active, `Editor.update` skips the brush entirely, so the click only places.
    - Brush changes, undo and redo cancel it.
  - **Events:**
    - `AddTextNoteEvent` (shut down on removal from **redo**) and `RemoveTextNoteEvent` (on removal from **undo**) free the note only if it's no longer in the project.
    - `EditTextNoteEvent`, `MoveTextNoteEvent` and `HideTextNoteEvent` swap state.
  - **Project panel:** the Text Notes section lists notes by the first 16 characters. The selected note shows Edit, Move, Hide/Show and Delete.
- **Export (`ProjectExporter`):**
  - The image bounds come from `CSSSProject.getExportBounds()`: the artboards plus every note that isn't hidden. `getProjectSizeAndPositions()` (used by `CTSAFile`) still covers artboards only.
  - Notes are drawn into the **visual** image only (the exporter's `renderTextNotes` flag), not into nonvisual layer images or `.ctsa` animations.
  - For index export, `TextNote.beginExportingLookups(palette)` swaps in a texture whose RG channels hold the note color's palette lookup, then `endExportingLookups()` restores the color texture.
  - Hidden notes are never exported; the "export hidden layers" option doesn't apply to them.
- **Saving (`CTSP2File`):**
  - `FILE_VERSION` is now **20261022**. A trailing chunk stores, per note: text, font, size, color, line spacing, alignment ordinal, cutoff, leftX, bottomY and hidden.
  - Files at `NO_TEXT_NOTES_FILE_VERSION` (20240401) still load, with no notes.
  - On load, a missing font falls back to the first available font and logs it; a note that rasterizes to nothing is skipped.

### Verification
- **Harness:** **233 checks** in all. 163 were there when this section was written: the 109 from earlier sessions, 51 for text, and 3 that save and reload the two-layer harness project to cover the `CTSPFile` fix in §4. Since then, 22 came with the §4 bug pass and 48 with the §4 animation export checks. The text checks cover:
  - rasterizer: every font, newline height, cutoff, bottom-left row order, alignment, empty text, unknown font;
  - embedding: pixel count and color, undo;
  - note events and their undo/redo, and shutdown ownership;
  - export bounds, including hidden notes;
  - GPU draws as colors and as lookups;
  - a save/load round trip (in a one-layer project, written before the §4 save fix) and loading an old-version file.
- **Not covered by the harness:** the dialog, the preview image, cursor placement, the panel section, the editor and export rendering. These were left to the owner's visual test, which is closed, complete (2026-10-30).

### Known limits and ideas
- **Size:** text is rasterized with `stbtt_ScaleForPixelHeight(size)`. Pixel fonts are only crisp at sizes where their grid lines up (their native size or multiples of it). Raise the cutoff to drop half-covered edge pixels.
- **Palette:** embedded text and index export add the text color to the visual palette (`putOrGetColors`) outside undo, like other palette growth (§3.4).
- **Overlap:** notes draw over artboards in the editor and in export. A note dropped on an artboard covers it in the exported image.
- **Possible follow-ups:**
  - clicking a note on the canvas to select or drag it;
  - an outline or shadow option;
  - "embed this note into the artboard under it";
  - a hotkey.

---

## 9. Python scripting (Jython): the scripting API (cleanup 2026-12-04)

Scripts are Python 2.7 run by Jython, which ships inside Sprite Studio (jep would need Python on the user's machine). They call Sprite Studio's Java classes directly; that is deliberate and stays. On 2026-12-04 the contract around it was cleaned up, breaking old scripts (nobody uploads to the Workshop yet). The 2026-10-22 drift review this replaces fixed `Artboards.region`, palette `valueScale`, undo through `getRegionOfLayerPixels`/`replace`, and similar; those lessons are folded in below.

**Owner's decisions (2026-12-04):**
- Clean up the direct-Java approach rather than add a facade.
- Four script types; simple and modifying brushes merged; palette scripts removed.
- Selecting brush scripts replaced by reading the Select Area selection.
- NVQ and tiles are **off limits**: they follow external specifications (NVQ, STEEL's Tiles), so scripts aren't given ways to edit their data.
- Palette cells, animations, shapes, lines and text notes stay reachable as plain Java, with no extra work for them.
- Every script declares `scriptApiVersion`.

### The contract
| Type | Folder | Module variables | Function named after the file receives | It returns |
|---|---|---|---|---|
| Artboard | `artboards` | `scriptApiVersion`; optional `takesArguments`, `argumentDialogueText` | `(artboard , editor)`, plus a Java `List<String>` of arguments if `takesArguments` | a `CSSSEvent` subclass, or `None` for nothing to do |
| Project | `projects` | `scriptApiVersion` | `(project , editor)` | a `CSSSEvent` subclass, or `None` |
| Brush | `brushes` | `scriptApiVersion`; optional `tooltip`, `stateful` | `(tooltip , stateful)` | a `CSSSBrush` or `CSSSModifyingBrush` subclass (the second has a radius) |
| Exporter | `exporters` | `scriptApiVersion` | `export(filepath , pixelData , width , height , channels)`, whatever the file's name | nothing |

- **Version:** `ScriptApi.VERSION` is 1. A script with no `scriptApiVersion`, or another value, is refused with a notification naming the version. **Raise `VERSION` with any change that breaks scripts.**
- **Events:** the render and transient flags come from the event's own `CSSSEvent` constructor (Jython idiom: `super(MyEvent , self).__init__(True , False)`). The `isRenderEvent`/`isTransientEvent` module variables are gone. A transient event still defines `undo()`. An event holding native memory extends `CSSSMemoryEvent` and defines `shutDown()`/`isFreed()`; it is shut down like built-in ones.
- **Selection:** scripts read `editor.selectAreaSelection()` (`PixelSelection`: `active()`, `artboard()`, `leftX/bottomY/width/height`, `mask()` with `null` meaning the full rectangle, indexed `[row][column]` from the bounds' bottom left). The Select Area outline stays drawn while the Script Brush is current (`Select_AreaBrush.renderSelectionOutline`).
- **Arguments:** split on runs of whitespace; double quotes group words (`ScriptApi.splitArguments`).
- **Exporters:** the path has no extension (the script adds its own; the export list gets `""` as its extension). `pixelData` is the script's own `duplicate()` of the download, because exporters run at the same time on one buffer and a script's `get()` used to move the shared position. Rows come bottom first, as read from the GPU.
- **Nonvisual layers:** Run Artboard/Project Script are refused while a nonvisual layer is active (`Editor.refuseScriptsOnNonvisualLayers`); the script brush already was, through `brushAllowed`. `module-info` no longer exports `cs.csss.project.nvq`, so Jython can load its classes but sees no members (the harness's probe gets "java.lang.Object(): expected 0 args"). The NVQ and STEEL's Tiles libraries' own exported packages are left alone: off limits means not supported, not impossible.
- **Create New Script** (Edit menu) writes `ScriptApi.template(type , name)`: a working script of the type that already declares the version.
- Script files are **CRLF**. The example scripts (`__ExampleArtboardScript` is the main reference, then `__ExampleProjectScript`, `__SimpleBrush`, `__DiagonalBrush`, and `ExportRaw` for exporters) document all of this for script authors.

### How it runs (`cs.csss.editor`)
- **`JythonScriptExecutor`** (`SCShutDown`, owned by `Editor`, freed in `Editor.shutDown`): keeps one `PythonInterpreter` per script **by absolute path** (a local and a Workshop script can share a file name), runs the module once, and loads it again when the file's `lastModified` changes, so hot reloading works without `-d`. Module state lasts until then. `load` is `synchronized` because exporters load from the export thread pool. Methods: `runArtboardScript(editor , file)`, `runProjectScript(editor , file)`, `brush(file)`, `exporter(file)`.
- **`ScriptEvent`** (`editor.event`, extends `CSSSMemoryEvent`) wraps every event a script makes, including script brushes' events (`Editor.editArtboardOnControls`). It copies the wrapped event's flags, catches errors in `_do`/`undo`/`shutDown`, skips `undo` after a failed `_do`, and forwards `shutDown` only to a wrapped `CSSSMemoryEvent` (using its `shutDownCases`). `RunScriptEvent2` and the `*ScriptMeta` records are gone.
- **`ScriptErrors`**: errors are recorded from any thread and shown by `Editor.update` (`showScriptErrors`, last in `update`) through `Engine.startNotification`, with the end of the traceback (`ScriptApi.shorten`: last 14 lines, 110 characters each). The whole traceback goes to the log. A script brush that raises in `update`, `canUse` or `use` is reported once and replaced by the pencil (`scriptBrushFailed`); built-in brushes keep their old behavior (logged with `-d`, otherwise thrown).
- **The Script Brush:** `Editor.theScriptBrush()` / `chooseScriptBrush(File)` / `scriptBrushFileName()`, one strip entry (`BrushStrip.SCRIPT`, icon `script`) and one hotkey (J). Choosing another script calls `CSSSBrush.forget` on the old brush, so the static brush list no longer grows. `BrushOptionsMenu` shows Radius when the brush is a `CSSSModifyingBrush`, as it does for any brush.
- **`CSSSSelectingBrush` is gone.** Its static preview (`render`, `renderSelectionRegion`, `resetRender`) moved into `Select_AreaBrush`, which now extends `CSSSBrush` directly. `SelectionAreaRenders` stays (Select Area's preview) and so does `SelectionAreaBounder` (the modifying brush square).
- **Removed:** palette scripts (Run Palette Script, `registerPaletteScript`/`getPalette`; `ColorPalette` stays for the suggested colors), the Modifying (K) and Selecting (L) script hotkeys (L was also Lines'), the `modifying_script`/`selecting_script` icons in every set and in `dev assets/make_icons.py`, the old `ScriptingUtils` (`ScriptingUtils2` stays), and the bundled `simple brushes`, `modifying brushes`, `selecting brushes` and `palettes` folders.
- **Bundled scripts:** `artboards/` GrayGradient, ColoredGradient (no longer fails in 1 and 2 channel projects; now undoable), Mandelbrot (argument optional, default 1000; colors via modular `pow`, where `Math.pow(i , i)` overflowed), GradientSelection and SelectionToArtboard (from the old selecting brushes; they read the selection and return `None` without one), `__ExampleArtboardScript`; `brushes/` `__SimpleBrush`, `__DiagonalBrush`; `projects/__ExampleProjectScript`; `exporters/ExportRaw` (writes `<path>.raw`). All declare version 1, and the gradients write channels by count.
- **Workshop:** four upload types (`EditWorkshopItemMenu`); tags come from `ScriptType.asTagName` plus `ScriptApi.VERSION_TAG`. The upload flow was reworked on 2026-12-10; see §22, which also replaces the old advice about `program/workshop/creations` and `backups` (delete them only after the old items are replaced).

### Harness
`ScriptLaunch`, in this session's scratchpad (`C:/Users/littl/AppData/Local/Temp/claude/s/687911190383/scratchpad/harness/`, with `run.sh <project root>`, which compiles against the scratch build in `../classes`, backs up and restores `program/user settings2`, and runs with `-ea`). It writes its own test scripts to `harness/tmpscripts`. **80 of 80 pass**, without `-d`:
- the argument splitter; every template loads, and the artboard, brush and exporter templates run;
- GrayGradient, ColoredGradient: paint every pixel, undo restores the layer exactly, redo repeats it; a script event's flags come from its constructor;
- Mandelbrot with and without an argument; the example artboard script;
- GradientSelection with no selection (nothing pushed, no error), a selection on another artboard, a rectangle (exactly its pixels), and a checkerboard mask (only masked pixels); SelectionToArtboard makes a 4 x 3 artboard with 12 pixels;
- the project script; the simple brush (no radius, its tooltip, a non-render event); the diagonal brush (a radius, the old brush forgotten, `canUse` false without the button, 5 pixels at radius 2, 3 at the corner, undo);
- ExportRaw writes 12 bytes to `.raw` and leaves the shared buffer's position alone;
- no version, version 2, no function, a syntax error, an error in the function (traceback with the file name), a wrong return, `None`, an error in `_do` (reported, and undo skipped);
- a transient `CSSSMemoryEvent` script event is shut down; an unchanged script isn't reloaded and a changed one is;
- the NVQ package is unusable from a script; scripts and the script brush are refused on a nonvisual layer;
- the gradients and Mandelbrot in 1, 2 and 3 channel projects;
- the executor frees itself.

**Not covered by the harness** (owner's visual tests below): the brush strip and options UI, the Select Area outline while the Script Brush is current, the error notification's look, a script brush raising during a real stroke, the Workshop dialogue, and Select Area itself after the `CSSSSelectingBrush` fold (its preview code moved but didn't change).

### Owner's visual tests (pending)
1. **Edit menu:** Run Artboard Script lists the six artboard scripts; Run Project Script runs the example (it prints to the console); there is no Run Palette Script.
2. **Brush strip:** one Script Brush icon. Double click it: the list shows `__SimpleBrush` and `__DiagonalBrush`. Pick `__DiagonalBrush`: Radius appears; draw diagonal lines, change the radius, undo. Pick `__SimpleBrush`: no Radius; clicking prints to the console.
3. **Hotkeys:** J picks the Script Brush; L picks Lines only.
4. **Selection:** select a lasso with Select Area, pick the Script Brush (the outline stays), run GradientSelection from the Edit menu: only the lasso fills. Undo. Run SelectionToArtboard: a new artboard holds the lasso's pixels.
5. **Select Area regression:** move, rotate, scale and paste a selection; the preview draws and the shutdown is clean.
6. **Errors:** Edit menu, Create New Script, Artboard, any name: the file opens with a working template. Add `raise ValueError("test")` in `_do`, save and run it without restarting: a "Script Error" notification shows the end of the traceback and Sprite Studio keeps running. Put the same line in a brush template's `use`: drawing shows the error once and the pencil comes back.
7. **Nonvisual:** activate a nonvisual layer; Run Artboard Script and Run Project Script show "Scripts can't run while a nonvisual layer is active".
8. **Export:** choose ExportRaw in the export dialogue's Script row with PNG also ticked; both files are written, the raw one as `<name>.raw`.
9. **Workshop:** the upload dialogue shows four script types.
10. **Gray project:** run ColoredGradient in a 1 or 2 channel project.

---

## 10. STEEL's Sprites JS (`STEELs-Sprites-JS/`, 2026-10-22)

A JavaScript version of the STEEL's Sprites runtime. The Java and C versions live in the owner's repo, `repos/COLDSTEELs-Sprite-Studio/STEELs-Sprites-{Java,C}`, and **still read only version 1 `.ctsa` files**. The owner is updating those by hand.

- **What it is:** plain ES modules with no dependencies, for browsers and Node 18+.
  - `src/ctsa.js`: `readCTSA` reads version 2 and version 1 files; `writeCTSA` writes version 2.
  - `src/animation.js`: `CSAnimation`, the player.
  - `src/index.js`: exports, plus the `loadAnimation`/`loadImage` helpers.
  - The README documents the API and the format.
- **How the player differs from Java `CSAnimation`:**
  - timing starts on the first update; Java's timer was never started, so frame 0 ended at once;
  - leftover time carries over;
  - zero-update frames advance; Java compared with `==`;
  - it adds `sourceRect()`/`draw()` for canvas, with y from the top.
- **Tests:** `npm test` (`node --test`); 22 tests at first, 28 now (see the end of this section).
  - The fixtures in `test/fixtures` come from Sprite Studio's real exporter. Run the main harness with `-Dctsa.fixtures=<STEELs-Sprites-JS/test/fixtures>` and `ExportProbe` writes, for each export case, the `.ctsa`, a `.json` of what `CTSAFile.read` read, the measured frame rectangles, and the raw RGBA image (bottom row first). It also writes a version 1 file.
  - The tests check that the reader matches Java exactly and that `writeCTSA` reproduces the exported bytes.
  - They also check that every `sourceRect()` covers the right exported pixels.
  - Regenerate the fixtures whenever the format changes.
- **Browser:** confirmed working in headless Chrome.
  - `test/browser.html` loads Sprite Studio's exported PNG fixtures with `loadImage`/`loadAnimation`, draws every frame on a real canvas and checks the pixels. It started at 15 checks and has 28 now.
  - `example/index.html` is a viewer: it plays the test animation, or the user's own exported image and `.ctsa`, chosen or dropped on the page.
  - `tools/serve.js` (`npm run serve`) is a static server with no dependencies, since module pages can't load from `file://`.
  - The PNG fixtures go through `ExportCallback.stbPNG` and are top row first, because `Engine.preinitialize` calls `stbi_flip_vertically_on_write(true)`. That's the orientation `sourceRect()` assumes.
- **Axe Spin demo:** `example/axe-spin/` holds `data/projects/Axe Spin 3.ctsp` exported by the real `ProjectExporter`, run from the scratchpad harness launcher `AxeLaunch`/`AxeExport` (they read the project and leave it unchanged). It holds `Axe Spin 3.png` (600×75) plus `Axe Spin 2.ctsa` (8 frames, 62.79 ms each) and `Axe Spin.ctsa` (an empty animation, all UVs -1). The viewer plays it by default.
- **Real-time browser test:** `npm run test:browser` (`tools/run-browser-tests.js`) starts headless Chrome or Edge with a temporary profile and drives it over the DevTools protocol, using Node 22's built-in WebSocket.
  - `--dump-dom` and `--virtual-time-budget` don't work for this: the first snapshots before async work finishes, and the second doesn't run `requestAnimationFrame`.
  - Result: 28 checks passed. Measured from the first update (Chrome's first animation frame comes about 70 ms after it is requested), the axe spin changed frame exactly as often as its 62.79 ms frames allow, in order, in repeated runs (for example, 14 changes over 930 ms).
  - `--screenshots <folder>` captured the viewer on different frames.
- **`update()` advances at most one frame per call,** matching Sprite Studio's `Animation.update`. So a frame of 0 ms or 0 updates still shows for one update. Time frames are timed from when the previous frame was due to end, so a slow update is caught up on. A backlog longer than the whole animation is dropped.
- **Sprite Studio's defaults are 0 ms and 0 updates:** `Animation.swapTime` and `swapOnUpdates` both start at 0. Exported animations without custom frame times therefore change frame every update; the viewer warns about this. Worth revisiting in Sprite Studio.
- **For website owners (added 2026-10-22):**
  - **`<steels-sprite>`** (`src/element.js`, defined when the library loads in a browser) is the no-code way to embed. It takes the attributes `src`, `image`, `scale`, `speed`, `loop`, `autoplay` and `fallback-frame-time`, and fires the events `load`, `error`, `frame` and `end`.
  - **Loading** is shared, one download per URL (`loadSharedImage`/`loadSharedCTSA`).
  - **Playback** pauses offscreen (IntersectionObserver), and the sprite counts as offscreen until the observer first reports. It respects `prefers-reduced-motion`.
  - **`SpritePlayer`** (`src/player.js`): one shared `requestAnimationFrame` loop that runs only while something plays, integer scaling, and devicePixelRatio-aware sizing.
  - **`CSAnimation` options:** `speed`, `loop`/`ended`/`onEnd`, `pause`/`resume`/`paused` (keeps the frame's remaining time), and `fallbackFrameTime`.
    - `fallbackFrameTime` exists because Sprite Studio's 0 defaults make most exports flicker. It applies to time frames of 0 ms and update frames of 0 updates.
  - **Builds:** `npm run build` (`tools/build.js`) joins the modules into `dist/steels-sprites.js` (ESM) and `dist/steels-sprites.iife.js` (`window.STEELsSprites`); both define the element. **Rebuild after changing `src/`**; a Node test fails if the bundle's exports or parsing differ from the source.
  - **Types:** `index.d.ts`, checked with `tsc --strict` (TypeScript 5.6 via npx).
  - **Examples:** `example/embed.html` uses only the classic-script build.
  - **Tests:**
    - Node: 28 tests.
    - `npm run test:browser`: `browser.html` 28 checks, `element.html` 22, `element.html` with reduced motion emulated 21, and both bundle pages.
    - All pass. Reduced motion is emulated over CDP with `Emulation.setEmulatedMedia`.

---

## 11. Testing status and next steps (2026-10-22)

Everything in §4 (from the Select Area brush on), §6 Part 2, §7, §8, §9 and §10 passes the headless harnesses (§2.4), and **the owner's visual testing of all of it is closed, complete** (the Select Area brush, §6 Part 2, §7 and §8 on 2026-10-30; the rest by 2026-12-04). The owner was given a full manual checklist; it is condensed here so you can match their reports to the code. Each item should be checked in normal mode and with `-mt`, since every harness ran single-threaded and without a window.

### What the owner is checking, and where the code is
| Area | What to look for | Code |
|---|---|---|
| Select Area (M) (**closed, complete, 2026-10-30**) | drag select, Ctrl+C/X/V floating paste, merge rule, Escape, Delete, right-drag move, Shift-scroll scale, Ctrl-scroll rotate, undo of each, locked/hidden refusal, nonvisual paste rule, cancel on brush change | `Select_AreaBrush`, `SelectionBox`, `RegionClipboard`, `PasteRegionEvent`, `TransformRegionEvent` (§6) |
| Break Apart (**closed, complete, 2026-10-30**) | live preview, wrapping, auto V gap, red selectors block, groups and start modes, skip empty, remove source, undo/redo, remembered settings. **New (§12):** group colors, per-group Make Animation and names, default name counting, name checks | `BreakApartMenu`, `BreakApartLayout`, `BreakApartRender`, `BreakApartEvent` (§7) |
| §12 changes | zoom toward the cursor; selection box and break-apart outlines keep their thickness at every zoom; UI windows scroll once per wheel tick; Reflect X / Reflect Y / Rotate with undo | §12 |
| Text (**closed, complete, 2026-10-30**) | **the preview image in the dialog is the riskiest part** (`nk_image_id` of a render-thread texture); gray projects show Gray/Alpha controls; Place in Artboard; Place as Note (click mustn't paint); Edit/Move/Hide/Delete with undo; notes stay put on rearrange; notes in PNG and index export; save/reload | `TextMenu`, `TextNotePlacer`, `TextNote`, `RHSPanel` Text Notes (§8) |
| Saving | multi-layer projects reload with every layer; old `.ctsp2` (`data/projects/test.ctsp2`) loads with no notes | `CTSPFile.visualLayerNamesToArray`, `CTSP2File` |
| Bug pass | lines brush (Bezier then linear endpoint, drag from off the artboard); one custom frame time doesn't change others; direct palette drag and undo; deleting a layer with shapes; shape delete/undo/redo churn; fonts at startup; Ctrl/Shift-scroll with a dialog open zooms only | §4 "Bug pass" |
| Export | unrasterized shapes absent, rasterized present; odd widths crisp; power-of-two `.ctsa` UVs right; `.ctsa` starts with `CTSA` | `ProjectExporter`, `CTSAFile` |
| Scripts | every bundled script, run as in §9, including undo | `program/scripts/` |
| STEEL's Sprites JS | `npm test`, `npm run test:browser`, the viewer at `/example/` with the owner's own export, `embed.html` (Swing plays once and says "done", scrolling away and back), reduced motion setting | `STEELs-Sprites-JS/` (§10) |

### Known quirks the owner was told are not bugs
- Exports with frames left at the 0 ms default change frame on every refresh (§3.4); the JS player's `fallbackFrameTime` / `fallback-frame-time` covers it.
- `Axe Spin 3.ctsp` has a few stray brown pixels along the top edge of its artboards; they're in the art and show in the demo.
- The owner's Java and C STEEL's Sprites readers can't read version 2 `.ctsa` files until the owner updates them.
- At 125% or 150% display scaling some sprite pixels in the browser are one screen pixel wider.
- Firefox and Safari haven't been tested for the JS library; only Chrome (headless).

### Waiting on the owner (don't change without asking)
- Popped blended colors that were reused elsewhere (§5): stop popping blends on undo, or leave it.
- `Layer.containsModificationTo`, `ArtboardPalette.resizeAndCopy`, `Select_ArtboardBrush.canUse`, `CSSSProject.resizeIndexTextures` (§5): look unfinished, maybe on purpose. (`Engine.getCreatedWorkshopItems` was finished with the owner's approval on 2026-12-10, §22.)
- `ShapesBrush` side handles (§5): unverified report.
- *(Resolved 2026-12-04, §9: script events are shut down through `ScriptEvent`; the stale Workshop copies are for the owner to delete, but only after the old items are replaced, §22.)*
- Whether Sprite Studio's default frame length should stop being 0.
- The old `VectorText` code (§8) stayed until the owner had it removed on 2026-12-12 (§25).
- The owner will copy STEEL's Sprites Java and C into this folder; they will need the version 2 reader from `CTSAFile` (or `STEELs-Sprites-JS/src/ctsa.js`, which is the same logic).

### Candidates for next work (none were requested yet)
- Fixes from the owner's visual test results.
- Moving Sprite Studio to the Maven STEEL Core (§2.1).
- Undo grouping per stroke (§5).
- Follow-ups listed in §7 and §8 (hotkeys, selector numbers, clicking notes on the canvas).

---

## 12. Changes from the owner's first hands-on session (later on 2026-10-22)

The owner started using the app on real work and asked for these. None were run through a harness. **The owner's testing is closed, complete** (by 2026-12-04).

**Zoom toward the cursor** (`Engine.setOnScroll`)
- Before zooming, it records the world point under the cursor. After zooming, it moves the camera by the difference so that point stays under the cursor.
- If it ever zooms away from the cursor instead, the camera's translate direction is the reverse of what was assumed: swap `after - before` to `before - after`.

**Outline thickness at every zoom** (`SelectionBox.render`, `BreakApartRender.render`)
- Both scaled stroke widths by world units per pixel, but NanoVG stroke widths are already in screen pixels (§3.3.1). Now:
  - the selection box is a 2 px white outline with 6 px black dashes (dash lengths still convert, because they're measured along world-space positions);
  - break-apart outlines are 1.5 px. `BreakApartRender.render` lost its world-units parameter.

**UI windows scrolling on their own:** the Nuklear scroll workaround in `Engine.getInputs` (§3.2). A first attempt that re-hooked Nuklear's scroll callback crashed at startup because `unhookScroll` returns `null` (also §3.2).

**Break apart per-group animations, group colors, name checks:** see §7.

**Reflect X, Reflect Y, Rotate** (`RHSPanel`, a row under the active artboard's Break Apart button)
- Reflect X mirrors left to right and Reflect Y mirrors top to bottom. The owner tested them as built. If the opposite reading is ever wanted, swapping them is a two-line change in `RHSPanel`.
- Rotate turns a square artboard 90° counterclockwise. A non-square artboard turns 180° instead, because a quarter turn would cut pixels off (owner's rule).
- `project/ArtboardTransform.java`:
  - the enum: `REFLECT_X`, `REFLECT_Y`, `ROTATE_90`, `ROTATE_180`, `ROTATE_270`;
  - `inverse()`, and `swapsAxes()` for quarter turns;
  - package-private `x`/`y`, which map a vector from the artboard's middle.
- `Artboard.transform(ArtboardTransform)`, on the render thread. It throws for a quarter turn of a non-square artboard. In order:
  1. `withdrawAllObjects` (§15).
  2. For every layer (visual and nonvisual, including hidden and **locked**), it moves each pixel by writing to `layerDataStore` directly, because `Layer.put`/`remove` ignore locked layers.
  3. It maps line endpoints and control points, and calls `forget()` on each line.
  4. It maps each shape's opposite corner pixels, which gives the new box (width and height swap on a quarter turn), and calls `forget()`.
  5. `refreshImage` and `showAllObjects`, which draws every object again where it ended up.
  - Pixel indices are mapped through pixel centers: reflect X is `x → w-1-x`, and a 90° turn of an n×n artboard is `(x , y) → (n-1-y , x)`.
- `editor/event/TransformArtboardEvent.java`:
  - undo applies the inverse transform, so it stores no pixels;
  - on a shallow copy it transforms the source, which transforms every copy too (they share layers).
- **Not transformed:** text notes (they belong to the project), an active Select Area selection on that artboard, and vector text.
- **Unverified:** whether rectangles and ellipses land exactly on the pixel grid after a transform, especially ones with odd sizes. `Rectangle.moveTo` snaps half-pixel positions.

---

## 13. Animation panel overhaul (2026-10-23)
The owner's visual testing is closed, complete (by 2026-12-04).

**The panel** (`editor/ui/AnimationPanel.java`) is twice its old height, with **Options | preview** on top and **Animations | Frames** below (owner's layout, 2026-10-23). The groups: **Animations** (every animation is clickable, plus New Animation and Delete Current), **Options** (play/pause, Reset Frame View, default millis/updates, default swap type, dimensions, and the last Add Frame rejection message), **Frames** (full-width rows; clicking one selects that frame, pauses playback and expands its buttons, which now include **Go To**), and the **preview**. The old "Select" list of artboards is gone. Groups 1–3 are raw `nk_*` code in `attachedLayout`, read from the current animation every frame, so nothing goes stale when the animation changes.

**Bugs fixed:**
- **Frame rows all acted on frame 0:** the row counter used `mutate(val -> val++)`, the same postfix bug as `CTSPFile` (§4). So clicking a frame did nothing useful, and Custom Time, Swap Type, Set Position and Remove all hit frame 0.
- **The play button had no icon:** `new SCButton(NK_SYMBOL_TRIANGLE_RIGHT , …)` passes an `int`, which picks STEEL's `SCButton(int color , Runnable)` constructor. It's now `nk_button_symbol`.
- The swap-type radios were built once, with the first animation's state.

**`Add_FrameBrush`** (`Editor.theAddFrameBrush`):
- While the panel is open, it is the only brush. `Editor.setBrushTo` refuses every other brush, which covers the LHS radios, hotkeys and script brushes.
- `toggleAnimationPanel` remembers the previous brush and restores it when the panel closes. The LHS row is shown only while the panel is open.
- **Click** (struck, not held):
  - an artboard already in the animation, or one with an alias in it, selects that frame;
  - an artboard that passes `CSSSProject.isValidArtboardForAnimation` (the predicate pulled out of `forValidArtboardsForAnimation`) is added with `ModifyArtboardInAnimationStatusEvent`, which is still not undoable;
  - anything else does nothing and sets the rejection message.
- Clicking an alias means its source.
- **Hover outline** (`renderAddFrameBrush`, drawn after the break apart preview): green means it can be added, gray means it's already a frame, red means it can't be added.
- `floatIntoArtboard` (rasterized text) closes the panel first. Iconifying the window closes it through `Editor.hideAnimationPanel`; `AnimationPanel.show()`/`hide()` were removed. The File panel checkbox reads `isAnimationPanelShowing`.

**Play behavior:** `Animation.start()` resumes from the current frame instead of frame 0. `currentFrameIndex(int)` clamps, resets the update count, and restarts the frame timer if the animation is playing.

**New `CSSSProject` helpers:** `artboardAt`, `isValidArtboardForAnimation`, `indexOfFrameShowing`, and `moveCameraTo` (`moveCameraToSourceOf` delegates to it).

**Dropped:** the right-click tooltips on the two default-time properties.

**Follow-ups (2026-10-23):**
- **Layout:** the bottom half is now Animations | Frames | **Frame Options**. The Frames list is plain selectable rows; Frame Options shows the current frame's timing and buttons.
- **Custom Time popup:** rewritten as `ui/menus/FrameTimeMenu`. It's a number field and a slider, applied with `Animation.setFrameTime`/`setFrameUpdates` and only on Finish. The old `SCBasicInputBox` parsed free text.
- **Sliders:** `UIUtils.timeInput`/`updatesInput` lay out a number field with a slider under it (0–1000 ms, 0–120 updates; larger values can be typed). They exist because Nuklear's `nk_property*` only drags from its **label**, not the number, which looked broken. The default-time fields in Options use them too.
- **Removing a frame:** `Animation.removeFrame(int)` makes the frame after the removed one active, or the one before if the last frame was removed. Before, it reset to frame 0.
- **Layout, second pass (owner):** the top half is only the preview. The bottom half is Animations (New | Delete on one row) | Frames | Frame Options | Animation Options. Frame Options is a raw `nk_group_begin_titled` group whose title is `<animation>: Frame <n>`; its buttons each have their own row, and it no longer repeats the artboard name.
- **Layout, third pass (owner):** the bottom half is Animations (21%, only Delete; **New was removed** because the New Animation dialogue's text box takes no typing while this panel is open, cause still unknown; see below) | Animation Options (38%) | Frames (29%) | Frame Options (12%, half its old width). The play button is a fixed 30 px (`nk_layout_row_template_*`). **Open bug:** with the panel open, the New Animation dialogue (from any button) takes clicks but no text. Ruled out: STEEL's `SCTextEditor` flags (608 = `NK_EDIT_FIELD`) and filter (`nk_filter_default`), the GLFW char callback chain, and the STEEL focus-on-click loop (`AnimationPanel` overrides `hovered()`; a headless Nuklear replay types fine with it). Raising the Nuklear command buffer to 64 KB didn't help either.
- **Redesign (supersedes the layout passes above):** one row of three columns: Animations (17%) | playback (53%: the preview, a transport row `|< < play > >|` with a "5 / 8" counter and Reset View, a scrub bar, and a sideways-scrolling filmstrip) | Inspector (30%: the animation's default swap type and *only* the matching default length, then the selected frame's swap type, an "Own Length" checkbox with its field edited in place, Move Earlier/Later, Go To, Remove). The window is shorter (y .42, h .552) so more canvas shows. The panel no longer opens the Custom Time, Swap Type or Set Position dialogues (Set Position used a text box, so it had the dialogue text bug); those `Engine.start*` methods and `FrameTimeMenu` were left unused by the panel (`FrameTimeMenu` and `startAnimationFrameCustomTimeInput` were removed in §25). "Own length" means the frame's `FloatReference`/`SCIntReferencer` is not the animation's shared default (reference check, matching how `CSSSProject` loads frames). The sliders are gone from the panel (`UIUtils.timeInput` still has them for `FrameTimeMenu`). Move Earlier/Later only reorders the frame list, like Set Position did; artboards aren't moved on the canvas.
- **RHS panel (rewritten for projects with thousands of artboards):** a filter field, then a scene tree (55% of the space), then an inspector group. The tree stores no rows. Every row is 36 px and it is drawn with `nk_list_view_begin(..., 36 , numberRows())`, so only the visible rows are laid out, and `layoutRow(index)` walks the sections (project, Animations with expanded animations' frames, Visual Layers, Nonvisual Layers, Artboards, Text Notes) to find what each visible index shows. The small sections are refilled every frame into reused `ArrayList`s through consumers made once; the artboards matching the filter are a cached list rebuilt only when `CSSSProject.artboardListVersion()` (bumped on every `allArtboards` add or remove), the project, or the filter bytes change. Labels go through one reused `StringBuilder` (LWJGL encodes a `CharSequence` onto the `MemoryStack`), so laying out the tree allocates nothing; the inspector's layer, shape and line sections still make a few lambdas per frame. Nuklear's list view adds the window's item spacing to the row height itself, scrolls in whole rows, and `nk_group_set_scroll(ctx , "Outline" , 0 , y)` works on it (verified headless; used to reveal the current artboard when it changes from the canvas). Clicking an artboard row sets `project.currentArtboard`; a second click within 400 ms moves the camera (STEEL never sends Nuklear `NK_BUTTON_DOUBLE`). The inspector shows the current artboard (64 px thumbnail, size, alias/frame/loose status, Go To/Copy/Remove, Break Apart, transforms, then the old layer, shape and line UI with 16 px indents) or the selected animation, layer prototype or text note. Typing in the filter field counts as an open dialogue in `Engine.controlEvents`, so hotkeys and camera keys don't fire. **Thumbnails:** `editor/ui/ThumbnailCache` (48 slots of 32 px `FramePreviewTarget`s, least-recently-requested reuse; no allocation after construction: requests and published textures are double-buffered fixed arrays scanned linearly). The layout calls `beginRequest()`, `want(artboard)` per visible row, then `endRequest()` each frame; `RHSPanel.renderThumbnails()` (called in `Engine.enqueueRender` before Nuklear renders) draws every visible thumbnail that has none, the current artboard's every frame, and 6 others round-robin, so edits show up within a few frames without dirty tracking. Requests older than 1 s are ignored (panel hidden or minimized). Freed artboards are skipped. Rendering goes through the new `Artboard.renderTo(Matrix4f)` (shader setup moved out of `Animation.renderFrame`) and `FramePreviewTarget.fitProjection` (moved out of `AnimationPanel`). The thumbnail FBOs aren't freed at shutdown either.
- **LHS (rebuilt 2026-10-26; `editor/ui/LHSPanel` coordinates):**
  - **Color panel** (the LHS's own `ui`, 240 px, top left under the file panel, minimizable): the color picker (RGBA, RGB or the two channel picker by channel count), a Customize button and the cursor's pixel X/Y. "New Project" shows while there's no project. Reading the picker into the selected color (`syncSelectedColor`) is unchanged.
  - **`editor/ui/ColorCustomizer`**, opened by Customize beside the color panel and exactly as tall as it (what doesn't fit scrolls): the channel values and Input buttons (added by `LHSPanel.buildCustomizer`), the selected color with its hex code, then swatch rows: Recently Used (`editor/AutoPalette`, the 15 colors most recently drawn with by modifying brushes other than the eraser, flood fill and replace all, newest first, cleared when the project changes; picking a color doesn't add it), In Palette (the old "Recent Colors", `currentPaletteColorsAsList`), and each shown `ColorPalette`. Clicking a swatch selects it; hovering shows its hex. Palettes generate again only when the selected color or channel count changes.
  - **`editor/ui/BrushStrip`**: a column of 40 px icon buttons at the left edge below the color panel (below its title bar while minimized), more columns if the window is too short. The 10 built in brushes, then Script, Modifying Script and Selecting Script *(one Script Brush since 2026-12-04, §9)*. Click picks the brush; a script brush with no script opens its options instead. Double click (`UIUtils.DOUBLE_CLICK_MILLIS`, 400 ms, also used by the RHS) opens `BrushOptionsMenu` beside the icon; double clicking again, picking another brush or its close button closes it.
  - **`editor/ui/BrushOptionsMenu`**: the brush's description, then Radius for `CSSSModifyingBrush`es, the shape or line choices for `CSSSObjectBrush`es, or for script brushes the scripts of that type (`SelectScriptMenu.availableScripts`, the local and workshop scan pulled out of its constructor) with Refresh and Select. Select calls `Editor.choose*ScriptBrush(File)` (the old Select menus' bodies; `*ScriptBrushFileName()` gives the loaded script for the highlight).
  - **Popups** (`editor/ui/Popups`): a popup's top is level with its source's top and it opens to the source's right, moved up only to keep its bottom on screen (never above the file panel). Popups are shown by adding them to STEEL's user interface list and hidden by removing them (`Popups.sync`), every frame from the strip's layout; the strip was added before them and STEEL lays the list out by index, so nothing is skipped. They aren't movable or scalable, because Nuklear only takes a window's bounds every frame then. STEEL's `minimized()` never turns true (its flag is only read while the window is open), so the LHS knows the color panel is minimized when its first element didn't lay out that frame.
  - **Moved:** "Add Debug Project" and "Arrange Animations" are in the file panel's debug menu. `LHSPanel.rightX()` is the color panel's right edge, or the strip's while the panel is minimized, or the customizer's while it is open, for `Editor.moveCameraToFit`.
  - **Animation panel placement (2026-10-26):** it no longer uses window ratios. Positioner setters, read by STEEL every frame before layout, put its left edge 4 px right of the brush strip (`LHSPanel.stripRightX()`), its top at `LHSPanel.belowColorPanelY()` (level with the strip's top, so just below the color panel and the customizer, which share a height), its right edge 4 px left of the RHS and its bottom level with the RHS's (`RHSPanel.bottomY()`), each at least 200 px. Its sections' row heights are a ratio STEEL works out only in `SCRow.computeValues()`, so the panel calls that when its size changes. Brush options menus open over it.
- **Suggested colors (rebuilt 2026-10-26, `editor/palette/`):** generated in OKLCH (`OkLch`: sRGB to and from OKLab, with chroma lowered until a color fits sRGB). Shades (`MonochromaticPalette`, 9): even lightness steps, darker shades hue shifted up to 20 degrees toward 265 (cool) and lighter toward 70 (warm), chroma eased off at the ends; near black or white the shades that wouldn't differ move to the other side; gray projects get a lightness ramp. Analogous (6): hue plus or minus 15, 30, 45. Harmonies (`ComplementaryPalette`, 6): 180, 150, 210, 120, 240, 90, then the rest of the circle. Analogous and Harmonies are empty for grays and gray projects. `valueScale` still sets the counts; script palettes are unaffected.
- **Brush icons (2026-10-25):** the brushes show as icon buttons (see the brush strip above). Hovering shows the brush name; holding the right mouse button shows its long tooltip, as before. The current brush's button is drawn pressed with a border in the button text color, which contrasts in every theme.
  - Icons are 32 x 32 PNGs in `assets/icons/<set>/<icon>.png`, one set per `editor/ui/IconTheme` constant (default, dark-theme-v2, light-theme-v2, light-theme, basic-dark, bubblegum, ember, neon, paper, pixel-tool, slate). `IconTheme.forTheme` matches the current theme's file name; any other theme, including a user's own, gets `DEFAULT` (made for Nuklear's default style). A set missing an icon file uses the default set's.
  - `editor/ui/BrushIcons` loads a set on the render thread the first time it's asked for (decoded with ImageIO, not stb, because stb's flip on load setting is global and BMP and STEEL change it), and keeps every loaded set. Until the set is loaded, which is a frame, the brushes are listed by name.
  - The script icons are curly braces around their target: an arrow (simple), a pencil (modifying) or a marching ants box (selecting). *(Only the arrow, `script`, remains since 2026-12-04, §9.)* Pressing a script brush's icon with no script chosen opens Select.
  - `Editor.startSelect*ScriptBrush2()` no longer take a radio button (it was only used to refresh its tooltip; the icon's tooltip reads the brush's own). `Editor.currentTheme()` was added.
  - `dev assets/make_icons.py` regenerates every set: `python "dev assets/make_icons.py" <project root> <contact sheet path>`. Icons are drawn on a 16 x 16 grid with role letters and outlined automatically, then colored from each theme's `.ctss` file (window, text and button colors) and a per set accent. To give a new theme its own icons, add it to `SETS` there and to `IconTheme`.
- **Styler (debug menu, Open Styler; `misc/ui/UICustomizer` and `SetStyleBeforeBeginUI`)** is two windows side by side, both movable and resizable: "UI Customizer" (the editor) at x 550 and "Change Viewer" (the preview, laid out in the custom style) at x 955. Fixes on 2026-10-24:
  - The palette creator takes one hex field (`RRGGBBAA`, or `RRGGBB` for opaque) instead of four channel inputs, always hex whatever the editor's color input setting. Other lengths are ignored. (2026-10-25)
  - The editor window was created at the previewer's position (the constructor set `modifierUI.positioner` twice), so the previewer covered it.
  - The previewer now puts the original style back after its window ends, in `SetStyleBeforeBeginUI.layout`, instead of at the end of its contents, so collapsing it no longer leaves the whole program in the custom style, and its scrollbars preview the custom style.
  - Cancel nulled `customStyle`, so the deferred `shutDown` threw a `NullPointerException` freeing it. A `cancelled` flag replaces that.
  - Opening the styler while one was open threw from the constructor (and left the open dialogue count one too high). `Engine.startUICustomizer` now returns if `UICustomizer.isOpen()`.
  - The scrollbar designer's Decrease Button edited the increase button.
  - Closing the styler, or turning off the background preview, now puts back the clear color from before it opened, not the edited one or a fixed gray. The window background's default is that original color too.
  - `colorPick` reported a change every frame when the color wasn't in the UI palette, which re-posted the clear color every frame.
  - The last row of palette swatches was begun and never ended.
  - The preview's contextual menu opened from a fixed rectangle at the top left of the screen; it now opens by right clicking the preview button above it.
- **Skip Empty Selectors (Break Apart)** uses `Artboard.regionIsEmpty`, for both the preview's empty markers and the break apart itself. A visual layer pixel whose palette color has alpha 0 no longer counts as present (the likely reason it seemed broken: importing an image appears to store its transparent pixels in the layer, which made selectors over them count as not empty; not yet confirmed in the importer). Palettes without an alpha channel and nonvisual layers count every stored pixel, as before. It is now marked `@RenderThreadOnly`, which both callers already were, because it reads palette colors.
- **Panning with the camera control (middle mouse, `Editor.updateEditorControls`)** measures each step from the cursor's screen position when the camera last followed it (`panFromX/Y`, reset when the control is released), converted to world units with the current camera. It used to subtract the engine's `previousCursorX/Y`, which is read at the end of the main loop after rendering, so cursor movement between the editor's read and that one was lost: the pan stuttered and lagged, worst when frames were slow (more often on multi-monitor setups). The Drag Cursor axis lock (Tab) no longer applies to panning.
- **Removing the current artboard** (`CSSSProject.removeArtboard`, so every removal path) makes the artboard after it in the project's artboard list current, or the one before it if it was last, skipping the shallow copies removed with it, or none if no artboard is left. This mirrors `Animation.removeFrame`. The RHS tree then scrolls to the new current artboard. The list is the project order, not the filtered tree, so with a filter active the new current artboard may not be listed.
- **Artboard arrangement (`CSSSProject.arrangeArtboards`):** loose artboards are shelf-packed (next fit, decreasing height) below y = 0 by `arrangeLooseArtboards`. They are stable-sorted tallest first, and rows are max(widest animation, widest loose artboard, ceil(sqrt(padded area))) wide, so they sit under the animations or form a roughly square block. Each keeps the old gap of half its width (rounded up) before it, rows are 25 px apart and aligned to their tops, and the project's own `looseArtboards` order isn't changed. Animation rows start 25 px above y = 0 and, like the loose block, are left-aligned at x = 0 (the first frame used to be centered on 0).
- **Go To** calls `Editor.moveCameraToFit`, which zooms so the artboard just fits (width and height) in the canvas area no panel covers: between the LHS panel's right edge and the RHS panel's left edge, below the File panel (`FilePanel.HEIGHT`, 70 px), and above the animation panel when it is showing (else the window bottom), centered in that area. The RHS panel's Go To and row double-click use it too. STEEL's ortho projection is `zoom * windowSize`, so world units per pixel are proportional to the zoom: it measures the current ratio with `YscreenCoordinateToWorldCoordinate(1) - (0)` and scales the zoom by wanted/current, then translates by (world point at the target screen spot - artboard middle). The checkbox is labelled "Custom Time".
- **Thumbnails:** each frame is rendered into its own 64 px `FramePreviewTarget` (a pool reused between rebuilds, so texture IDs stay valid for the layout thread, which reads a published `volatile int[]`). `renderThumbnailsIfStale`, called from `renderPreview`, rebuilds only when the panel was just opened, the current animation changed, or its list of artboards differs (count, order or identity). Artboard *contents* aren't tracked, because brushes can't be used while the panel is open; an undo of a paint while it is open won't refresh them until the panel is reopened. The pool isn't freed at shutdown either. `Animation` gained `renderFrame(int , Matrix4f)`, `frameDuration(int)` and `frameIndexAt(float)` (used by the scrub bar), and `elapsedTime()` now ignores the timer while paused (`SCTimer.reset()` zeroes the start time, so it used to read as the system time).
- **Preview layering:** the frame preview used to be drawn straight to the screen *after* Nuklear, so it covered every popup. Now `AnimationPanel.renderPreview` draws the current frame into an offscreen texture (`editor/ui/FramePreviewTarget`, an FBO whose texture ID never changes; resizing reallocates its storage in place). This runs in `Engine.enqueueRender` just before `nuklear().render`, and the preview group shows the texture with `nk_image`, so popups draw over it. The projection is flipped vertically for Nuklear's top-first image rows, and culling is disabled during the pass. A zoom of 1 fits the frame with a 10% margin, and each scroll notch zooms by 10%. `Animation.renderCurrentFrame(Matrix4f projection)` replaces the scissor version. The FBO isn't freed at shutdown (the process exit frees it). **The palette UI (`editor.renderPalette`) still draws after Nuklear and has the same problem;** fix it the same way during the palette overhaul.

---

## 15. Shapes and lines as live pixels (2026-10-26)
Owner's decisions: shapes become like lines (drawn into the layer, no Rasterize step) with a **safe restore**; a new **Curve** line type that passes through its points; and the inspector gets hover outlines, click to select on the canvas, and rows with a symbol, a swatch and a size. The owner's visual testing is closed, complete (by 2026-12-04).

**The model (`editor/LiveObject`, `editor/LivePixels`).** `Shape` and `Line` extend `LiveObject`. An object draws itself into its layer's pixels through `LivePixels.write`. Each record keeps the position, the pixel it covered, and the pixel it drew. The pixel it drew is a private `LayerPixel` subclass (`DrawnPixel`) that knows its owner, its draw number and its record index.
- An object is new, shown or withdrawn:
  - `reset(artboard , layer)` takes the old pixels out and draws from the geometry;
  - `withdraw` takes the pixels out but keeps the records;
  - `reapply` puts the same pixel objects back, or draws a new object;
  - `forget()` (after a withdraw, when the geometry changed) makes the next `reapply` draw again.
  Nothing is drawn into a hidden layer: the object stays new until the layer is shown.
- **Safe restore.** A record gives back its covered pixel only if the layer still holds that same pixel object.
  - If something was painted over it, the record is dropped and the paint stays.
  - If another object covers it, `cutFromChain` follows what each covering object covered down to this one, and patches that record to point at what this one covered. So overlapping objects can be withdrawn in any order. This was checked headless: overlap, three-deep stacks, paint over, erase, and the save cycle.
- **Undo keeps ownership.** `Artboard.putInActiveLayer`, `bulkReplaceInActiveLayer` and `storeLookupPixelsInLayer` reuse a given `LayerPixel` when it is already at that position (`layerPixelFor`). An undo that puts back the regions it saved therefore restores the same objects, and the line or shape still owns them.
- **Locks.** Objects write through `Layer.putForObject`/`removeForObject`, which ignore the lock, so they can always take themselves out. `ShapesBrush` and `LinesBrush` refuse to create or edit on a locked or hidden layer instead.
- **Detached** objects (`DetachShapeEvent`, which replaces Rasterize) leave their pixels as ordinary paint; other objects treat those pixels as paint. Undo reattaches the object. "Rasterize All Shapes" in the Edit menu is now "Detach All Shapes" (`DetachAllShapesEvent`).
- **Removed:** `Rasterizable`, `RasterizeShapeEvent`, `RasterizeAllShapesEvent`, the shape textures, `glGetTexImage`, the shape VAO render in `Artboard.draw`, `Line.LineMod`, `putModsInArtboard`, `Ellipse.iterations` and its slider, `LinearLine.slopeX`/`slopeY`.
- **Renamed:** `Artboard.undoAllLines`/`showAllLines` are now `withdrawAllObjects`/`showAllObjects`. `showAllObjects` reapplies every layer that isn't hidden. `Layer.withdrawObjects`/`showObjects` replace `VisualLayer.resetLines`, and the debug menu's "Hide lines" became "Hide Shapes And Lines".

**Shapes** (`editor/shape/`) are boxes in artboard pixel indices (`leftX , bottomY , width , height`, each at least 1). They move with their artboard for free, and `Artboard.translate` no longer touches them.
- `Rectangle` draws a ring plus its inside.
- `Ellipse` uses Zingl's integer bounding-box ellipse (any width and height, even or odd), filling each row between its border pixels. There are no iterations, and all sizes were checked for staying in the box with no gaps.
- `ShapesBrush`:
  - dragging out a shape sets its box from corner to corner and draws it live;
  - right dragging a side handle moves that edge by the cursor's movement since the strike, in steps of 1 px for every shape;
  - the middle handle moves the shape;
  - right clicking off the handles picks the newest shape whose box contains the cursor, which can then be dragged right away.

**Lines** (`editor/line/`):
- `LineRaster.line` is Bresenham.
- `LineRaster.bezier` samples a curve `ceil(control polygon length)` times and joins neighboring samples with Bresenham. A curve is never longer than its control polygon, so there are no gaps and no settings.
- `PointLine` holds the control points shared by `BezierLine` (unchanged meaning: one high-degree curve) and the new `CurveLine`.
- `CurveLine` is a centripetal Catmull-Rom spline through endpoint 1, the control points, then endpoint 2. Each span is converted to a cubic Bezier, and the ends are mirrored.
- Thickness stamps a square per pixel, and a draw records each position once.
- `LinesBrush` right click works in order:
  1. an endpoint of any line;
  2. a control point of the active line;
  3. the middle handle;
  4. another line within 1 px of the cursor (`LivePixels.covers`);
  5. otherwise a new control point on the active bezier or curve.
- `Editor` registers "Curve" next to Linear and Bezier.

**Files** (no format change):
- Shapes are still saved as their middle's offset from the artboard's middle plus width and height.
- Ellipses write `CTSP2File.EXACT_ELLIPSE_BOX` (-1) where the iteration count was. Old files have a positive count; they load as `2r+1` wide and tall, which matches how they used to draw, and are placed by their saved middle.
- Bezier chunks hold both bezier lines and curves. The float that used to be unused is now the kind (`BEZIER_KIND` 0, `CURVE_KIND` 1), and `Artboard.numberPointLines` counts both. Older builds load curves as bezier lines.

**Inspector (`RHSPanel.objectsInspector`).**
- One "Shapes & Lines (n)" dropdown for the active layer replaces the four nested ones: shapes, then lines, in creation order, read by index (`Layer.numberShapes`/`shape(i)`/`numberLines`/`line(i)`).
- Each row has:
  - a symbol drawn on the window canvas: box, oval, line, arch for Bezier, S for Curve;
  - a swatch: a shape's fill inside a thick border in its border color, or a line's color;
  - a label such as "Ellipse 7 x 5 at (10, 10)", "Line (18, 21) to (30, 21), 3 px" or "Curve, 4 points from ...".
- Hovering the label calls `Editor.hoveredObject(object , artboard)`. The editor then outlines the object in cyan for that frame through one NanoVG callback it made once: a shape's box, or a line's pixel bounds plus its endpoints and control points.
- An object picked on the canvas is passed to `Editor.revealObject`. The RHS opens the list, records the row's y and the inspector's scroll (`nk_group_get_scroll`), and sets the scroll before the inspector begins next frame.
- **Active object options:**
  - shapes: X, Y, Width, Height, Fill, Hide, Border and Fill Color, Detach, Delete;
  - lines: Thickness (step 1), Color, Delete, and Control Points for bezier lines and curves.
  - Changes are applied on the renderer with `editor.rendererPost` and redraw the object.
- The active shape, line and reveal request are cleared when the current artboard changes, since objects live in their artboard's pixels.

**Known behavior:**
- Overlapping objects stack in the order they are drawn. Showing a layer, loading, and undoing a delete or transfer put objects back in list order or on top, so the stacking of overlaps can change. No pixels are lost; the harness checks record counts.
- Undoing a paint stroke after the object under it has since been moved puts back the object's old pixel, which no longer belongs to anything and stays as paint. Moving objects isn't undoable, so the undo can't know.
- The shapes and lines lists are read on the UI thread while the render thread adds new objects, as before.

**Harness (2026-10-26, in the session scratchpad, probably gone):** `DebugLaunch` with 46 checks.
- rectangle ring and fill counts; paint kept after a move; old position restored;
- ellipse in its box, touching all sides and connected;
- a line over a moved shape;
- thickness; Bezier and Curve with no gaps, and Curve through its points;
- Delete, Detach, Transfer and line Delete with undo;
- hide and show;
- a half turn and its undo;
- save then load: pixel counts, Curve kind, exact ellipse box, the loaded rectangle moves cleanly;
- `copy()` keeps control points.

The save file (`data/projects/zz_shapes_lines_harness.ctsp2`) is deleted at the end, and `System.exit` leaves the settings file alone.

## 16. The palette as a texture (2026-10-27)

**Why.** The owner wants a second way of making art, next to appending colors: the palette is painted as a texture holding a character's parts (front, rear, left and right views of the head, torso, arms and legs) in named subregions, and frames are drawn by picking cells from them. Recoloring a cell, or swapping the palette image in a game, re-skins every frame. Appending colors still works as before, and old art is unchanged.

**Owner's decisions.**
- **Painting:** a cell as a color (exact lookups), and stamping a rectangle of cells. No posed or transformed parts.
- **Palette editor:** a menu bar toggle (Project menu, "Palette Editor") that shows the palette as an artboard; all edits go to it. (Originally it hid the artboards; revised the same day so artboards stay visible as read-only copy sources, see "Importing art" below.)
- **Subregions:** named rectangles, unlimited, may overlap, never move. No tool remaps lookups. Solo limits palette edits to one subregion. Cells outside subregions stay editable.
- **Append mode** uses only free cells outside every subregion.
- **Several palettes** share one layout (the subregions); each has its own colors.
- **Painter's palette** takes the Color panel's slot and hides the picker and Customize while shown.
- **Shapes and lines** can draw with a cell, saved in the file.
- **Export** of palettes and indices already existed, so it was out of scope (see the exporter note below).

### Palette cells (`ArtboardPalette`)
- `occupied` (a `BitSet`, one bit per cell) replaces the fill pointer. `appendLog` (growable `int[]`) is the order cells were appended in, so `popRecentColor` pops the newest. `appendCount()` replaces `currentRow * width + currentCol` in `ModifyArtboardImageEvent`'s undo guard.
- **`CellLayout`** decides `freeForAppend` and `findable`, and hears `appended`/`popped`. The default (nonvisual palettes, scratch palettes) allows any free cell. The project's visual palettes use `PaletteSet`'s layout.
- Appends take the lowest allowed cell at or above `searchHint`, which only moves back when a cell is freed (amortized O(1)).
- **Direct cell writes:** `putCell` (CPU copy, marks occupied, keeps the color index right), `clearCell` (writes the free color: transparent with alpha, white without; never the two checker cells), `uploadRegion` (one `glTexSubImage2D` for a box, using `GL_UNPACK_ROW_LENGTH`). `put(x , y , color)` is `putCell` plus a one texel upload.
- `reindex()` rebuilds `colorSlots` from occupied, findable cells. `keepOnlyOccupied(BitSet)` and `resetAppendLog()` are used when loading. `displayRGBA(x , y)` reads a cell without allocating, for the UI. `displayed()` gives the shown palette of the set for drawing. `usedCellCount()` is the cells up to the last occupied one.
- `currentCol()`/`currentRow()` now report the search hint (the debug menu says "Next Free Cell").

### `PaletteSet` (new, `CSSSProject.paletteSet()`)
- Entries `{name , palette , canvas}`. Entry 0 is the **primary**, `visualPalette`, which every visual layer refers to, so appending and blending use it. The others are variants.
- `subregions` (a `CopyOnWriteArrayList` of `Subregion`) and `reserved` (their union, rebuilt with `primary.reindex()` when they change).
- **The layout:** a cell is free for append if it is outside every subregion and empty in every palette. Subregion cells are never found by color, so plain drawing never ties itself to the texture. An append to the primary writes the same color into every variant at that cell and mirrors it into every canvas; a pop clears it everywhere.
- `shown()`/`show(i)`: artboards are drawn with the shown palette (`CSSSProject.renderArtboard` and `Artboard.renderTo` bind `palette.displayed()`), so thumbnails, previews and exported images use it too. The palette editor edits the shown palette.
- `solo()`/`solo(Subregion)`, `smallestContaining(x , y)`, `copyOfShown`, `emptyPalette`, `add`/`remove`/`rename`.
- **Events (undoable):** `AddSubregionEvent`, `RemoveSubregionEvent`, `EditSubregionEvent`, `AddPaletteEvent` (duplicates the shown palette), `RemovePaletteEvent` (not the primary), `RenamePaletteEvent`. Showing a palette and soloing are not undoable.

### The palette editor (`PaletteArtboard`, new)
- A 256×256 `Artboard` per palette, with one visual layer whose pixels refer to a private **scratch** palette, so every brush, selection, paste and undo works on it unchanged. It isn't in the project's artboard list.
- **Sync:** it overrides `refreshImage(box)`, which every edit path ends in (§1.3 rule). After the composite it copies each pixel's scratch color into the real palette's cell, or frees the cell if the pixel is empty, then uploads the box. `mirror(x , y , color)` writes the other way for appends and pops, with a flag so they aren't copied back. `rebuild()` refills it from the palette (loading).
- **Write filter:** `Layer.writeFilter(WriteFilter)` (new) refuses writes as if locked. The canvas refuses the checker cells and, while soloing, everything outside the soloed subregion. `Layer.canWrite(x , y)` is checked by `put`/`remove`.
- **Mode:** `CSSSProject.paletteEditing(boolean)`. While on, `currentArtboard()` returns the shown palette's canvas, picking artboards by mouse and free move do nothing, and the canvas is drawn after the artboards (`placePaletteCanvases()` puts every canvas left of the artboards when the editor opens). Closing it calls `refreshArtboardsAfterPaletteEdit` once if anything was edited (blends go stale), instead of after every stroke. `ModifyPaletteEvent` (Replace All) refreshes the canvas so its cells sync.
- **Editor (`togglePaletteEditor`):** cancels the select area brush and text placing, hides the Animation panel, saves the camera (`viewTranslation` and zoom), and restores it on close. It reopens where the palette view was left, or centred on the canvas the first time. `brushAllowed`: Pencil, Eraser, Eye Dropper, Flood Fill, Replace All, Select Area and the new **Subregion** brush in the editor; outside it, everything but the Subregion brush. `BrushStrip` hides the others, scripts included. The File panel hides Add Artboard/Animation/Layer, Add Text and Run Artboard Script while editing.
- **Overlay:** one NanoVG callback strokes each subregion in a color from a fixed cycle, the hovered one in cyan, and dims everything outside the soloed one. Names aren't drawn on the canvas (it would need a typeface and zoom-dependent size); they're in the inspector and the painter's palette.
- `SubregionBrush`: drag a rectangle on the canvas; on release it pushes `AddSubregionEvent` named "Region n". Has its own icon (`subregion.png`, added to every set by the scratchpad `make_icons.py`; the other icons came out byte-identical).
- `RegionClipboard.paletteIn` returns the shown canvas's scratch palette while editing (whatever is under the cursor), so pastes in the editor resolve colors there.

### Importing art from artboards (added 2026-10-27, after the first round)
- **Why:** someone converting an existing sprite sheet to the palette-with-subregions model shouldn't have to repaint the palette by hand. **Owner's decisions:** artboards are copy sources only in the editor; both a copy/paste path and a subregion button; the active layer is copied; an optional remap points the copied pixels at their new cells.
- **Scene:** `renderAllArtboards` draws the artboards and then the shown canvas while editing (artboards bind `displayed()`, so palette edits show on them live; blends still refresh on close). `CSSSProject.placePaletteCanvases()` (on opening) puts every canvas `PALETTE_CANVAS_GAP` (32) left of the artboards, tops level; `PaletteSet.add` lines a new canvas up with the primary's. `forEachArtboardInScene` is `forEachArtboard` plus the canvas while editing; Select Area's `artboardUnder`/`isLive` use it. The editor's saved camera view is only restored if the canvas didn't move since.
- **Read only artboards:** `currentArtboard()` is still the canvas, so painting brushes never reach an artboard. Select Area's `editable(project , artboard)` is false for non-canvas artboards while editing, so move, transform, delete and placing a paste there are refused; selecting and copying work (Ctrl+X just copies).
- **Copy/paste path:** `RegionClipboard.copy` records a `Source(artboard , layer , leftX , bottomY)` for a visual layer of an ordinary artboard (`source()`; `setVisual`/`setCells` clear it). Placing a paste on the canvas with a source pushes `ImportToPaletteEvent` instead of `PasteRegionEvent`.
- **Subregion button:** "Copy Selection Here" in a selected subregion's options (or a hint when `Editor.canImportSelection()` is false). `Editor.importSelectionInto(region)` copies the selection's colors (`RegionClipboard.colorsOf`, which doesn't touch the clipboard), keeps the top left `min(w , region.w) x min(h , region.h)`, and lands it at the region's top left.
- **`ImportToPaletteEvent`** (extends `PasteRegionEvent`): pastes into the canvas (synced to cells, filtered by Solo and the checker), then if remapping points each source pixel at the cell its color landed in, only where the **primary** has that cell occupied with the pixel's current color. That skips refused cells and pixels changed since the copy. Built on the first `_do`, reused on redo; undo restores the pixels, then the paste. `Editor.remapImports` (inspector checkbox "Point copied pixels at their new cells", default on) chooses; with a variant shown the checkbox is replaced by a note and the event remaps nothing.
- **Limits:** the colors the source used before a remap stay in the append area (erase them in the editor if unused). An artboard created while the editor is open isn't laid out around the canvas until it reopens and may overlap it; Select Area then prefers the artboard there.

### Drawing with cells
- `Editor.selectPaletteCell(x , y)` sets `currentColorIndices` and `referencingPaletteDirectly`, and records the cell in 8 recent cells (packed `y * 256 + x`, per project). In the palette editor it sets the picker's color instead.
- `usingPaletteCell()` is true when a cell was picked last, outside the editor, on a visual layer. `currentColor()` returns the cell then. Picking any color (`setSelectedColor(bytes)`) turns it off. Pencil, Flood Fill and the lookup branch of `putColorInImage` already wrote lookups exactly, with no blending.
- **Eye Dropper** picks the cell while drawing with cells. **`Control.PICK_PALETTE_CELL`** (Left Alt, new) held with a left click picks the cell of the pixel under the cursor (active layer, else the top layer) with any brush, while the painter's palette shows; it goes through `SetActiveColorEvent`, so it's undoable like the eye dropper.
- **Stamping:** `Editor.stampPaletteCells(cells , colors)` puts them in the clipboard (`RegionClipboard.setCells`) and floats them with the select area brush, like text. `toLookups(primary)` returns the cells as they are; into any other palette (the editor) they resolve as colors. Free and fully transparent cells are skipped. The select area brush stays chosen afterward.
- **Shapes and lines:** `Line.cell`, `Shape.borderCell`/`fillCell` (nullable lookups). `LiveObject.cellOr` uses the cell in a visual layer, otherwise the color. Setting a color clears the cell. New objects take the active cell while drawing with cells (`Editor.withActiveCell`). The inspector has Border Cell / Fill Cell and Use Active Cell buttons, and swatches read cells from the shown palette.

### Painter's palette (`editor/ui/PaintersPalette`, new)
- A "Colors | Palette" switch at the top of the Color panel. The panel widens to 360 px in Palette mode and hides the picker, Customize and the customizer window.
- **Header:** active cell swatch, "(x, y) - Subregion" (or "not in use"), zoom − / + (8–32 px, per subregion). **Recent cells:** a row of up to 8.
- **Body:** a list (Whole Palette, then the subregions; hovering outlines one in the editor) beside a scrolling group of the chosen rectangle's cells. Cells are drawn with `nk_fill_rect` straight from the palette's memory, only those in view, over a checker when translucent; free cells draw nothing (a diagonal hatch line per free cell filled Nuklear's vertex buffers and corrupted drawing). Click picks, drag stamps. A cell picked elsewhere (eye dropper, Alt-click, recent cells) selects the smallest subregion containing it and scrolls to it.
- No per-frame heap allocation: colors are `calloc`ed once, the style and input views are cached, rects are on the stack.

### Inspector window (`RHSPanel`)
- Two windows now: "Project" (filter and tree, 45% of the column) and an untitled inspector window below, holding the same "Inspector" group. `placeWindows()` positions them each frame from both layouts. `updateWindows()`, called from `Editor.update` outside any layout (STEEL lays windows out by index, so removing one mid layout would skip the next), removes the tree window while editing and the inspector while there's no project.
- **While editing** the inspector fills the column and shows: Palettes (pick the shown one; Duplicate, Rename, Delete), the Solo line, and Subregions (row with size and position, Solo button; the selected one expands to X, Y, Width, Height through `EditSubregionEvent`, Rename, Delete). Outside the editor, with more than one palette, a "Shown Palette" chooser sits at the top of the inspector.
- `bottomY()` now reports the inspector window's bottom.

### Saving: `CTSP3File` (new, `.ctsp3`)
- Writes the CTSP2 file, then: the primary's occupancy bits, its name, the subregions, each variant (name, cells up to its last occupied one, occupancy), the shown index, and per artboard with objects the cells of its objects in `forEachObjectInSaveOrder` order (the order CTSP2 writes objects: 1 value per line, 2 per shape, `y * 256 + x` or -1).
- `CTSPFile.writePalette` now writes every cell up to the last occupied one (`usedCellCount`), so `.ctsp`/`.ctsp2` readers put every cell back at its index (gaps load as occupied colors).
- **Loading** (`CSSSProject(Engine , CTSP3File)`): after the CTSP2 load it withdraws all objects, frees the gap cells (`keepOnlyOccupied`), adds the subregions, rebuilds the canvases, loads the variants, sets the shown palette, assigns object cells, then forgets and shows every object so it redraws with cells and the final layout.
- `Engine.saveProject` writes CTSP3. `Engine.loadProject` and `UserSettings2` (reopening the last project, `.ctsp3` checked first) know `.ctsp3`. **Older builds can't open `.ctsp3`.** Saving a project opened from `.ctsp2` writes a `.ctsp3` beside it and leaves the old file.
- **Exporter:** every visual palette hides its checker during export (images draw with the shown palette), and "Export Palettes" also writes each variant as `<name> Visual Palette <variant>`.

### Removed
- `ArtboardPaletteUI` (the floating "Current Palette" window), `TogglePaletteReferenceModeEvent` and the "Palette Panel" checkbox, `Editor.updatePaletteEdits`/`renderPalette`/`renderPaletteBounder`/`cursorHoveringPaletteUI`/`artboardPaletteUI`, the direct palette modification mode, and the engine's palette pan and zoom branches. `ModifyPaletteDirectEvent` stayed for scripts until §25 removed it (no bundled script used it, and palette scripts were removed in §9).

### Verification
- Clean compile. Headless harness `scratchpad/harness/src/cs/csss/engine/PaletteLaunch.java`: **67 of 67** after the import round (49 at first, then 3 for the pencil's cell match fix, then 15 for importing: placement, scene membership, clipboard source and paste palette, import with and without remap, undo/redo, Solo, the subregion button's crop and remap, and that palette selections can't be imported) (appending skips subregions, pop and undo guard, canvas sync and undo, erase frees, checker and solo filters, drawing and recoloring cells, Replace All on the canvas, variants copying, appends reaching every palette, show and remove/undo, subregion edits, objects with cells, clipboard cells, CTSP3 save and load of occupancy, subregions, variants, shown index, frame lookups and object cells, appends after loading, a CTSP2 save of the same project, and editing mode). It saved `data/projects/zz_palette_harness.ctsp3` and `zz_palette_harness_old.ctsp2` and deleted both; the settings file was unchanged.
- The shapes and lines harness (`DebugLaunch`, switched to CTSP3) still passes 46 of 46.
- **The owner's visual testing is closed, complete** (2026-10-30).

### Known limits
- Blended colors (translucent strokes) are computed from the primary and appended to every palette with that color, so a variant shows the primary's blend there until recolored.
- A palette removed and pushed off the undo stack isn't freed until the program exits (a texture and an artboard).
- Undoing a stroke whose appended cell was later painted in the palette editor still pops (clears) that cell, as the undo guard only checks the append count.
- Select Area in the palette editor moves colors; frames referring to the old cells don't follow (by design, nothing remaps lookups).
- New artboard and layer hotkeys still work in the palette editor; the artboards they make are drawn but may overlap the canvas until the editor is reopened.

## 17. NVQ in Sprite Studio (2026-10-27)

Nonvisual layers were replaced by typed NVQ data (spec: `../nvq/spec/NVQ-Specification.md`; the library is `../nvq`, `net-steelsoftworks:nvq`, installed in `~/.m2`). This is phase 2 of the NVQ plan. Old projects' nonvisual layers are dropped on load, by the owner's decision.

### Timing (swap by updates removed)
- `Animation`/`AnimationFrame` only time frames in milliseconds. `AnimationSwapType` remains only so old files read. New animations default to 100 ms per frame.
- **0 ms turns a frame off:** playback skips it (`advanceFrame`, `start`), `frameIndexAt` and `totalTime` ignore it, and an all-off animation doesn't advance. The panel shows "off".
- **Old files:** update-based frames load as `round(max(updates , 1) × 1000 / 60)` ms and 0 ms frames as 17 ms (they showed for one update). `CTSPFile.zeroTimeFramesAreOff()` is true from CTSP3 20261028 on. The file layout is unchanged: updates and swap type are always written as 0 and `SWAP_BY_TIME`, also in `.ctsa`.
- STEEL's Sprites JS still plays a 0 ms frame with its fallback time (`animation.js`), not as off.

### Model (`cs.csss.project.nvq`, plus `NonVisualLayerPrototype`)
- `NonVisualSchema` (on `CSSSProject.nonVisualSchema()`) holds `NVQEnumeration`s, layer types (`NonVisualLayerPrototype`) and `TagTypeDefinition`s, in copy-on-write lists, since layer types are added on the render thread. Its `…Problem` methods check proposed definitions the way an NVQ writer would; every UI path uses them, so the editor never holds data that can't be saved.
- **A layer type** is an NVQ layer type (kind, bit width, enumeration, named bits with colors, signedness, range, gradient colors, opacity). It owns a **data palette** whose cells hold each value's 32-bit pattern as 4 bytes (`NonVisualValues.encode/decode`) and a **display palette** with the value's color at the same cell. `ArtboardPalette.displayed()` returns the display palette for a data palette. A `CellLayout` writes display cells when values are appended or popped. Display cells (0,0) and (1,0) are transparent. Because values are palette lookups, pencil, eraser, fill, eye dropper, Select Area and undo work on values unchanged.
- **Display colors:** enumerated = the entry's color (hashed hue if unnamed), flags = the average of set bits' colors, scalar = a blend between two colors over the range. `refreshDisplay()` rewrites them after a color, name or opacity change.
- **`FrameData`** on each artboard: origin (NVQ raws, texels from the bottom-left, default 0,0) and tags. Shallow copies share it; duplicates copy it; Break Apart pieces copy the tags and shift the origin, keeping it at the same spot of the art when it lands inside the piece and resetting it to the piece's bottom left otherwise (2026-10-28: keeping a sheet's 0,0 gave every frame a different far-off origin, which the NVQ C demo showed).
- Kind, width and signedness are fixed once a type exists. A range change is refused while stored values fall outside it (`countValuesOutside`). Deleting a tag type removes its tags; an enumeration in use can't be deleted. Definitions aren't undoable (like layers before); tags and origins are (`AddTagEvent`, `RemoveTagEvent`, `SetOriginEvent`).

### Drawing values over the art
- The nonvisual display path is unchanged: with a nonvisual layer active the index texture holds its values (or background lookups, now transparent).
- `Artboard` keeps an **underlay** `IndexTexture` with the visual composite (`visualCompositeLookupAt`). It is made lazily, marked stale when a nonvisual layer becomes active, recomposited fully before its next draw, and updated by region in `refreshImage` (an undo of a visual edit). Shallow copies share it.
- `Artboard.drawWithUnderlay` (used by `CSSSProject.renderArtboard` and `renderTo`) draws the underlay with the visual palette, then the values with blending. Exports switch to visual layers first, so they never draw values.

### Editing UI
- **Tree:** Layer Types, Tag Types and Enumerations sections, each with an inspector. Dialogs: `LayerTypeMenu` (also edits a flags type's bits), `TagTypeMenu`, `EnumerationMenu`, built on `ui/utils/TextField` and `NVQWidgets` (color swatch with picker, red problem line).
- **Value picker** (`editor/ui/ValuePicker`): replaces the color picker and painter's palette while a nonvisual layer is active. Names, bits or a number, only accepted values; it shows what is painted and the value under the cursor, plus opacity. The selected "color" is the encoded value; leaving the mode selects the picker's color again.
- **Brushes** on a nonvisual layer: pencil, eraser, flood fill, eye dropper, Select Area, Select Artboard, Add Frame and `Set_OriginBrush` (not in the strip; chosen from the inspector, snaps to half texels). Recent colors ignore values.
- **Edit > Apply Value To Art** (`ui/menus/ApplyNonVisualValueMenu`, `editor/event/ApplyNonVisualValueEvent`, 2026-10-28): gives every texel that has art, on every artboard, a value of one layer type, as one undo step. It's a starting point for hurtboxes, which are then trimmed by hand.
  - **Art:** a pixel of any visual layer whose alpha isn't 0 (palettes with 1 or 3 channels have no alpha, so all their pixels count). Hidden visual layers count only when their checkbox is ticked.
  - **Value:** an enumeration entry (combo), any set of named flag bits (checkboxes), or a number field for unnamed values; only accepted values apply.
  - **Texels that already hold a value:** they keep it by default, and a FLAGS value's bits are ORed into theirs. With "Replace values already there" ticked, they get exactly the value.
  - **Skipped:** shallow copies (they share their source's layers) and locked layers. The event remembers each changed texel before and after, so undo and redo rewrite only those.
  - **Checked by `ApplyLaunch` (23 checks):** flags OR and replace, scalars kept and replaced, hidden layers counted or not, transparent pixels skipped, locked layers and shallow copies, undo and redo exact, a refused value, and the texture showing the result. It's in the nvq session's scratchpad (`applyharness/`, with `run.sh`). Not yet tried by the owner.
- **Artboard inspector:** Tags (list, remove, add with a payload control) and Origin (fields with Apply, Bottom Left/Bottom Middle/Center, Place By Clicking). The origin crosshair (`Editor.drawOrigin`) shows while Origin is open or the brush is chosen.

### Files
- **CTSP3 20261029** (`NVQ_FILE_VERSION`) ends with an embedded NVQ document (`NVQBuilder`) and the editor's data (colors, opacities, lock/hide, active nonvisual layer; layout in `NVQProjectLoader`'s javadoc). The body itself writes no nonvisual layers and four empty placeholder palettes, so its layout is unchanged. Reading accepts 20261027–20261029.
- `CTSP3File.write()` builds the NVQ data before opening the file, so a failure leaves the file untouched and reports "The nonvisual data can't be saved". A damaged NVQ section opens the project without it (`CSSSProject.loadProblem`, shown as a notification).
- Old files: nonvisual prototypes, palettes, layers and nonvisual-owned shapes and lines are parsed and dropped; their object cells are skipped (`droppedObjectCells`).
- **Export:** "Export NVQ Data (.nvq)" writes `<name>.nvq` beside the images (`ProjectExporter.nvqDocument`): frames for every artboard that isn't a shallow copy, animations (durations rounded half up to whole ms, entries pointing at sources' frames), an `ATLAS` naming the PNG (or the first format) with each frame placed by its artboard's position, top row first, and `producer` metadata. Per-layer nonvisual images and the four nonvisual palette images are no longer exported.

### Limits
- At most 65,534 distinct values per layer type (the palette size). Past that, painting a new value uses the nearest stored one, without a warning.
- Shapes, lines, Replace All and palette cells are not available on nonvisual layers.

### Previews of NVQ queries (phase 3, 2026-10-27)
Three previews show what a game reading the exported `.nvq` would get. Each asks the NVQ library itself, and none of them changes the project.

- **`editor/NVQPreview`:** keeps an NVQ document of the current project, built the way exports build theirs (`NVQBuilder` plus `addAnimations`, then written and loaded).
  - **Where it builds:** on the render thread, so it never reads a layer while an event is changing it. The result is published as an immutable `Snapshot`, which holds the document, the artboard → frame map (shallow copies resolve to their source) and the animation → index map.
  - **When it rebuilds:** only while a preview calls `current(...)`, and only when its key changes. The key mixes:
    - `Editor.editVersion()`, counted in `handleEvents` after each event is done or queued to the renderer, and in `undo`/`redo`;
    - `NonVisualSchema.version()`, bumped by the schema's own mutators and by `changed()`, which `LayerTypeMenu` (bit names) and the range editor call;
    - the current animation's frames and their durations, rounded as exports round them, since frame times change without events.

    An artboard missing from the build, such as a new one, asks for one more build.
- **`editor/NVQOverlay`:** draws preview results over the canvas, called from `Engine` next to the break apart preview.
  - The UI publishes immutable `Highlight` and `Tester` records, made only when results change.
  - The highlight shows only on frames its section asked for it (`endFrame` runs in `updateSubregionOverlay`, like the origin marker).
- **Find Values** (`editor/ui/ConditionHighlight`, in the layer type inspector):
  - A `ui/utils/ConditionPicker` chooses an NVQ condition suited to the kind:
    - **flags:** any value, has any of these flags, has all of these flags, equals;
    - **enumerated:** any value, is one of these values, equals, in range;
    - **scalar:** any value, equals, in range.
  - It reports the count and the columns and rows the matches span (`find`). When exactly one texel matches, it also reports the anchor (`center`, placed at the frame's own origin with scale 1, which gives texels from the bottom-left).
  - The matching texels are outlined on the current artboard, merged into runs from `positions`, at most 65,536 texels. The anchor gets a cross.
- **Tag timeline** (`editor/ui/TagTimeline`, in the animation panel under the scrub bar, only when the animation's frames have tags):
  - one row per tag type, at most 6;
  - each tag across the time its frame shows, colored by payload and named when wide enough;
  - frames of 0 ms are ticks;
  - BEGIN marks (green, top half) and END marks (red, bottom half) from `tagChanges` over one pass, plus the loop wrap at the right edge;
  - a playhead;
  - while playing, a line of the tags `enteredTags` reports between frames, wrapping at the end.
- **Overlap tester** (`ui/menus/OverlapTesterMenu`, the "Overlap Tester" button in the layer type inspector, through `Editor`/`Engine.startOverlapTester`):
  - **Choices:** two artboards, each with a layer type and a condition.
  - **Placement:** A sits at its artboard's origin with scale 1. B is placed at an offset from A's origin, with its own scale and flips.
  - **Results:** `Mask.overlapDetails` gives the yes/no, both counts, and the region measured from A's origin.
  - **Drawing:** A's matches in cyan, B's runs where they are placed in yellow, the region in red.
  - **Lifetime:** it closes itself if the project closes or either layer type is deleted.
- **Known limits:**
  - In Set is offered only for enumerated layers, as checkboxes of named values (at most 16). Flags and named-value lists also stop at 16.
  - B is drawn with floating-point edges. The counts and region come from NVQ's exact math, so on screen B can be off from NVQ by up to 2^−24 texels.

### Testing
- **The `NVQLaunch` harness:**
  - **Where it lives:** outside the repo, in an earlier session's scratchpad: `C:/Users/littl/AppData/Local/Temp/claude/C--Users-littl-OneDrive-Desktop-Programming-Eclipse-Workspace-2026-7-CS-Sprite-Studio/7f9ffd6b-8b43-4645-b573-96fa6115e31e/scratchpad/nvqharness/`. Its parts:
    - `src/cs/csss/engine/NVQLaunch.java`, the harness;
    - `run.sh`, which compiles it and runs it patched into the module;
    - `settings2.bak`.

    Run it with `bash run.sh NVQLaunch` (add `cp` to rebuild `cp.txt`, the dependency classpath). The output goes to `NVQLaunch.log`.
  - **What `run.sh` does:**
    - backs up `program/user settings2` and restores it afterwards;
    - runs every JVM with small heaps, because of the memory problem below;
    - deletes `hs_err`/`replay` logs afterwards.
  - **If the folder is gone:** rebuild it from the build memory notes (module path, `--patch-module`, the POM's `--enable-native-access` list, `--add-modules ALL-MODULE-PATH`), and back up the settings file around the run.
- **What the harness covers:**
  - **Phase 2 (134 checks, all passed on 2026-10-27):**
    - timing, and old-file conversion over every project in `data/projects`;
    - the model;
    - saving and loading round trips: identical bytes on re-save, failed saves, damaged documents;
    - the underlay;
    - brush rules;
    - tag and origin events;
    - the exported document: frames, durations, atlas rectangles, metadata.
  - **Phase 3 (`previews(engine)`, 26 checks, all passed on 2026-10-27 after the restart; 160 in all):**
    - **Rebuilds:**
      - the schema version;
      - the preview snapshot (frames, shallow copies, animation indices);
      - no rebuild without a change;
      - a rebuild after an edit, undo or redo, a frame-time change, or a definition change;
      - `editVersion` counting only once `handleEvents` runs.
    - **Find Values:** its count, its merged runs, and the anchor at (4.5 , 2.5).
    - **The timeline:** its row count, and the begin marks it gets from `tagChanges`.
    - **The overlap tester:** the placement, counts 1 and 2 unflipped and 2 and 3 flipped, the published overlay, and that closing clears it.
- **Status (2026-10-27, after the restart):**
  - `NVQLaunch`: 160 passed, 0 failed. The `NVQFormatException` stack trace in its log is expected: it comes from the check that loads a deliberately damaged NVQ section.
  - `DebugLaunch`: 46 passed. `PaletteLaunch`: 67 passed. These live in the scratchpad's `regress/`, which has its own `run.sh`.
  - Clean-up: the settings file was unchanged, and no `zz_` projects or `hs_err` logs were left behind.
  - What remains is the owner's visual testing: phase 2, then the three previews. After that comes phase 4, the C port.
- **Visual tests, phase 3:**
  - **Find Values:** on a flags layer, "Has any of these flags" with head checked outlines the head texels, and the count matches. Paint, undo and redo, and the outline follows. A single-texel anchor reads x.5 , y.5.
  - **The tag timeline:** tags on frames, including a 0 ms frame and a payload change, show:
    - spans and ticks;
    - green marks where tags begin and red marks where they end;
    - a moving playhead;
    - an "Entered:" line that updates during playback.
  - **The overlap tester:** nudge Offset X until B's edge touches A: no overlap. Nudge 0.5 further: an overlap, with a thin red region. Flipping or scaling B updates the result live.
- **Riskiest parts, untested on screen when written** (the owner has since tested them, closed 2026-10-28, see §18):
  - the timeline's Nuklear command-buffer drawing (`nk_widget` claiming the row, text through `nk_draw_text`);
  - the preview row height shrinking to make room for the timeline;
  - the combos in the tester and the picker sharing one window (the pickers' hidden property names are prefixed `A`, `B` and `Find`).

## 18. Start here: status at the end of 2026-10-27

### Where things stand
- **NVQ:** phases 1–3 are implemented. Phase 4, the C port, is next, after the owner's visual testing. Details are in §17 and in `../nvq/handoff.md`.
  - **The library:** `../nvq`, `net-steelsoftworks:nvq:0.1.0-SNAPSHOT`. It passes 209 tests and implements spec Draft 0.4 in full.
  - **Sprite Studio's NVQ tooling:**
    - typed layer types, tag types and enumerations;
    - the value picker;
    - tags and origins;
    - saving in CTSP3 20261029;
    - the `.nvq` export;
    - three previews: Find Values, the tag timeline, and the overlap tester.
- **STEEL Core per-frame garbage:** the work is finished for now; the owner stopped it for diminishing returns. The rate went from about 1 GB/s to about 6 MB/s, and young collections in 35 s from 29 to 2. Details are in the four §14 entries from "STEEL Core font path without allocations" to "Garbage work: where it stopped".
- **No git actions were taken.** The owner commits.
  - **Files changed in `../steel-core`:**
    - `binary/SCTTFFace`, `binary/SCTTFBitmapGraphic`;
    - `ui/SCNuklear`, `ui/SCNuklearRenderer`;
    - `graphics/SCGLSL`;
    - `SCMultiControl`, `SCGLFWWindow`;
    - `graphics/nanovg/SCNanoVG`, `graphics/nanovg/SCNanoVGFrame`.
  - **Files changed in Sprite Studio for these fixes:** `project/CSSSProject` (`shutDownArtboardShaders`) and `engine/Engine` (which calls it at exit).
  - **The NVQ phase 3 Sprite Studio files** are listed in §17 "Previews".

### What the owner has tested so far
- **The harnesses:** run after the PC restart and after each STEEL Core change, all passing: `NVQLaunch` 160, `DebugLaunch` 46, `PaletteLaunch` 67.
- **First hands-on use of the nonvisual tools, in the debug project:**
  - painting the Hits flags layer with the value picker;
  - activating nonvisual layers in the artboard inspector;
  - the Layer Types, Tag Types and Enumerations sections of the tree.

  No bugs were reported in these. The questions it raised are below.
- **The STEEL Core changes, live:**
  - text, mouse, scrolling, panning and the NanoVG overlays work;
  - the exit leak report is gone;
  - one rendering glitch remains (see "Open issues").
- **Tested on 2026-10-28:** a successful `.nvq` export; opening an old project that had nonvisual layers; the tag timeline under the animation panel's scrub bar; the origin crosshair. Two bugs were found and fixed (below). All confirmed by the owner later that day:
  - **Reopening a project drew the artboard with an active nonvisual layer wrongly.** `NVQProjectLoader` restored the active layer but, unlike `SwitchToNonVisualLayerEvent`, didn't clear the index texture to the checkered background (only the layer's bounding box was redrawn, so the rest kept visual indices, looked up in the display palette), and didn't set the layer active on the artboard's shallow copies. It now does both.
  - **The origin crosshair faded as you zoomed in.** `SCNanoVGFrame.strokeWidth` takes screen pixels (only points and radii are converted from world space), but `Editor.drawOrigin` scaled the width by world units per pixel, so it fell below a pixel and NanoVG faded it. The widths are now plain 3 and 1.5 pixels.
  - Both compile (a `javac` build in a scratch folder); no harness check covers them yet.
  - **A window saved on a disconnected monitor opened off screen** (asked for on 2026-10-28). `Engine.setWindowPosition` now checks the whole window, borders and title bar included, against every connected monitor's work area. If it touches none, it centers the window on the primary monitor's work area, never with the title bar above it. `UserSettings2` no longer clamps the saved position to 0 or more, which used to pull a window off a monitor placed left of or above the primary one. Not yet tested with a monitor unplugged.
- **The exported `.nvq` was checked on 2026-10-28** (`exports/nvq/Example NDQ supported export.nvq` against `data/projects/sprites.ctsp3`, by a scratch tool, `ExportCheck`, in the NVQ session's scratchpad): schema, 64 frames, origins, tags and all 65 values match the project's embedded document; all 9 animations' entries and durations match the project's frame times rounded half up; the atlas places 64 frames inside the 512x1043 PNG without overlap, and nothing opaque lies outside them. The owner confirmed the values sit where they were painted.
- **Later on 2026-10-28, the owner finished every remaining test and found nothing wrong:** the three fixes above (reopening, crosshair, unplugged monitor), Find Values, the tag timeline (spans, marks, 0 ms ticks, payload changes, "Entered:"), the overlap tester (exact counts at the touching offsets, flipped), old projects (`Hearts.ctsp`, `test.ctsp2`), and saving origins and tags. NVQ phases 2 and 3 are done. Phase 4, the C library, was finished the same day and passes the whole conformance suite; it waits for the owner's review before the spec becomes 1.0 (see `../nvq/handoff.md`).

### The owner's questions, and suggestions waiting on their decision
- **"How do I apply a tag type to an artboard?"** Tags aren't painted. Select the artboard, open the Inspector's **Tags** section, pick the type and click **Add**. Selecting a tag type in the tree only opens that type's inspector, which is why the brush kept painting Hits.
- **"Why does Value go past 0b11 on Hits?"**
  - **Cause:** the debug project (`Editor.java`, search for `"Hits"`) makes Hits **4 bits wide** with only bits 0 (head) and 1 (body) named. So 1–15 are valid, and the unnamed bits 2–3 get hashed colors.
  - **0 is never allowed** on a flags layer: an empty texel is what the eraser makes.
  - **Suggested, not done:** make Hits 2 bits wide, giving the three values 0b01, 0b10 and 0b11.
- **"Choosing an enumeration doesn't change the Color panel":** an enumeration is only a list of names. To paint it, make a layer type of kind **Enumerated** that uses it, then activate that layer in the artboard's Nonvisual Layers section. The owner had made a `MoveState` enumeration. That fits better as a **Named tag type** (a per-frame state), not a painted layer; this was explained to the owner.
- **"Why can enumerations be painted?"** Enumerated layers are for per-texel categories: anchor names, materials, hit zones that exclude each other. Named tags are for per-frame states.
- **Suggestions the owner hasn't decided on. Don't make them without asking:**
  1. Make the debug project's Hits 2 bits wide.
  2. Add a line to the tag type inspector ("Add tags from an artboard's Tags section") and the enumeration inspector ("Used by …").
  3. Limit the flags Value field to combinations of named bits.

### Open issues
- **One frame after "create debug project" draws the UI partly.** It started after the STEEL Core changes, and the owner said it doesn't matter for now. The suspects and how to investigate are in §14 "Garbage work: where it stopped": first the `SCNuklearRenderer.draw` address rewrite (check `nnk_convert`'s result), then the reused NanoVG frame.
- **Harness shutdown aborts in STEEL Core (found 2026-11-03).** With `-d` (LWJGL's debug allocator), `Engine.finalShutDown` → `SCDisplay.finish` → `SCGLFWWindow.finish` → `SCMonitor.shutDown` throws "The memory address specified is not being tracked" from `Struct.free`. That's every harness that shuts down, including the untouched `TileExit`. It started between runs on 2026-11-03, when the window began opening at 1920×1080 instead of 1920×1009 (the monitors at the time: DISPLAY1 1536×864 at 0,0 and DISPLAY3 1920×1080 at 1920,6), so a monitor change is the likely trigger. It hides the exit leak report. Not investigated or fixed; STEEL Core is the owner's library.
- **Remaining garbage, if picked up again:** `UIUtils.toByte`/`asByte`, the biggest; the `SCVAO` buffer mapping; UI label text, which the owner deferred; `CSSSProject.setCurrentArtboardByMouse`'s iterator; and one stream `anyMatch` on an `SCMixedList`. See the same §14 entry. **The owner's rule for any cache:** its owner implements `SCShutDown`, and `shutDown` nulls the arrays or clears the collections.
- **Space costs added by NVQ phases 2–3, from a space review given to the owner. Not fixed, and the owner hasn't asked for these:**
  - `NVQBuilder` builds a dense `LayerGrid` (8 bytes per texel) for each non-empty layer on every save, export and preview rebuild. A writer that takes runs would fix it; spec §10.4 allows that.
  - Every layer type allocates two full 256×256 palettes (512 KB CPU plus GPU).
  - The underlay texture is kept after leaving nonvisual mode.
  - The preview `Document` is kept after previews close.

### Environment notes
- **Eclipse built against a stale NVQ once.** After the restart, Eclipse compiled `ConditionHighlight`, `OverlapTesterMenu` and `ConditionPicker` into `target/classes` with "cannot be resolved to a type" errors, even though the jar in `~/.m2` was current. The owner fixed it in Eclipse.
  - **How to detect it:** `grep -rl "Unresolved compilation" --include=*.class target/classes`.
  - **What not to do:** don't overwrite `target/classes` while the owner's app may be running from it. Compile into a scratch folder instead (below).
- **Memory:** the PC once ran out of commit memory because `AWHeadsetService` (Alienware) leaked about 60 GB. The owner has since disabled it. If JVMs fail to start with "insufficient memory", check `Get-CimInstance Win32_OperatingSystem` (FreeVirtualMemory) and run with small heaps (`-Xmx80m -XX:+UseSerialGC`).
- **Where the harnesses live:** outside the repo, in an earlier session's scratchpad, `C:/Users/littl/AppData/Local/Temp/claude/C--Users-littl-OneDrive-Desktop-Programming-Eclipse-Workspace-2026-7-CS-Sprite-Studio/7f9ffd6b-8b43-4645-b573-96fa6115e31e/scratchpad/`.
  - `nvqharness/`: `NVQLaunch` and `run.sh`.
  - `regress/`: `DebugLaunch`, `PaletteLaunch` and `run.sh`.
  - `ssbuild/`: `run-nvq.sh` and `run-regress.sh`, which run the same harnesses against a `javac` build in `ssbuild/classes` instead of `target/classes`.
  - **To rebuild that class folder:** `find src -name "*.java" > sources.txt`, then `javac --release 25 -encoding UTF-8 --module-path "$(cat nvqharness/cp.txt)" -d ssbuild/classes @sources.txt`.
  - **What the scripts do:** back up and restore `program/user settings2` and delete `hs_err` logs. Afterwards, check that no `zz_` projects are left in `data/projects`.
  - **If a restart clears these folders:** rebuild them from §2.4 and the build memory notes.
- **Allocation profiling (JFR):** the owner starts Sprite Studio from Eclipse. Then:
  1. Find the PID with `"C:/Program Files/Java/jdk-25.0.2/bin/jcmd" -l` (the `cs.csss.engine.Launch` line).
  2. Start a recording with `jcmd PID JFR.start name=alloc settings=profile duration=35s filename=…/alloc.jfr`, while the owner uses the app.
  3. Export the samples with `jfr print --json --events jdk.ObjectAllocationSample --stack-depth 30 alloc.jfr > alloc.json`.
  4. Group them by class and call site with ``ssbuild/agg.py` in the harness folder above`.

  At low allocation rates JFR takes only about 20 samples in 35 s, so treat small differences as noise.
- **NVQ tests:** `cd ../nvq && mvn test`. Expected query results come from `conformance/oracle/nvq_oracle.py` (see `../nvq/handoff.md` §5).

## 19. Artboard layout overhaul (2026-10-31)

`CSSSProject.arrangeArtboards` now delegates to `ArtboardLayout` (`cs.csss.project`, pure Java, no GL), which returns a left and top for every item.
- **Rows:** y grows upward; the top edge of the top row is y = 0 and later rows go downward. The top row is the longest animation, or a single loose artboard wider than every animation. It sets the width `T` that no other row may pass. Under it, the widest animation left starts a row and the widest one that still fits is added until none does. Frames of an animation touch (no gap); animation width is the **sum of its frame widths** (`Animation.getTotalWidth`) and height the tallest frame (`getMaxFrameHeight`), so frames of different sizes work. Frames are top aligned.
- **Loose artboards:** with "Mix Loose Artboards With Animations" on, ones no taller than the row fill what an animation row has left. The rest are shelf packed below, tallest first, up to `T`. With no animations the width is the old square block (sqrt of the area, never under the widest artboard).
- **Wide artboard:** by default it is the top row, even apart from the loose ones. The Layout menu's radio "Wide Artboard Below The Animations" puts it under the last animation row instead.
- **Append To Top Row:** a checkbox in the inspector of a loose artboard and of an animation. Flagged animations, then flagged loose artboards, follow the top row and widen it (so a project of similar-length animations can be made wider than tall). Saved in CTSP3 versions 20261031 (artboard names) and 20261101 (animation names), after the NVQ data; older files read as none. Animation names are unique per project in practice; a duplicate name flags every match.
- **Settings** (user, not per project; `ArtboardLayout.settings()`): Animation Gap, Loose Artboard Gap, Row Gap (defaults 25 / 16 / 25), Mix, Wide-artboard radio. They are in the new **Layout** menu (`FilePanel`) and in `program/user settings2` (`LayoutHGap`, `LayoutLooseHGap`, `LayoutVGap`, `LayoutMixLoose`, `LayoutBigBelow`), read before the previous project loads.
- **Verified:** a scratch harness (`ArtboardLayout` only: no overlaps, rows within `T`, top row, appended, big-below, 300 random mixes, 263k checks) passes; the whole project compiles with `javac` in a scratch folder. The owner's testing in the app is closed, complete (by 2026-12-04).
- **Owner's visual tests (closed, complete):** open the 393-artboard project (several animations per row, a far shorter scene); change each gap; toggle Mix and the radio; tick Append To Top Row on a few artboards; save, reload, check they and the settings persist; Break Apart and Remove still rearrange.
- **Not done:** a short item is never stacked inside a taller row's spare height.

## 20. Tile sets and live tile placement (2026-11-01)

**Superseded by §21 (2026-11-08):** levels are now built from loaded `.ctst` sets; the placement system below was replaced, and its old files load as paint. Kept for history.

Add artboards to a tile set, open the Tile Sets panel, pick a tile and click slots on a large artboard to build a level.

**Owner's decisions:**
- **Tile sizes:** each axis must be a whole multiple or divisor of the first tile's size (base 32: 8, 16, 64, 96 are fine, 48 isn't).
- **Level artboards:** selectable only if width and height are multiples of the first tile's size.
- **Adding tiles:** a mode switch in the panel, "Click Artboards To: Place Tiles / Add To Tile Set".
- **Placements are live references:** editing a tile updates every placement of it.
- **`.ctst` export is deferred** until the owner defines the format. Tile sets and placements are saved in `.ctsp3`.
- **Later:** the tile code moves to a library on top of STEEL Core, so it can't assume tiles go inside artboards.

**Decisions made by the implementer, told to the owner:**
- The base size stays until the set is empty, so removing the first tile can't invalidate the others.
- Membership changes nothing about an artboard: tiles stay on the canvas, `ArtboardLayout` is unchanged, an artboard can be in several sets, and a shallow copy counts as its source.
- The grid is anchored at the surface's top left, and only slots that fit completely exist.
- **No nesting:** an artboard with placements can't be a tile, and a tile can't receive placements. This rules out update cycles.
- Updates apply when the mouse is released, not during a stroke.
- Right click removes the newest placement under the cursor on the active layer.

**The library-ready package, `cs.csss.tileset`.** It imports only `java.*`, LWJGL and `sc.core.*`, and the surface type is opaque. To move it, copy the package.
- `Tile`, `TileCollection`, `TileRules` (pure size checks), `TileGrid` (slot math and clipped line drawing).
- `TileSurfaces<T , C , S>` is every rule about where tiles go. **Artboards appear only in its implementation.** A tool with one endless map returns that map from `at` and huge sizes.
- `TilePlacementTool` turns clicks into `TileSurfaces` calls and draws the grid and outlines.
- `TileSetPanelModel` and `TileSetPanel` are the Nuklear window. The host supplies its placement, actions and thumbnail texture IDs.

**The Sprite Studio side:**
- `editor/ArtboardTileSurfaces` (the artboard rules), `ArtboardTileSetModel`, `ArtboardTileThumbnails` (`SCShutDown`; `FramePreviewTarget` gained `shutDown` for it).
- `Place_TileBrush` is stateful with `canUse` always false, because clicks matter off the current artboard. `Editor.findCurrentArtboard` skips it, since it would otherwise make whatever is under a pressed mouse current.
- `Editor.toggleTileSetPanel` and `toggleAnimationPanel` close each other first, so `brushBeforePanel` stays right. `setBrushTo` enforces the open panel's brush.
- The File panel's "Animation Panel" and "Tile Set Panel" are `SCRadio`s driven by suppliers; clicking the selected one closes it.
- The RHS tree's tile set rows are selectable, with an inspector.
- **Events, all undoable:** `CreateTileSetEvent` (redo adds the same object), `DeleteTileSetEvent`, `RenameTileSetEvent`, `AddTileEvent`, `RemoveTileEvent`, `PlaceTileEvent`, `RemoveTilePlacementEvent`.

**Live placements (`project/TilePlacement`, `project/TileUpdates`):**
- `TilePlacement extends LiveObject`, so it draws into layer pixels and keeps what it covered. The compositor, exports and thumbnails need no changes. `Layer.forEachObject` includes placements, so hide, show, withdraw and forget just work. `CTSP3File.forEachObjectInSaveOrder` is a separate walk, so object cells keep their format.
- **What it draws:** the source's visual composite (`Artboard.visualCompositeOrNull`). Empty tile pixels draw nothing.
- **Updates:** `Artboard.refreshImage`, where every edit ends, marks the artboard's `TileUpdates.Usage` (shared with shallow copies, like `frameData`). `Editor.flushTileUpdates` posts a flush once a tile changed and the interact control isn't held.
- **Stacking:** `TileUpdates.redraw` withdraws, top down, everything above a stale placement that overlaps it, then redraws bottom up, so updates don't change what's on top.
- **Removing a tile's artboard:** `CSSSProject.removeArtboard` calls `forgetTileUse`, which drops it from its sets and detaches its placements, leaving their pixels as paint. `RemoveArtboardEvent` holds a `TileUseBackup` and restores both on undo. Removing a tile from a set, or deleting a set, leaves placements live, because they refer to the artboard.
- **Copying:** `Artboard.deepCopy` copies placements. `copyRegion` (Break Apart) doesn't, the same as shapes.
- **Reflect and Rotate** are refused in the RHS on artboards with placements, because a tile can't be drawn turned yet.
- **File:** `CTSP3File` version 20261102 ends with sets (name, base size, tile names) and placements (target, layer, source, left, bottom). Pixels aren't saved; loading draws placements after every artboard's objects.

**Gotchas found while building this:**
- **Don't call `updatePassVariables` unless something was just drawn with the artboard shader.** After NanoVG no matching program is bound, which raises `GL_INVALID_OPERATION`. `Editor.renderTileThumbnails` returns whether it drew.
- **Offscreen art drawn after NanoVG needs ordinary blending set.** NanoVG leaves premultiplied blending, under which a hidden checker (alpha 0) still adds its color. `ArtboardTileThumbnails.render` sets and restores it. `AnimationPanel.renderPreview` and `ThumbnailCache` draw under the same state, but their checker is opaque. Translucent art in them may be slightly off; this wasn't checked.
- `CSSSProject.deleteVisualLayer` removes the prototype at the next `THE_TEMPORAL` update, so a harness must run that before copying an artboard.

**Known behaviors and limits:**
- When a tile updates, its placements redraw over paint added on top of them on the same layer. Decorations belong on another layer.
- Select Area moves placed pixels as paint and the placement stays put, as with shapes. Erased placement pixels come back when the tile next updates.
- 1- and 3-channel projects have no alpha, so their tile thumbnails still show the checker.
- A tile with a nonvisual layer active shows its values over its art in the thumbnail. Placements use only its visual layers.
- A placement over shapes or lines on its layer lands on top of them when it updates.

**Verification:**
- Harness: `C:/Users/littl/AppData/Local/Temp/claude/C--Users-littl-OneDrive-Desktop-Programming-Eclipse-Workspace-2026-7-CS-Sprite-Studio/3fa18596-052e-4ece-84de-f5e463279122/scratchpad/`, with `build.sh` (compiles to a scratch folder), `tile/run.sh <Class>` (backs up the settings file), and `tile/src/cs/csss/engine/{TileLaunch,TileExit}.java`. `HARNESS=<folder>` runs an older harness folder against this build.
- `TileLaunch` passes all checks. They cover the rules, the grid with a fake non-artboard surface, the tool, events, live updates, stacking, removals, copying, thumbnails read back from the GPU, frames with no GL errors, and a save and load round trip.
- `TileExit` runs the real main loop for 121 frames with the panel open, captures the window, and shuts down with no leak reports. The capture was inspected: the panel, thumbnails, grid and placements all draw.
- `DebugLaunch` 46 and `PaletteLaunch` 67 pass. `NVQLaunch` is 165 of 170: its 5 failures assume `sprites`, `manaseed` and `character` are pre-20261028 files, but the owner has since re-saved them. The harness needs updating; the code doesn't.
- The owner's testing of this section is closed (by 2026-12-04); the placement system it tested was replaced by §21.

**Owner's visual tests (closed; the system was replaced by §21):**
1. Create a set from the RHS tree. In the Project menu the radios switch panels, and clicking the selected one closes it. The brush is forced while the panel is open and comes back when it closes.
2. In Add mode, add a 32x32, then 16x16 and 64x64; a 48x48 outlines red. Thumbnails show no checker.
3. In Place mode, click a non-multiple artboard (red outline, not selected), then a valid one (selected, no tile placed by that click).
4. Switch between 16, 32 and 64 tiles: the grid changes size and only full slots show. Place tiles; transparent parts show what's underneath. Undo, redo and right click work.
5. Close the panel and paint a placed tile: placements update on mouse release, and undo updates them too. Save, reload and export: sets and placements persist and appear in the export.
6. Delete a tile's artboard: placed pixels stay as paint, and undo makes them live again.

## 21. Sprite Studio on STEEL's Tiles (2026-11-08)

**Supersedes §20's level building.** Levels are now built from loaded `.ctst` sets with STEEL's Tiles (`../steels-tiles`, module `net.steelsoftworks.tiles`, packages `net.ss.tiles`, `.map`, `.ui`; MIT-0). Artboard tile sets stay, as what sets are authored from. The `cs.csss.tileset` package, `Place_TileBrush`, `ArtboardTileSurfaces`, `ArtboardTileSetModel`, `TileUpdates`, `PlaceTileEvent` and `RemoveTilePlacementEvent` are gone.

**Owner's decisions for this pass:**
- Level maps live on an artboard as pixels: each map layer draws into a visual layer.
- The old placement system is replaced. Old files' placements load as paint.
- Authoring covers permanent tile IDs, the size rule, groups from Break Apart, a terrain editor, and Export Tile Set.
- The export dialogue chooses the atlas format each time: colors, or indices plus a palette.

**Three panels share one place.** The File panel's Project menu has three radios: Animation Panel, Tile Set Editor and Level Tiles. Opening one closes the others.
- **Tile Set Editor** (`editor/TileSetEditorPanel`, the old panel reworked) authors sets from artboards. It doesn't force a brush; pick an artboard as usual, then press **Add Current Artboard**. It shows the cell size, the selected tile's ID, the picker groups (Rename Group, Delete Group), **Terrains...** and **Export...**.
- **Level Tiles** (`editor/LevelTiles`, which hosts the library's `TilesPanel`) builds levels and forces the **Tiles brush** (`brush/Tiles_Brush`). Its panel has:
  - Load Set and Unload;
  - the picker;
  - map layers;
  - the brush modes;
  - a **Make Level On Current Artboard** button when the current artboard has none.
  
  The primary button does the mode, and the secondary (right) button erases. The overlay (grid, footprints, red refusals, incomplete terrain) is drawn by `Engine` through `Editor.renderLevelTilesOverlay`.

**Authoring (`project/TileSet`, `EnvironmentTile`):**
- **Tile IDs:** each `EnvironmentTile` has a permanent ID from the set's `nextTileId`, which never goes back, so removing a tile never frees its ID.
- **Size rule:** every tile is a whole multiple of the smallest tile, per axis (`acceptsSize`, `fitsWith`). The cell size is the smallest tile. This replaced the base size in Add, Break Apart's menu and `BreakApartEvent`.
- **Groups and terrains** are `net.ss.tiles.TileGroup` and `Terrain` values, replaced whole by `TileSetChangeEvent`, which touches only those two lists. `RemoveTileEvent` keeps a `TileSet.Snapshot` and also strips the tile from groups and terrains (`withoutTile`).
- **Break Apart groups:** after its tiles are added, each Break Apart group that added to a set becomes a picker group of that set. It is named `<source> <n>` and laid out as its selectors were, in the set's cells (`BreakApartEvent.group`).
- **Terrain editor** (`ui/menus/TerrainEditorMenu`), which edits through `TileSetChangeEvent`:
  - New Terrain takes the selected tile's size;
  - Rename, Delete and the color cycle;
  - tiles of the terrain's size are clicked in or out, and a tile belongs to one terrain at most;
  - for the selected terrain tile: weight, Avoid Repeats, and a 3 × 3 grid that cycles ~~any, empty, own, and other terrains of the same size~~ **(since 2026-12-11) own, empty, other terrains of the same size, then any**. Corners stay disabled unless both edges beside them are the terrain's own;
  - **The "any" trap (fixed 2026-12-11):** the owner's `homestead_tile_set.ctst` had every "not grass" neighbor stored as any, because one click on an own neighbor wrapped to any. Any matches the terrain too, and the matcher doesn't prefer specific tiles (spec §3.7.3), so all 21 tiles fit interior cells and fills came out random. Now: one click gives empty; an any the matcher counts (an edge, or a corner whose edges are both own) is drawn with muted gray text; such tiles get a 9 px orange mark on their thumbnail, a tooltip note, and an orange warning under the 3 × 3 grid. When an edge becomes own and enables a corner, that corner starts as own instead of any. The owner chose this over changing the spec's matching (preferring fewer anys), which wasn't done. `delete` still turns references to a deleted terrain into any, which now shows the warning;
  - ~~the count of missing shapes, with up to 4 drawn as `#`/`.` text~~ replaced on 2026-12-10 by a **Coverage...** button under Color, which opens (or, pressed again, closes) `ui/menus/TerrainCoverageMenu`. The owner found the `#`/`.` text unreadable. The chart follows the terrain editor's selected terrain and tile, and closes with it:
    - all 47 shapes as 3 × 3 pictures (48 px squares, mask order): the middle cell is the tile, outlined white; cells in the terrain's color are the terrain, gray is anything else, and corners the corner rule ignores are left blank. A header gives "N of 47 shapes covered" and a legend;
    - borders: red when no tile with a weight above 0 fits (own cells dimmed), yellow when the selected terrain tile fits, gray otherwise;
    - the tooltip names the shape's own directions and the tiles that fit it, marking weight 0;
    - **click:** a shape some tile fits selects the next such tile after the selected one (cycling); a shape no tile fits gives the selected tile that shape through `TerrainEditorMenu.giveShape` (own bits → the terrain, other counted neighbors → **empty**, ignored corners → any), one undoable `TileSetChangeEvent`. Empty, not another terrain, is the default for "anything else"; the 3 × 3 buttons change it;
    - not done, from the suggestions: grouping shapes by kind (edges, corners…), counts on covered shapes, a full-width strip;
  - **(2026-12-11, replacing the 2026-12-10 artboard preview at the owner's request)** the middle **Terrain** group shows the tiles of the terrain's size as **64 px thumbnails** instead of names, several per row. A member has a border in the terrain's color, the selected tile a white 3 px one, and a tile in another terrain is tinted gray (`nk_image_color`). The tooltip gives the name and status. Clicks work as before: a member selects it, the selected one is removed, any other is added. The **Terrain Tile** group no longer draws the artboard; under the 3 × 3 buttons it shows **"Artboard: <name>"** (the name was moved there from the group's top). The thumbnails are a second `ArtboardTileThumbnails` owned by `Editor` (`terrainThumbnails`, freed on the render thread at exit), because the terrain editor's set needn't be the Tile Set Editor's current one. The menu sets the set each layout (`Editor.showTerrainThumbnails`) and null when it closes or the set is deleted; `Engine` draws them (`renderTerrainThumbnails`) only while a set is shown and out of date. `editor/ArtboardPreview` was deleted. The dialogue stays 680 pixels high. **Limit:** two terrain editors of different sets open at once would take turns redrawing the thumbnails.
  
  Deleting a terrain sets other tiles' references to it back to any.
- **Export** (`ui/menus/ExportTileSetMenu`, `project/io/TileSetExporter`). The dialogue asks for:
  - the set ID (`namespace/name`, with a slash; CTST refuses colons);
  - display name and revision (prefilled with the last export plus 1);
  - folder (a dropped folder fills it) and file name;
  - colors or indices.
  
  The exporter writes:
  - **Atlas:** groups laid out as their grids, then the other tiles, by shelf packing about √(area) wide, each tile drawn once. Art is each tile artboard's visual composite, read on the render thread.
  - **Indexed art:** the atlas holds a palette column in R and a row in G, with A = 0 for empty; the palette image `<file>.palette.png` holds each color used, in order first met.
  - **`.nvq`,** only if a tile artboard has tags or nonvisual data. It is the whole project's NVQ document, named `<namespace>/<file>`, and each tile links to its artboard's frame.
  - **`.ctst`,** with producer metadata.
  - **PNGs** are written and read with **ImageIO**. The program turns on `stbi_flip_vertically_on_write` globally, and `BMP`'s static initializer turns on `stbi_set_flip_vertically_on_load` globally, so stb gave flipped atlases.

**Loading sets (`project/TileLibrary`, `SCShutDown`, owned by `CSSSProject`):**
- **Load Tile Set** (`ui/menus/LoadTileSetMenu`) takes a dropped or typed path; quotes are stripped. Files are found by convention:
  - an image name is relative to the `.ctst` file;
  - a sibling `<image>.palette.png` means the image is indexed;
  - an NVQ document `ns/name` is `name.nvq` beside it.
- The `.ctst`, images, palettes and `.nvq` bytes are all kept in the project file, so it opens anywhere.
- Joining problems are shown in a notification, and the set still loads.
- `LoadTileSetEvent` and `UnloadTileSetEvent` are undoable. Unloading is refused while a level uses the set (`CSSSProject.levelsUse`), and a set ID that is already loaded is refused.
- Images become lookups into the project's visual palette once, at load, plus a GL texture for the picker (freed on unload and in `shutDown`).

**Levels (`project/LevelMap`, a `TileMap.Listener`):**
- `Artboard.levelMap()` is null until **Make Level** (`MakeLevelEvent`, undoable).
- **Shallow copies:** they have no level of their own. `CSSSProject.levelArtboard` maps a copy to its source.
- **Coordinates:** cell (0 , 0) is the artboard's top-left pixel. A tile at (c , r) has `leftX = c · cellW` and `bottomY = height − r · cellH − tileHeight`. The brush's bounds are the artboard in cells, so footprints past the edge are refused.
- **Bindings:** a new map layer draws into the visual layer that was active when it was made. `LevelMap.bind` moves a layer's tiles to another visual layer (no UI yet). Several map layers may share a visual layer.
- **Pixels:** each anchor is a `TilePlacement` (a `LiveObject`) drawing from `TilePixels`, the loaded image's lookups. `tilesChanged(box)` compares the box's anchors with the placements and adds or removes them. `CSSSProject.removeTilePlacement` lifts overlapping placements above the removed one and redraws them, so stacking stays right.
- **Undo:** `LevelTiles`' sink applies each batch at once on the render thread; from the UI thread it is posted there. A stroke's batches become one `TileMapEditEvent` when the stroke ends; panel changes are one event each. The event's first `_do` is a no-op. Undo applies the inverses newest first, and redo applies the batches again.
- **The panel follows** the current artboard's level each update while showing, keeping the brush's mode, selection and terrain. `findCurrentArtboard` doesn't switch artboards during a Tiles brush stroke.
- **Copying:** `Artboard.deepCopy` copies the level through `save`/`load`, binding by visual layer name.

**File (`CTSP3File` 20261108, `LEVELS_FILE_VERSION`):**
- After the appended animations, the file holds:
  - the authored sets: name, next ID, tiles (artboard name, ID), selected index, groups, terrains (8 neighbors each), and the export settings;
  - the library: source path, `.ctst` bytes, then images, palettes and `.nvq`s, each with a present flag and bytes;
  - the levels: artboard name, level seed, `EditCodec` bytes of `contentBatch()`, and bindings by visual layer name.
- Placements aren't saved: `saveProject` withdraws them with the other objects, and levels draw them again on load.
- **20261102 files:** sets load with IDs given in order. Each old placement is drawn once from its source artboard's composite (`TilePixels.OfArtboard`), then removed from its layer and detached, leaving paint.

**Gotchas:**
- STEEL's Tiles set IDs are `namespace/name`.
- Don't use stb_image or stb_image_write for files other programs read: the flips above are global. Note that importing a BMP leaves later `SCPNG` loads flipped too; that existing bug wasn't touched.
- `TileBrush.layer` is 0 until a layer is chosen. The brush's bounds are only set by `LevelTiles.updateBrush`, which the Tiles brush runs every frame.

**Known limits:**
- **Bindings:** they can't be changed in the UI. Deleting a visual layer leaves its map layers drawing nowhere; they rebind to the active layer only when the file is loaded again.
- **Old files:** an old placement whose source itself had placements later in the file draws without them.
- **NVQ export:** the exported `.nvq` holds every artboard of the project, not only the tiles.
- **Terrain editor:** it shows tile names, not thumbnails.
- **Reflect and Rotate** are refused on artboards with a level, as before.
- **Not checked by the harness:**
  - loading an old 20261102 file;
  - the dialogues and the panels' own buttons by hand;
  - exporting with nonvisual data.

**Verification:**
- **STEEL's Tiles:** `mvn install`, 41 tests pass. `TilesPanel.sets(TileSets)` was added after them for switching projects.
- **Sprite Studio** compiles into the job temp folder with `compile.sh`.
- **Harness:** `job tmp/h2/cs/csss/editor/TilesLaunch.java`, run with `run_tiles.sh`, which backs up `program/user settings2`. All 44 checks pass, and it shuts down cleanly with no leak reports. It checks:
  - IDs and the size rule;
  - remove and undo with groups;
  - Break Apart making a 2 × 2 group;
  - color and indexed exports read back with `CtstReader`;
  - loading both into a fresh project with no problems;
  - Make Level through the host;
  - layer and attach batches through the sink;
  - placing a tile and a group, with exact pixels;
  - refusal off the edge;
  - undo and redo as one stroke;
  - an isolated terrain cell picking its island tile;
  - right-click erase;
  - save and reload with the level, library, pixels and tile count;
  - three window captures.
- **Captures:** they show both panels, the level's tiles on the canvas and the grid overlay.

**Owner's visual tests (closed, complete, 2026-12-12):** all 14 passed the owner's hand testing.
1. **Authoring:** open the Tile Set Editor. Make a set and add four artboards: 16 × 16, 16 × 16, 32 × 16 and 24 × 16. The last is refused with the size-rule message. Check the cell size and tile IDs. Remove a tile and add another: it gets a new ID.
2. **Break Apart:** Break Apart a sheet with Create Tile Set. The set has one group per Break Apart group, laid out like the sheet. Rename and delete a group, then undo.
3. **Terrains:** select a 16 × 16 tile, then press Terrains... and New Terrain. Click tiles in and out and set their neighbors; corners stay disabled until both edges beside them are the terrain's own. The covered count in Coverage... rises (test 13). Undo each change.
4. **Export:** export once as colors and once as indices to a folder. Check the `.ctst`, the PNGs, and the palette PNG, and that the atlas isn't flipped.
5. **Loading:** in another project, open Level Tiles and press Load Set. Drop each `.ctst`. Problems, if any, show in a notification. A duplicate set ID is refused.
6. **Make a level:** select an artboard and press Make Level On Current Artboard. Add a layer (16 × 16), attach the set, and place tiles and a group. Right click erases. Footprints past the edges show red.
7. **Terrain painting:** paint terrain. Check borders, corners and variety, and that Re-roll changes a tile.
8. **Switching artboards:** click another artboard: the panel switches levels and keeps the brush.
9. **Undo and saving:** a stroke undoes as one step; redo works. Save, reload and export the artboard: the tiles persist and appear in the export.
10. **Unloading:** unload a set a level uses: it's refused. Unload an unused one, then undo.
11. **Old file:** open an old file with placements: their pixels are kept as paint.
12. **Terrain tile thumbnails (added 2026-12-11):** in Terrains..., select a terrain. The middle group shows the tiles of its size as thumbnails, not names; hovering one gives its name. Click one: it joins the terrain with a border in the terrain's color, is selected with a white border, and the right column shows its settings with "Artboard: <name>" under the 3 × 3 buttons, and no image there. Click it again: it leaves the terrain. A tile in another terrain is grayed and can't be added. Paint on a tile's artboard with the dialogue open, or switch the shown palette: its thumbnail follows. Close the Tile Set Editor panel, or select another set there, with the terrain editor still open: the thumbnails stay. Close the dialogue and exit: no leak report.
13. **Coverage chart (added 2026-12-10):** in Terrains..., select a terrain. The Terrain group shows Color, then Coverage..., then the tiles, with no `#`/`.` text. Press Coverage...: a Terrain Coverage window opens to the right with 47 pictures, all red for a new terrain. Hover one: the tooltip names its directions. Select a terrain tile, then click a red shape: the tile's 3 × 3 buttons change to match, the shape's border turns yellow, the count rises, and undo reverts it. Click a covered shape: its tile is selected; with two tiles of one shape, clicking again alternates. Set a tile's weight to 0: its shapes go red and the tooltip says weight 0. Select another terrain: the chart follows. Press Coverage... again: it closes. Close the terrain editor with the chart open: both close.
14. **Any trap (added 2026-12-11):** open the project the Homestead set was authored in, then Tile Set Editor, Terrains.... Most Grass thumbnails carry an orange corner mark; select one: its "any" buttons have gray text and an orange warning shows under the grid. Click a gray "any" edge: it becomes Grass; click again: empty. Make a new terrain tile (all Grass), click one edge once: it's empty, not any, and its corners show "-". Click it twice more (with no other terrain): any, then Grass again, and the two corners beside it come back as Grass, not any. Fix the set's edges to empty, export, reload the set in Level Tiles and repaint the filled region: interior cells are only the full-grass tiles (10, 11, 19).

## 22. Steam Workshop flow (2026-12-10)

After the scripting cleanup (§9), the Workshop upload flow was reworked. The aims: it can't crash the app, Steam is the record of the user's items, scripts are checked before upload, items carry the API version, and a downloaded script asks before it first runs. **The owner's testing is pending** (checklist below). The owner plans to replace the 7 old-API items after this ships (deployment order below).

### Layout and data (`cs.csss.steamworks`)
- **Steam is the record.** The Update menu lists the user's items from a Steam query (`Engine.getCreatedWorkshopItems`, finished on 2026-12-10; it was `@InDevelopment`). It covers the first page, up to 50 items. The query runs on the main thread; `SpriteStudioSteamWorkshopCallbacks.onUGCQueryCompleted` reads it with the right index and releases it on every path.
- **Local folder per item:** `program/workshop/items/<decimal ID>/`.
  - `content/` is what `setItemContent` uploads: a copy of the script plus the `.ctsim` item meta file (its tags). It is emptied and copied again for every upload.
  - `local.properties` holds the visibility, because steamworks4j 1.9.0's `SteamUGCDetails` doesn't return it. Without a record, the Update menu leaves visibility unset and the user must choose, so an item is never silently made Public.
- **Retired:** `.ctswm`, `program/workshop/creations/` and `backups/`, and folders named by title. Nothing reads them now; the owner deletes them by hand after the migration.
- **`WorkshopItemData`** is now the data of one upload (ID, title, description, type, visibility, tags, script, preview or `null` to keep Steam's, change note), plus the `.ctsim` read/write and `IDString` (unsigned decimal, as Steam shows it).
- **Tags:** `{type.asTagName() , "Script" , ScriptApi.VERSION_TAG}`, so `Artboard|Project|Brush|Exporter`, `Script`, `API 1`. `ScriptType.fromTagName` maps a tag back to a type, or to `null` for the retired ones. The Update menu marks items without `API 1` or a current type "(old API)".

### Upload flow (`WorkshopUploadHelper`)
- **One upload at a time.** `pending` holds its data; `busy()` is true from the request until Steam answers. Both menus and their finish refuse with "A Workshop upload is in progress" while it is set.
- **New item:** `beginNewItem` calls `createItem`.
  - `onCreateItem` OK → `created(ID)` stages and submits "Initial upload".
  - Any other result → `creationFailed()` clears it. Unknown results no longer throw.
  - The old `THE_TEMPORAL` wait on `newItemUpdateInProgress`, which leaked on failure, is gone.
- **Update:** `beginUpdate` stages and submits at once. The preview is set only if a new PNG was dropped. The title can change freely, since folders are named by ID.
- **`submitted`** (from `onSubmitItemUpdate`):
  - OK writes `local.properties` and says so;
  - a failed first submit of a new item deletes the item, so no empty item is left, and the message names the `SteamResult`.
  - Staging errors also end the upload (and delete a new item).
- **Deleting:** the Update menu's Delete button (with a confirm box) calls `deleteItem`. `onDeleteItem` OK removes the item from the download list and the query results, and deletes its local folder (`forgetItem`).
- **Progress:** `WorkshopUploadProgressWindow` (not a dialogue, so work continues) polls `getItemUpdateProgress` each frame with one owned `ItemUpdateInfo`, remaking its text only when the numbers change. It closes itself when `busy()` is false.
- **Checking:** `EditWorkshopItemMenu.tryFinish` calls `JythonScriptExecutor.validate(file , type)`, which is `load` as a run does it. A failure is reported through `ScriptErrors`, so the user sees the same notification a run would give, and the menu stays open.

### Menus (`cs.csss.ui.menus`)
- **`EditWorkshopItemMenu`:**
  - the type and visibility radios use steel-core's supplier form, so they show the `type` and `visibility` fields;
  - changing type clears the chosen script;
  - the picker lists only `.py` files; a click selects, and a click on the selected one deselects;
  - names are checked against the query's titles, excluding the item being edited;
  - the PNG check moved here, and the upload menu's buggy override is gone.
- **`SteamWorkshopItemUpdateMenu`:**
  - shows "Loading..." until the query answers;
  - the labels are made once per result set, and selection is by identity, so it allocates nothing per frame;
  - selecting an item fills the name, description, type (from tags), visibility (local record) and script (the local script with the staged copy's name, if it exists);
  - change notes may be as long as descriptions (8000).

### Downloads and the trust prompt
- **`WorkshopDownloadHelper`:**
  - `addDownloadedItem` returns after replacing an entry (it used to add duplicates);
  - `tagsForInstallInfo` throws `FileNotFoundException` for a missing folder or `.ctsim`, so callers skip the item instead of crashing;
  - `onUnsubscribeItem` removes the item;
  - new `itemFor(File)` finds the installed item whose folder holds a script.
- **`WorkshopTrust`** (`SCShutDown`, owned by `Engine`, freed in `Engine.shutDown`): approvals in `program/workshop/trusted items.txt`, one `<ID> <script lastModified>` per line, read once into a `HashSet`. `ItemInstallInfo` has no timestamp in 1.9.0, so the script file's modification time stands in; Steam rewrites the file on update, so updates ask again.
- **`Engine.confirmWorkshopScript(file , onApproved)`:**
  - runs `onApproved` at once for local or approved scripts;
  - otherwise it asks with a `ConfirmationBox` ("This script is from the Steam Workshop. Workshop scripts can do anything a program can. Run it?").
  - It's called from `startSelectScriptMenu`, which covers artboard, project and exporter scripts, and from `Editor.chooseScriptBrush`. The brush is now made, and made current, in its callback.

### Steamworks partner site (owner)
The app's Workshop tag list must hold `Artboard`, `Project`, `Brush`, `Exporter`, `Script` and `API 1`, and drop `Simple`, `Modifying`, `Selecting` and `Palette`. Raising `ScriptApi.VERSION` means adding the new `API n` tag there first.

### Deployment order (owner)
1. Update the tags on the partner site.
2. Test the steps below with the dev build, using Private items, then delete the test items.
3. Delete the 7 old items, from the Update menu (they show "(old API)") or on the website.
4. Deploy the build.
5. Re-upload Public:
   - `artboards/GrayGradient.py`, `ColoredGradient.py` and `Mandelbrot.py`;
   - `GradientSelection.py`, which replaces GradientRegionBrush;
   - `SelectionToArtboard.py`, which replaces SubRegionToArtboard;
   - `exporters/ExportRaw.py`.

   Random Color Palette has no successor.
6. Delete `program/workshop/creations/` and `backups/`.

### Harness
`ScriptLaunch` gained 11 checks, now 91 of 91:
- `validate` passes a good script quietly;
- it fails a wrong version, a missing function, a syntax error, and the wrong type's function, each with the run-time message;
- `fromTagName`, `VERSION_TAG` and `IDString`;
- the `.ctsim` round trip;
- `itemFor` returns `null` for a local script, which runs without asking.

Steam itself can't be scripted, so everything else is the owner's.

### Known limits
- Only the first 50 of the user's items are listed.
- Visibility comes from this computer's record. On another computer, the user picks it again when updating.
- `UGCQuery.setReturnAdditionalPreviews` calls `setReturnChildren` (unused; flagged, not fixed).
- The trust prompt names the file and says it is from the Workshop, but not the author (that would need another query).

### Owner's tests (pending; Private items only, Steam client running)
1. **Bad script:** in the upload menu, choose a copy of a script edited to `scriptApiVersion = 0`. Upload is refused with the version notification, the menu stays open, and nothing appears on your Workshop page.
2. **New item:** upload `artboards/GrayGradient.py` as "Test Gray", Private, with a PNG.
   - The progress window counts up, then "Upload Successful".
   - On Steam: Private, with tags `Artboard`, `Script`, `API 1`.
   - `program/workshop/items/<ID>/content/` holds the script and `GrayGradient.ctsim`.
3. **Cancel:** open the upload menu and Cancel; it opens again normally.
4. **Update menu:**
   - "Loading..." then Test Gray (Artboard) and the 7 old items marked "(old API)".
   - Select Test Gray: the name, description, Private, Artboard and the script are filled in.
   - Rename it "Test Gray 2", change the description, and Update.
   - On Steam: the new title, still Private, and the preview unchanged.
5. **Second update** with a change note succeeds (the old read-only `.ctswm` bug).
6. **New script:** update it with `Mandelbrot.py`. The item holds only `Mandelbrot.py` (check after subscribing).
7. **Subscribe** to Test Gray 2:
   - Run Artboard Script lists Mandelbrot from the Workshop.
   - Running it asks first; Cancel does nothing, and Run runs it.
   - Running it again doesn't ask.
   - After another update of the item, it asks again.
8. **Unsubscribe:** the script leaves the list without a restart.
9. **No duplicates:** after test 7's update, the script appears once.
10. **Delete** Test Gray 2 from the Update menu (confirm box). It leaves Steam and the list, and `items/<ID>/` is gone.
11. **Failure:** with Steam offline, or signed out, upload. You get a notification naming the Steam result, no crash, and no empty item afterwards.
12. **Regression:** local scripts and script brushes run without a prompt; Post to Workshop and Update open as before.

## 23. Resizable bottom panels (2026-12-11)

The Animation Panel, Tile Set Editor and Level Tiles share one space and can be shrunk by dragging their top edge with STEEL Core's `SCEUnidirectionalResizeWidget`. **The owner's testing is closed, complete** (2026-12-11); the checklist below is kept as a record.

**Owner's decisions:**
- One top is shared by all three panels.
- It is remembered for the session only, not saved in `program/user settings2`.
- Dropping the edge within 8 px of the default goes back to following the color panel.
- The panel may be dragged over the UIs above it.

**Library changes (owner approved):**
- **steel-core:** `SCEUnidirectionalResizeWidget` gained `setEdges(left , right , top , bottom)`, so only some edges can be grabbed (the constructor still enables both edges of each axis it's given), and `hovering()`/`dragging()`. Installed with `mvn install -DskipTests`.
- **steels-tiles:** `TilesPanel.ui()` returns its window. Installed with `mvn install` (tests pass).

**`editor/ui/PanelSlot`** (owned by `Editor`):
- It now holds the slot's edges: `leftX`, `topY`, `width` and `height`. These replace the static `AnimationPanel.placement*` helpers, which were removed along with `AnimationPanel.MIN_SIZE`.
- `topY` is `LHSPanel.belowColorPanelY()` until the user drops the edge somewhere else (`customTop`). It is clamped so the slot stays on screen and at least `MIN_DRAGGED_HEIGHT` (300) high; the playback column needs about that much. `height` still has the old 200 px floor for tiny windows.
- `attach(ui)` installs the four setters and makes that UI's widget, with the top edge only, the interact control, and a 300 px minimum. There are three widgets, one per panel. Both tile panels still take suppliers in their constructors; `Editor` passes the slot's, then attaches.
- `update(context , showing)` runs from `Engine.enqueueRender` right after Nuklear renders (`Editor.updateResizers`), on the render thread, so the triangle draws over the UI. It updates only the showing panel's widget.
  - When a drag begins, the widget clears the positioner's vertical setters, so the drag's direct `topY`/`height` hold the panel in place.
  - When the drag ends, the slot reads the dropped top, snaps it or stores it, and puts the setters back. The bottom keeps following the RHS.
- `engaged()` (hovering or dragging) is part of `Editor.cursorInBoundsForBrush`. The triangle's hot zone reaches about 24 px above the panel, over the canvas, so a press there neither paints nor changes the current artboard.
- `Editor.moveCameraToFit` uses `panelSlot.topY()` while any of the three panels shows. Level Tiles used `belowColorPanelY` before.

**Known limits:**
- While dragging, the top isn't clamped to the window until the drop.
- The hot zone above the panel's default position overlaps the bottom of the color panel, where the triangle also appears; a press there also reaches the color panel.

**Owner's visual tests (closed, complete, 2026-12-11):**
1. Open the Animation Panel. Hover just above its top edge: a triangle follows the cursor. No triangle shows on the bottom, left or right edges.
2. Drag the edge down: the panel shrinks and stops at 300 px high, with the filmstrip still whole. Drag it up over the color panel and the File panel: it covers them.
3. Hover or drag the edge over an artboard with the pencil: nothing is painted, and the current artboard doesn't change.
4. Close the panel and open the Tile Set Editor, then Level Tiles: each opens at the dragged top. Reopen the Animation Panel: same top.
5. Drop the edge about 5 px from its default: it snaps back and follows the color panel again. Minimize and restore the color panel to see it follow.
6. With a custom top, make the window smaller: the panel stays on screen, at least 300 px high where the window allows, and its bottom follows the RHS.
7. Go To an artboard with a panel open: the artboard fits above the panel's current top.
8. Restart: the panels are back at the default top.
9. With `-mt`, repeat tests 1 and 2.

### The color panel's width (2026-12-11)

The color panel (the LHS's tabbed window with Colors and Palette) can be widened or narrowed by dragging its right edge. It uses the same widget with `setEdges(false , true , false , false)`, so no STEEL Core change was needed. **The owner's testing is closed, complete** (2026-12-11).

**Owner's decisions:**
- Each tab keeps its own width. The value picker for nonvisual layers uses the Colors tab's width.
- The picker's height stays fixed, so the panel's height doesn't change and nothing below it moves.
- The edge can't be grabbed while the Customize window is open, since that window sits 4 px from the edge.
- Widths are remembered for the session only.

**Code (`LHSPanel`):**
- The widths are `colorsWidth` (default 240) and `paletteWidth` (default `PaintersPalette.PANEL_WIDTH`, 360). `sizePanel` applies the selected tab's width when the tab or mode changes.
- `updateResizer(context , rhsLeftX , blocked)` runs on the render thread from `Editor.updateResizers`, before the slot's resizer.
  - It is skipped while the panel is minimized, before a project exists, while Customize shows, or while the slot's edge is being dragged.
  - While a drag is under way it clamps the width to `[min , RHS left − 4 − panel left]` and stores it for the current tab. The minimum is 200 on Colors and 260 on Palette, which keeps the region list and some cells.
- `resizerEngaged()` is part of `Editor.cursorInBoundsForBrush`, as the slot's `engaged()` is.
- **The two hot zones overlap** at the color panel's bottom right corner, since the slot's top is 4 px below the panel. A drag under way keeps its edge; otherwise the color panel's edge wins and the slot is updated with no panel that frame (`PanelSlot.dragging()` was added for this).
- Things that read the panel's right edge follow it: the Customize window and `LHSPanel.rightX()` (used by Go To). The brush strip and the bottom slot are placed from the strip, so they don't move.

**Owner's visual tests (closed, complete, 2026-12-11):**
1. With a project open, on the Colors tab, hover just right of the color panel's right edge: a triangle follows the cursor. None shows on its left, top or bottom edges.
2. Drag it right: the picker widens and its height doesn't change. Drag it left: it stops at 200 px. Drag far right: it stops 4 px short of the RHS.
3. Switch to Palette: it opens at its own width (360 by default). Drag it, switch back to Colors and back again: each tab keeps its own width. Palette stops at 260 px.
4. Activate a nonvisual layer: the value picker uses the Colors width.
5. Open Customize: no triangle appears at the edge, and the customizer opens against the dragged edge. Close it: the triangle works again.
6. Minimize the color panel: no triangle at its title bar.
7. Hover or drag the edge over an artboard with the pencil: nothing is painted.
8. Near the color panel's bottom right corner, with the Animation Panel open: one press drags only one edge.
9. Go To an artboard with the panel widened: the artboard fits right of the panel.
10. Restart: both tabs are back at their default widths.

## 24. RHS panel refactor (2026-12-11)

The RHS is two windows: the tabbed tree on top and the Inspector under it. The owner asked for a refactor; this is its first step. **The owner's testing is closed, complete** (2026-12-12).

**Done in this step (`RHSPanel`):**
- **The Inspector has a title bar ("Inspector") and a minimize button:** `UI_TITLED|UI_BORDERED|UI_ICONIFYABLE|UI_UNSCROLLABLE`. Its contents are sized from its content region, so the title bar just takes from the list.
- **It follows the tree's window:**
  - Its top is a `topYSetter` (`inspectorTopY`) instead of `positioner.below(ui)`. While the tree is expanded the Inspector sits flush under it, as before. While the tree is minimized it sits 4 px under the tree's header, which holds **every row of tabs** (`SCETabbedUserInterface.headerHeight()`, rows × row height). The first version used a one-row title height and covered the lower rows of tabs (owner's review, 2026-12-12).
  - STEEL's `minimized()` never turns true, so minimizing is detected as in `LHSPanel`: the tree's layout sets `treeLaidOut`, and `updateWindows`, once per frame before layout, copies it to `treeExpanded` and clears it. It isn't updated while the palette editor hides the tree, since a hidden tree isn't a minimized one.
  - **steel-core:** `SCETabbedUserInterface.headerHeight()` was added (2026-12-12): the tab strip's `rowCount * rowHeight` from the last layout, which runs every frame even while minimized. Installed with `mvn install -DskipTests`.
- **`bottomY()` no longer moves with minimizing.** It is the tree's top plus both windows' heights, the same value as before while both are expanded. The bottom slot (§23) sizes itself from it, so minimizing either RHS window doesn't change the Animation Panel's or the tile panels' bottom.

**Owner's visual tests (closed, complete, 2026-12-12):**
1. The Inspector has a title bar reading "Inspector" with a minimize button, and its contents fit under it with no clipping or scrollbar change.
2. Minimize the Inspector: it collapses to its title bar under the tree. Expand it again.
3. Minimize the tree's window: the Inspector moves up to just under the tree's last row of tabs, covering none of them. Narrow or widen the window so the tabs wrap onto more or fewer rows: the Inspector follows. Expand the tree: the Inspector goes back under it.
4. Minimize both: two title bars stacked at the top right.
5. With the Animation Panel open, minimize either RHS window: the Animation Panel's bottom doesn't move.
6. Open the palette editor and close it again: the Inspector is placed as before.
7. No project open: the tree shows its message, and the Inspector stays hidden as before.

### Step 2: the bottom slot widens while the Inspector is minimized (2026-12-13)

A minimized Inspector leaves the bottom right corner empty, so the panel in the bottom slot (§23) can be dragged into it.

- **`RHSPanel`** detects a minimized Inspector like the tree: the Inspector's layout sets `inspectorLaidOut`, and `updateWindows` copies it to `inspectorExpanded`. It does this only if the Inspector was in Nuklear for the frame just laid out, so the frame it is added back after "no project" doesn't read as minimized. New accessors: `inspectorMinimized()` and `rightX()`.
- **`PanelSlot`:**
  - Each panel's widget now has the right edge too. `update` turns it on each frame with `setEdges(false , rhs.inspectorMinimized() , true , false)`. A drag already under way finishes even if the Inspector is expanded meanwhile.
  - The right edge can't go left of its default, beside the RHS column: the widget's minimum width is set to the default width each frame. It can't go past the column's right side, `rhs.rightX()`: the width is clamped after each update while dragging.
  - On drop, if the Inspector is minimized, the right edge is stored in `customRight`, clamped. Dropping it within 8 px of the default forgets it. A top drag leaves the width as it was, so it stores the same right edge again.
  - `width()` uses `customRight` only while the Inspector is minimized. Expanding the Inspector puts the panel back beside the column, and minimizing it again brings the dropped width back (session only, like the top).
  - `followSlot` now reinstalls all four setters after a drag, since a right drag clears `leftXSetter` and `widthSetter`.
  - `engaged()` covers the right edge too, so a press there doesn't reach the canvas.
- **Known overlap:**
  - A slot dragged above the tree's bottom and widened covers the tree's lower left. This is the same overlap the top drag already allows.
  - The right edge's hot zone (about 24 px) reaches into the minimized Inspector's title bar and, if the slot is tall, the tree's left side.
- No library changes.

**Owner's visual tests (pending):**
1. Open the Animation Panel with the Inspector expanded: hovering the panel's right edge shows no triangle.
2. Minimize the Inspector, then hover the panel's right edge: a right-pointing triangle appears. Drag right: the panel widens into the empty corner. It stops at the column's right side, and can't be dragged narrower than its default.
3. Expand the Inspector: the panel goes back to its default width, beside the column. Minimize it again: the dragged width comes back.
4. With the Inspector minimized, drag the right edge back to within 8 px of the default and drop: it snaps back. Expand and minimize the Inspector: it stays at the default.
5. Hide the Animation Panel and open the Tile Set Editor, then Level Tiles: each uses the same dragged width while the Inspector is minimized.
6. Drag the top edge while the panel is widened: the width doesn't change, and the top still works as in §23.
7. Pressing on the right edge's triangle doesn't paint on the artboard under it.
8. Resize the program's window while the panel is widened: it stays within the column's right side.
9. Minimize the tree as well as the Inspector: still works, and the panel's bottom stays where it was.

## 25. 1.0 release review and dead code removal (2026-12-12)

Sprite Studio 1.0 will replace the beta on Steam. As preparation, the owner asked for a review of dead code, repeated logic and agent-written code, with Engine, Editor, Artboard and CSSSProject read in full. The review was given in chat; this section records what was done with it.

**How it was checked:**
- Class reachability: jdeps over `target/classes`, starting from `Launch` and the classes the bundled scripts import.
- Method reachability: a name-reference scan repeated until nothing changed, so a method that only dead methods call counts as dead.
- Clones: a detector over normalized 8–10 line windows.
- Jython can call any public member of an exported package, so "unused" means unused by the app and the bundled scripts.

**Removed (owner's decision):**
- **The `misc/files` binary format framework**, which nothing instantiated: `FileComposition`, `FileFormat`, `FileEntry`, `FileEntry2`, `FileStructureEntry`, `Composable`.
  - `CSFile` lost its `composition` field, its three-argument constructor, and `copyInto`/`read`/`write`, which did nothing with the always-null composition.
  - `CSFolder.createFile(name , composition)` became `createFile(name)` (its one caller, `ArtboardPalette.dumpToFile`, passed null), and both `createFiles` went.
- **The old NanoVG vector text:** `VectorText`, `VectorTextMenu`, `NamedNanoVGTypeface`, `Engine.loadedFonts` and `initializeNanoVGFonts`, `Engine`/`Editor.startAddText`, the commented-out Add Text button in `FilePanel`, and CSSSProject's text box members (`vectorTextBoxes`, `currentText`, `freemoveText` and its accessors, and the text branches of `runFreemove`).
  - Startup no longer loads every font in `assets/fonts` into NanoVG; nothing draws NanoVG text. Add Text (§8) rasterizes with stb_truetype and is unaffected.
  - `CSSSProject.renderEverything` only added vector text to `renderAllArtboards`, so `Engine.enqueueRender` calls `renderAllArtboards` instead.
- **Classes nothing reached:** `misc/ranges` (the whole package), `SelectionAreaBounder2`, `QuickUITheme`, `StaticLayerDataStore`, `DynamicLayerDataStore`, `NkCursorAndNkImageAndTexture`, `NkImageAndTexture`, `DefaultArtboardGraphic`, `ProgressBar`, `ModifyPaletteDirectEvent`, `SetActiveArtboardEvent`, `NotEventTypeException`, `CSByteFunction`, `@InDevelopment`. Also `FrameTimeMenu`, with its only caller `Engine`/`Editor.startAnimationFrameCustomTimeInput`, and `ProjectShapesIterator`, with `CSSSProject.allShapes`.
- **`Artboard.putColorInImage3`** (both overloads), which was identical to `putColorInImage2`. `ModifyArtboardImageEvent._do` and `Artboard.replace(… , Pixel)` call `putColorInImage2` now.
- 31 files in all: 395 sources became 364.

**Owner's decisions on the rest of the review:**
- The other unused methods (33 in Artboard, 27 in CSSSProject, 5 in Engine, 10 in Editor, and some in utility classes) stay for now; a later pass decides. When they go, **keep `Artboard.getRegionOfIndexPixels2`**: a non-blending read (a region's top layer pixels, without compositing) for script writers who want to skip the compositor.
- `Replace_AllBrush` keeps reading the top layer's pixel (`getIndexPixelAtIndices`), not the composite.
- Left without callers by this pass, for the later one: `SelectionAreaBounder.moveCorner`, `FileOperations.getDouble`/`putDouble`, `UIUtils.timeInput`.

**Version (2026-12-16):** `Engine.VERSION_STRING` is `"1.0.0"`, at the owner's request. It is shown only by the CLI's `-version` and the startup log's `Version:` line. The POM's `<version>` is still `0.0.1-SNAPSHOT`; packaging (§26 Distribution) may want it to match.

**Verification:**
- Clean compile with `javac` into a scratch folder, and `mvn clean compile`.
- Harness `DebugLaunch` (in the 2026-12-12 session's scratchpad), **7 of 7**: the engine starts without the font loading; `ModifyArtboardImageEvent` puts 9 pixels and its undo removes them; `replace` with a color puts 4 pixels and with null removes them; the main loop renders 60 frames with a project open.
- `program/user settings2` was backed up and was unchanged afterward.

**Owner's visual tests (pending):**
1. Start Sprite Studio: it opens as before, with no errors in the log.
2. Edit menu, Add Text: the text dialog lists the fonts in `assets/fonts`; text pastes into an artboard and places as a note.
3. Draw with the pencil in a translucent color over another layer's pixels: it blends as before. Undo and redo.
4. Load a project saved earlier, save it, and load it again.
5. With `-d`, Debug menu, Dump Current Palette: a file appears in `debug/`.

## 26. Command line mode (2026-12-13)

Sprite Studio can run without its window, driven by single-dash switches, so batch files, scripting systems and AI agents can process images with Jython scripts. `SpriteStudioCLI.bat` starts it. Everything below is implemented and was tested from a scratch build and through the batch file (see Verification). **The owner tested it all and closed every test complete on 2026-12-14** (checklist at the end). The owner now has AI agents use the CLI with no prior knowledge of it and relays their reports; several changes below came from those reports.

### Owner's decisions (2026-12-13)
- **Purpose:** automated processing of images with scripts. It is not a CLI for painting.
- **Out:** the pencil, eraser, flood fill, eye dropper, Select Area, shapes, lines and Select Artboard brushes; brush scripts; Level Tiles (building levels); a select command; painting NVQ values by hand.
- **In:** artboard, project and exporter scripts; text; animations; Break Apart; palette editing; layout; NVQ (the schema, Apply Value To Art, origins, tags); tile set authoring (sets, tiles, groups, terrains); every export (images, palettes, `.ctsa`, `.nvq`, tile sets).
- **Lite and Full**, Windows only. No edition gating exists yet; when it is added, the command line mode stays in both.
- **Old-school switches, not JSON.** An earlier plan used JSON lines; the owner rejected it. Batches are piped into standard input.
- **Output:** one plain `ok:` line per command. A failed command stops the rest unless `-keep-going` is given.
- **Workshop scripts** run only if the user already approved them in the app. Local scripts always run.
- **Layout settings** are read from the user's settings and never written; `-layout` changes them for that run only.
- **Steam is never initialized.** `SpriteStudioCLI.bat` sets the working folder to Sprite Studio's folder.

### Continuing work on the CLI (read this first)
This is everything needed to pick the command line mode up cold. The sections after it explain each part in detail.

**Where things are** (package `cs.csss.cli`, LF line endings, not exported from `module-info`):
| File | Role |
|---|---|
| `CliCommands` | The registry. Its static block registers each area in help order, then runs `checkNames`, `CliReference.describe()` and `checkReference`. |
| `CliCommand` | One command: switch, value names (`[X]` optional), options, one optional block, `noProject`/`noEngine`, the action, and the reference fields (`value`, `undo`, `prints`, `note`, `example`, `seeAlso`). |
| `CommandParser` | Splits tokens into `Invocation`s; the did-you-mean suggestion and `distance` (Levenshtein). |
| `CliArguments` | General switches (`-cwd`, `-keep-going`, `-verbose`, `-d`, `-ns`, `-mt`) and the command-line commands. |
| `CliSession` | The loop: command line or standard input, `execute` (run, settle, script errors, print), exit codes, verbose reports. |
| `CliContext` | What actions use: `project()`, `artboard(name)`, `targets(...)`, `path(...)`, `push(event)`, `render(...)`, `print`, `warn`, `verboseLine`, `notFound(...)`, `quote`. |
| `Switches`, `Invocation` | Parsed values and options with typed accessors (`integer`, `optionInteger`, `option`, `occurrences`, `color`, `onOff`), and `echo()`. |
| `CliHelp`, `CliReference` | Help printing and the glossary; each command's full reference. |
| `*Commands` (14 area classes) | `register()` adds the area's commands; private static actions do the work. |
| `SpriteStudioCLI.bat` (project root, CRLF) | Development launcher; see How it works and Distribution. |
Outside the package: `Launch` (stdout swap, exit code), `Engine` (`preinitializeCli`, the CLI branch of the constructor, `run`, `shutDown`, notifications, `workshopScriptRefusal`), `Editor.headless`, `Logging.logTo`, `UserSettings2.readForCli`.

**The life of a command:** `Launch.main` points `System.out` at standard error, then `Engine.preinitialize` parses the command line (`CliArguments.parse`; a usage error exits 2), routes logs (`Logging.logTo`, `SCDebugging.setPrintStreams`), and answers engine-free commands (`-help`, `-version`, `-quit`). Otherwise the engine starts headless, and `CliSession.run` executes each `Invocation`: `context.begin`, the project check, `action.run`, then `settle()` (`editor.handleEvents()`, `THE_TEMPORAL.updateAllEvents()`, `pollEvents`), then `ScriptErrors`, then `ok:` or `error:`. Everything runs on the main thread, which is the render thread here, so `@RenderThreadOnly` code runs inline; wrap it in `context.render(...)` anyway, as the commands do.

**Adding or changing a command:**
1. Register it in its area's `register()` with `CliCommands.add(AREA , "-name" , "VALUES" , "one-line summary")`, its options, `details` if needed, and `run(...)`. A new area class must be added to `CliCommands`' static block. Option names must not equal any command or general switch.
2. Write its reference in `CliReference` (same area method): `undo(...)` and at least one `example(...)` are required; `value(...)` for any value word whose glossary meaning (in `CliHelp`) doesn't fit; `prints(...)` if it prints more than its ok line; `note(...)`; `seeAlso(...)`. The examples must parse and use the command. If anything is missing, the registry throws while loading, so `-help` fails at once: run `-help` after every change.
3. **Measure the undo, don't assume it:** run the command with `-verbose` and read the undo steps before and after.
4. Validate everything before changing anything, so a failed command leaves the project as it was (`-add-frames` was fixed for this). Where a command can stop partway (scripts over several artboards), say so in its reference.
5. Make changes through the app's events (`context.push(event)`) so `-undo` works, as the UI does. Where the app changes state directly, do the same and document it as not undoable.
6. Throw `CliUsageException` (exit 2) for badly written input and `CliException` (exit 1) for input that is well formed but can't be done. Messages are lower case sentences ending in a period; names are quoted with `quote`. Use `CliContext.notFound` for any name that matches nothing.
7. Return the ok message: what was done, with names quoted and counts pluralized correctly.
8. Update §26 (Commands table, details), add a §14 entry with time and space complexity, and add owner tests.

**Contracts that must not break** (agents and scripts depend on them):
- Standard output: only results. Query output, then exactly one `ok: <command>: <message>` per successful command. With `-verbose`, `verbose:` lines too; with `-d`, log lines, none starting with `ok:`, `error:` or `verbose:`.
- Standard error: `error: <where>: <command>: <problem>`, `warning: ...`, scripts' output and tracebacks, and `verbose:` lines after an error. An ordinary successful run leaves it empty. Logs are not errors and never go here (owner's decision).
- Exit codes 0, 1, 2, 3 (`CliSession`). The first failure stops the rest unless `-keep-going`.
- Positions on artboards from the top left (convert with `bottomY = height - y - h`); world positions with y up; palette cells from the bottom left. Colors in the project's channels, alpha optional. Names matched exactly; imports keep the file's extension, as in the app (owner's decision).
- The user's settings file is never written, and Steam is never started.

**Gotchas met so far:**
- STEEL Core keeps the `System.out` it first sees, so the swap must happen in `Launch` before `Engine` loads. `Engine.CLI_SWITCH` is a compile-time constant, so reading it doesn't load `Engine`.
- `SCDebugging.say` ignores the `logs` flag; only `setPrintStreams` silences it.
- STEEL's `SCPNG` and `BMP` accept only lower-case extensions (the CLI imports from a lower-case temporary copy). stb's flip-on-load is global; `ImageImporter` now sets it around each load.
- `Artboard.getVisualLayer(name)` throws for a missing name; use `LayerCommands.findVisual`/`findNonVisual`.
- `ModifyArtboardInAnimationStatusEvent` toggles: pushing it for an artboard already in the animation removes it.
- Break Apart names new artboards by selector index, so with `-skip-empty` the numbers have gaps.
- `Artboard.visualCompositeLookupAt` may add a blended color to the palette (only if missing).
- The exporter writes translucent pixels premultiplied with alpha squared (existing; not fixed).
- `-help`'s value can be a command or a general switch (`takesCommandsAsValues`), so `-help -verbose` describes `-verbose`; `-verbose -help` is the full reference.
- Bash heredocs with Java or nested quotes break easily in this shell; write edits as small Python scripts in a file, keeping each file's line endings (new CLI files are LF; `handoff.md`, `Launch`, `Logging`, the `.bat` are CRLF).

**Testing workflow** (all tools lived in a session scratchpad and will be gone; rebuild them from this):
- **Never build into `target/classes` while the owner's app may be running from it.** Build into a scratch folder: `find src -name "*.java" > sources.txt`, then `javac -nowarn -encoding UTF-8 -d <scratch>/classes --module-path "<cp.txt>" @sources.txt` (`cp.txt` from `mvn dependency:build-classpath`). Finish with `mvn -q compile` once the app isn't running from `target` (check `javaw.exe` command lines; Eclipse itself runs as `javaw`).
- **A runner script** (`cli.sh`) runs the scratch build like the batch file: from the project folder, `java` with the POM's native-access list (including `org.python.jython2.standalone`), `--module-path "<scratch>/classes;<cp.txt>" --add-modules ALL-MODULE-PATH -m CS_Sprite_Studio/cs.csss.engine.Launch -cli -cwd "<work folder>" "$@"`, so relative paths resolve in a work folder of test images.
- **Fixtures** were made with Python and PIL: sprite sheets with known boxes (grids with sprites at random spots in their cells, gutters, empty cells, an irregular one), images with translucency and 143 colors. Checkers compared results with the truth: a dump checker rebuilt the image from `-dump`'s key and rows and compared it pixel by pixel; a grid checker ran `-find-sprites`' suggestion, listed the new artboards with `-info` and ran `-find-sprites` on each, checking one sprite each, the drawn size, and the place in the cell.
- **The all-commands batch** below runs every command once (fixtures `small.png`, `uniform.png`; script GrayGradient). With `-keep-going` it must give 73 ok lines (72 before `-rename-tile-group`, 2026-12-14), exit 0 and an empty standard error; with `-verbose` it shows each command's undo steps.
- **Through the real launcher,** run the batch file from PowerShell; Git Bash mangles `cmd` quoting.
- **The app:** after changes outside `cs.csss.cli`, check the app still starts with a start-up harness (§2.4 pattern: `Engine.preinitialize(new String[] {"-ns"} , System.out)`, `new Engine()`, a `THE_TEMPORAL` callback that exits after 30 updates). Back up and hash `program/user settings2` first; exiting with `System.exit` skips the settings write.
- **Agents with no knowledge** are the best test of help and messages: the owner runs them and relays what confused them.

```
-new-project T
-import-image small.png -name S
-new-artboard 16 16 -name A
-rename-artboard A B
-copy-artboard B -name C
-transform-artboard C reflect-x
-select-artboard S
-remove-artboard C
-new-layer L2
-active-layer L2 -artboard S
-hide-layer L2 -artboard S
-show-layer L2 -artboard S
-layer-rank L2 0 -artboard S
-active-layer "Default Layer" -artboard S
-color #FF0000
-run-script artboard GrayGradient -artboard B
-text "Hi" -size 8 -text-color #00FF00 -into S 1 1
-text "Note" -note 0 0
-edit-note 0 "Note2"
-move-note 0 5 5
-remove-note 0
-new-animation Anim
-rename-animation Anim Walk
-add-frames Walk -artboard S -artboard B
-move-frame Walk 0 1
-frame-time Walk 100
-remove-frame Walk 0
-layout -gap 4
-append-to-top-row on -animation Walk
-move-artboard B 100 100
-move-animation Walk 0 0
-arrange
-delete-animation Walk
-import-image uniform.png -name U
-break-apart U -group -count 2 -size 20 22 -offset 3 1 -to-animation Cut
-palette-cells -cell 2 1 #123456
-add-palette Night
-rename-palette Night Day
-show-palette Day
-remove-palette Day
-add-subregion Skin 0 10 4 4
-edit-subregion Skin -name Skin2
-palette-import S 5 3 4 4 -subregion Skin2
-remove-subregion Skin2
-new-enumeration Mat -entry 0 Stone #808080 -entry 1 Wood #A0522D
-new-layer-type Material enumerated -bits 2 -enumeration Mat
-new-tag-type Hit none
-apply-value Material Wood
-set-origin S 4 4
-add-tag S Hit
-remove-tag S 0
-new-tile-set Ground
-rename-tile-set Ground Ground2
-new-artboard 16 16 -name T1
-run-script artboard GrayGradient -artboard T1
-add-tile Ground2 T1
-tile-group Ground2 Row -columns 1 -rows 1 -entry 1 0 0
-rename-tile-group Ground2 Row Row2
-remove-tile-group Ground2 Row2
-terrain Ground2 Grass -tile 1
-remove-terrain Ground2 Grass
-export-tile-set Ground2 -folder ts
-remove-tile Ground2 1
-delete-tile-set Ground2
-export -folder ex -name all -png
-dump S -trim
-find-sprites S
-save saved.ctsp3
-undo
-redo
-info
-load saved.ctsp3
-new-project X
```

**Ideas not built** (none requested):
- `cli.exe` for the release (see Distribution).
- `-find-sprites` could detect gutters and suggest `-gap` instead of cells that include them.
- `-dump` reads visual layers only; dumping a nonvisual layer's values, and run-length shortening of transparent runs, were discussed.
- A guard on `-save` with no path, such as requiring `-overwrite`, was suggested to the owner and not decided.
- `-export -scale N` (nearest-neighbor upscale for looking at small sprites) was suggested and not decided.
- The exporter's translucent pixels (premultiplied, alpha squared) could be fixed in `ProjectExporter`; it affects the app too, so ask first.

### Using it
- **One run:** `SpriteStudioCLI.bat -load Hero.ctsp3 -run-script artboard Outline -artboards all -save -export -folder out -name hero -png`. The commands run in order, then it exits.
- **Batch:** `SpriteStudioCLI.bat < batch.txt` or `type batch.txt | SpriteStudioCLI.bat`. With no commands on the command line, commands are read from standard input as UTF-8 (a byte order mark is skipped), one or more per line, until its end or `-quit`. Blank lines and lines starting with `#` are skipped. Typing at the console works the same way, which gives agents a live session.
- **Help:** `-help` lists every command by area; `-help -export` (or `-help export`) describes one with its options. `-help -keep-going` describes a general switch. `-help` and `-version` alone are answered without starting OpenGL, in under a second. The short help points to `-verbose` at the end of the list and of each command.
- **General switches,** given on the command line only, except `-verbose`: `-keep-going`, `-verbose` (see below), `-d` (logs on standard output; see Output), `-cwd FOLDER` (the batch file passes it), and `-ns`/`-mt`, which are accepted and ignored.
- **`-verbose` (2026-12-14):** more output for each command, and the full reference from `-help`. It may also be given in standard input, where it applies from its line on.
  - Before a command runs: `verbose: <where>: <command as parsed>`, so a caller sees how its line was split into values and options.
  - Before `ok:`: `verbose: <command> took N ms; undo steps U, redo steps R; project "P": A artboards, B animations, C tile sets, current artboard "X"`.
  - After `error:`, on standard error: how long it ran, the usage line, each cause (`caused by <class>: <message>`), a stack trace when the problem wasn't a `CliException` (an unforeseen problem, likely a bug), and `run -verbose -help <command> ...`.
  - `-verbose -help` prints the full reference (about 1,700 lines): a guide (writing commands, positions and colors, names, what is printed, exit codes, undo, working well), every general switch in full, then every command in full. `-verbose -help COMMAND` prints one command in full: its whole usage on one line, its summary and details, what each value word means, its options and blocks, what it needs, how it is undone, what it prints, notes, examples and related commands.
- **Unknown switches** get a suggestion in the error, verbose or not: the nearest command, general switch, or option of the previous command (a misspelt option ends the command, so it arrives as an unknown command), within a third of the switch's length: `-dmp isn't a command; did you mean -dump?`
- **Output:** standard output carries only results: query output (`-info`, `-help`) and one `ok: <command>: <what it did>` line per command. Standard error carries only problems and scripts' output: `error: line 12: -run-script: <reason>` (or `argument N` for the command line), `warning:` lines, and scripts' `print` and tracebacks. An ordinary run leaves standard error empty.
- **Logs (2026-12-14, owner's decision):** logs aren't errors, so they never go to standard error. Without `-d` they aren't printed. With `-d`, Sprite Studio's and STEEL Core's logs (`Version: ...`, `[STEEL Core Log] ...`, `[DEBUG] ...`, `Closing Sprite Studio.`) go to standard output as ordinary lines among the results; none start with `ok:`, `error:` or `verbose:`.
- **Exit codes:** 0 everything succeeded, 1 a command failed, 2 a command was written wrong (unknown switch, missing or bad value), 3 Sprite Studio couldn't start (no OpenGL, or its files weren't found).
- **Tokens:** values with spaces go in double quotes; there are no escapes, so Windows paths are safe. Relative paths are from the folder the command was run in.
- **Positions:** pixel positions on an artboard are measured from its top left (text `-into`, Break Apart, `-palette-import`, origins). World positions (text notes, `-move-artboard`, `-move-animation`) are as `-info` prints them, with y growing upward. Palette cells are column X and row Y as the palette stores them, which is how lookups name them; row 0 is the bottom row in the palette editor.
- **Colors:** two hexadecimal digits per channel of the project: `#RRGGBBAA`, `#RRGGBB`, `#GGAA` or `#GG`. Without alpha the color is opaque. NVQ colors are `#RRGGBB`.

### Commands
| Area | Commands |
|---|---|
| Session | `-help`, `-version`, `-quit`, `-undo`, `-redo`, `-info` (artboards with positions and layers, animations with frame times, palettes, subregions, notes, NVQ definitions, frames' origins and tags, tile sets, fonts, the current color) |
| Projects | `-new-project NAME [-channels N] [-palette W H]`, `-load PATH` (`.ctsp3`, `.ctsp2`, `.ctsp`), `-save [PATH]` (CTSP3; by default where it was loaded from, or beside an older file) |
| Artboards | `-import-image`, `-new-artboard W H`, `-rename-artboard`, `-remove-artboard`, `-copy-artboard`, `-transform-artboard NAME reflect-x\|reflect-y\|rotate-90\|rotate-180\|rotate-270`, `-select-artboard` |
| Layers | `-new-layer`, `-active-layer`, `-hide-layer`, `-show-layer`, `-layer-rank`; each takes `-artboard NAME` (repeatable) or `-artboards all`, otherwise the current artboard |
| Inspect | `-find-sprites ARTBOARD [-region X Y W H] [-layer NAME] [-merge-gap N] [-no-merge] [-min-pixels N]`, `-dump ARTBOARD [-region X Y W H] [-layer NAME] [-trim] [-no-limit]` (see Inspecting pixels) |
| Scripts | `-run-script artboard\|project SCRIPT [-artboard …\|-artboards all] [-arg V …]`, `-color COLOR` |
| Text | `-text TEXT (-into ARTBOARD X Y \| -note X Y)` with `-font`, `-size`, `-text-color`, `-align`, `-line-spacing`, `-cutoff`; `-edit-note INDEX [TEXT]`, `-move-note`, `-remove-note` |
| Animations | `-new-animation`, `-rename-animation`, `-delete-animation`, `-add-frames ANIMATION -artboard …`, `-remove-frame`, `-move-frame`, `-frame-time ANIMATION MS [-frame I]` |
| Layout | `-layout [-gap] [-loose-gap] [-row-gap] [-mix] [-wide-below]`, `-append-to-top-row`, `-move-artboard`, `-move-animation`, `-arrange` |
| Break Apart | `-break-apart ARTBOARD [-skip-empty] [-remove-source] [-drop-overlapping]`, then `-group` blocks with `-count`, `-size`, `-gap`, `-line-gap`, `-columns`, `-start`, `-offset`, `-offset-in-sizes`, `-add-cell`, `-remove-cell`, one of `-to-animation`, `-to-tile-set`, `-to-new-tile-set`, `-to-set-of-group`, and `-group-name` (with a tile set destination) |
| Palette | `-palette-cells -cell X Y COLOR … [-palette NAME]`, `-add-palette`, `-rename-palette`, `-remove-palette`, `-show-palette`, `-add-subregion`, `-edit-subregion`, `-remove-subregion`, `-palette-import ARTBOARD X Y W H -subregion NAME [-no-remap]` |
| Nonvisual data | `-new-enumeration`, `-new-layer-type NAME enumerated\|flags\|scalar -bits N …`, `-new-tag-type NAME none\|integer\|named …`, `-apply-value TYPE VALUE` (a number, an entry's name, or flag names joined by `+`), `-set-origin`, `-add-tag`, `-remove-tag` |
| Tile sets | `-new-tile-set`, `-rename-tile-set`, `-delete-tile-set`, `-add-tile SET ARTBOARD`, `-remove-tile SET ID`, `-tile-group SET NAME -columns -rows -entry ID COLUMN ROW …`, `-rename-tile-group SET NAME NEW_NAME`, `-remove-tile-group`, `-terrain SET NAME [-terrain-color] [-tile-size]` with `-tile ID` blocks (`-weight`, `-avoid-repeats`, `-neighbors N NE E SE S SW W NW`), `-remove-terrain`, `-export-tile-set SET [-id] [-display-name] [-revision] [-folder] [-file] [-indexed\|-colors]` |
| Exporting | `-export -folder FOLDER -name NAME` with `-png`, `-bmp`, `-tga`, `-jpg`, `-jpg-quality N`, `-script EXPORTER`, `-palettes`, `-hidden-layers`, `-hide-checker`, `-nvq`, `-ctsa`, `-power-of-two`, `-indices`. Every file it should write is checked afterwards, since the image writers only log failures. |

Every check the app's dialogues make is made here too: unique names, the size rule, Break Apart's destinations, the NVQ schema's `*Problem` checks, the terrain editor's corner rule (a corner is any unless both edges beside it are own) and its "any" trap warning, and the export dialogue's set ID and file name rules.

### How it works
- **`Launch.main`** points `System.out` at standard error before `Engine` is loaded, because `Engine`'s static fields start parts of STEEL Core that keep the `System.out` they first see. It passes the real standard output to `Engine.preinitialize(args , standardOutput)`, and exits with the session's code.
- **`Engine.preinitialize`:** `-cli` as the first argument turns on the command line mode, turns Steam off and forces the single-threaded renderer. It parses `CliArguments`; a usage error exits with 2 before anything starts. Commands that need no engine are answered here. It checks that `assets/shaders` exists (exit 3 otherwise).
- **`Engine()`'s CLI branch:** `SCDisplay.create(null , … , false , false , …)` makes a hidden window with GL and no Nuklear. Then NanoVG (the exporter draws in a NanoVG frame), the GL state and shaders, `Editor.headless`, and `UserSettings2.readForCli`, which applies only the layout settings and the checker size and never opens the last project. `run()` hands over to `CliSession.run`. `shutDown` never writes the settings file, so the mode can run beside the GUI.
- **Notifications** (`newNotificationBox`, `startNotification`) become warnings of the current command. `CSSSException` writes no crash save.
- **`Editor`:** a private constructor with or without panels; `Editor.headless`. Null checks in the color setters, `hideAnimationPanel`, `shutDown` and `isFreed`. `handleEvents` is public now. New: `undoStep`, `redoStep` and `drainScriptErrors`.
- **The session**, per command: run its action, then `editor.handleEvents()`, `Engine.THE_TEMPORAL.updateAllEvents()` (deferred frees, layer removals, the exporter's download), drain `ScriptErrors` (any error fails the command), poll GLFW events, and print. In single-threaded mode the main thread is the render thread, so `@RenderThreadOnly` code runs inline. Commands push the app's own events through `CliContext.push` (`eventPush`, then `handleEvents`), so they undo as in the app.
- **Package `cs.csss.cli`** (not exported from `module-info`):
  - `CliSession`;
  - `CliArguments`;
  - `CommandParser`;
  - `CliCommand` and `CliCommands`, the registry, which at startup refuses an option named like a command, and checks every command's reference (`checkReference`);
  - `CliHelp` (all help printing, the glossary of value words, the general switches' text) and `CliReference` (each command's full reference);
  - `Switches` and `Invocation`, the values and typed accessors;
  - `CliContext`: the project, paths, artboards by name, command targets, render code, events and output;
  - one class per area (`SessionCommands`, `ProjectCommands`, `ArtboardCommands`, `LayerCommands`, `InspectCommands`, `ScriptCommands`, `TextCommands`, `AnimationCommands`, `LayoutCommands`, `BreakApartCommands`, `PaletteCommands`, `NVQCommands`, `TileSetCommands`, `ExportCommands`).
- **The grammar:** a command is its switch, then its values, then its options, each followed by a fixed number of values. A block opener (`-group`, `-tile`) starts a group of the block's options. A token is a switch only if it is a dash and a letter and names a command, an option of the current command, or a general switch, so negative numbers are values. A command's optional values never take a token that looks like a switch, so a typo is reported rather than taken as a value.
- **Workshop scripts:** `WorkshopDownloadHelper.itemFor` needs Steam, so `Engine.workshopScriptRefusal(File)` recognizes Workshop scripts by their folder, `workshop\content\2616440\<item ID>\` (`WorkshopTrust.inWorkshopFolder` and `keyFromInstallFolder`). The approval key is the GUI's: the item ID and the script's last-modified time. A script in a Workshop folder that can't be checked is refused. A script given by name is looked up in `program/scripts/<type>`, then in subscribed items at `..\..\workshop\content\2616440\*` from the install folder, by their `.ctsim` type tag.
- **Other changes:**
  - `JythonScriptExecutor`: `runArtboardScript(editor , file , artboard , arguments)` and `takesArguments(file)`;
  - `ProjectExporter.awaitPalettes()`, since palette export is fire and forget on `THE_THREADS`;
  - `ImageImporter` gives a clear message for an unsupported file. STEEL's `SCPNG` and `BMP` need lower case extensions, so the CLI imports `Hero.PNG` or `.jpeg` from a temporary copy;
  - getters: `CreateArtboardEvent.artboard()` and `DeepCopyArtboardEvent.copy()`;
  - `Engine.STEAM_APP_ID`.
- **`SpriteStudioCLI.bat`** (CRLF):
  - It saves the caller's folder, changes to its own folder, and runs the console `java` (or `SPRITE_STUDIO_JAVA`) on `target\classes;target\lib`. A folder of jars on the module path keeps the command short enough for `cmd`.
  - Its first run copies the dependencies into `target\lib` with `mvn dependency:copy-dependencies`; delete `target\lib` after changing dependencies.
  - It passes `-cwd "%CD%\."`, since a bare trailing backslash would escape the quote.
  - It's for development only: it needs Java 25, Maven and a source checkout. The release replaces it with `cli.exe` (see Distribution).

### Inspecting pixels (2026-12-14)
Agents read layout well from a picture but can't measure exact pixels from one, and a whole sheet as text is far too big (2057 x 892 is about 1.8 million pixels, millions of tokens). So two commands in `cli/InspectCommands` turn pixels into short, exact text. Both read what an export shows: the visible layers composited with the shown palette (variants included), or one visual layer with `-layer` (hidden or not). They change nothing and can't be undone because there's nothing to undo.
- **`-find-sprites ARTBOARD`:**
  - Finds pieces: non-transparent pixels that touch, corners included. Pieces whose boxes overlap are joined (`-no-merge` turns that off), and `-merge-gap N` also joins boxes N pixels apart or closer, for a weapon held away from a body. `-min-pixels N` drops specks, after joining.
  - Boxes are printed as `X Y W H` from the top left and grouped into rows: boxes whose vertical spans overlap share a row.
  - For each row it tries evenly spaced selectors that hold every box, aligned by left edges, right edges or middles, and checks each box fits. If every row is spaced, it prints a `suggest by rows:` line (named `suggest:` until the grid below was added): a `-break-apart` with one rectangular group (when the rows share spacing and are evenly spaced themselves, the last row may be shorter) or a group per row. The agent adds `-to-animation` and so on.
  - **The grid (2026-12-14, from an agent's report):** an agent's sheet was laid out on 64 x 64 cells with each sprite off-centre in its cell and some rows with empty cells, so no row was evenly spaced, no suggestion was printed, and the agent worked out the grid itself. `-find-sprites` now also looks for the grid:
    - Each axis alone: for every cell size from the largest box up to 1,024 pixels, the starts (modulo the size) that keep each box off a cell edge are counted with a difference array, O(boxes + size) per size; a start must not be after the first box, and the cells must fit on the artboard. Candidates are ranked: start 0 with a size dividing the artboard, then start 0, then any; then smaller sizes. The best 40 of each axis are paired, and a pair is kept if no cell holds two boxes. Among those: the best rank, then the most cells occupied, then the smallest cells.
    - It prints `grid: W x H from X Y, C x R cells, N of M hold a sprite` and a `grid row R: columns ... (sprites ...)` line per row of cells (sprite numbers match the listing), or `grid: none found`. Not tried for one box or over 5,000.
    - `suggest:` is now the grid's cut: one rectangular group of every cell, with `-remove-cell` for empty cells, or `-skip-empty` past 20. The per-row suggestion is now `suggest by rows:`. The reference recommends the grid for animations (whole cells keep frames one size, sprites where they were drawn) and explains splitting a grid into one group per animation, with an example under `-break-apart`.
    - A sheet with gutters is found as a grid whose cells include the gutter (24 pixel cells with 2 pixel gaps come out as 26); the cut is still correct.
  - Over 50,000 pieces is refused, as noise or a photograph.
- **`-dump ARTBOARD`:**
  - Prints a key, then a ruler of column numbers, then one line per row starting with its row number. All positions are the artboard's, from the top left, so they can be used in `-region`, `-break-apart` and `-text` as they are.
  - `.` is transparent (no pixel, or alpha 0). Other colors get `a`–`z`, `A`–`Z`, then `!$%&*+?@^~=<>`, in the order they first appear; past 65 colors every pixel takes two symbols. Digits are never symbols, so they can't be confused with the ruler. Key colors are always `#RRGGBBAA`, with pixel counts.
  - At most 16,384 pixels (128 x 128) unless `-no-limit`; `-trim` cuts the region to the box around its art first, and the limit applies after trimming.
  - Translucent pixels are printed as stored, which is what the app shows. The exporter writes them differently (see Known limits).

### The full reference (2026-12-14)
- **`cli/CliHelp`** prints all help. It holds the glossary of value words, which mean the same in every command (`ARTBOARD`, `COLOR`, `PATH`, `INDEX`, and `X Y W H` as pixels from the top left), and the general switches' descriptions. Help rows wrap under their description column; usage lines and examples are never wrapped, so they can be copied whole.
- **`cli/CliReference`** holds each command's reference in one place, apart from the commands' code: `value` (what a word means where the glossary doesn't fit, such as world positions or palette cells), `undo`, `prints`, `note`, `example` and `seeAlso`, added to `CliCommand`.
- **The undo of every command was measured,** by running each with `-verbose` and reading the undo steps, not assumed. Undoable: artboards (new, rename, copy, transform, remove), layer changes per artboard, scripts per artboard, text and notes, new and renamed animations, each frame added or removed, Break Apart, palette cells, adding, renaming and removing palettes, subregions, palette import, Apply Value, origins, tags, and every tile set change. Not undoable: importing, new layers, selecting an artboard, `-color`, deleting an animation, moving a frame, frame times, all layout commands, showing a palette, NVQ definitions, and exports. `-new-project` and `-load` clear the undo steps.
- **Checked at start-up** (`CliCommands.checkReference`, after registration): every command says how it is undone and has an example; every value word has a meaning; every meaning is for a word the command takes; related commands exist; and every example parses with the real parser and uses its command. A gap throws while the registry loads, so it can't ship unnoticed. `-help` still answers in under a second.
- **`-add-frames`** now checks every artboard before adding any, so a bad name adds nothing, and an artboard given twice is refused (the event toggles, so it was added and removed again).

### Agent feedback: names and log noise (2026-12-14)
An agent using the CLI with no prior knowledge reported two problems, fixed as follows.
- **Imported artboards keep the file's extension** (`hero.png`), as in the app; the owner decided the CLI keeps the app's naming. The agent's next command used `hero` and failed.
  - Every "no X is named" error now suggests the likely name (`CliContext.notFound`): the name plus an extension first, then a match ignoring case, then the nearest within a third of its length (the same Levenshtein distance as switch suggestions, `CommandParser.distance`). With no near match it lists the names if there are 10 or fewer, says "there are none", or points to `-info`. Used for artboards, animations, layers (visual, or all), tile sets (including Break Apart's `-to-tile-set`), palettes, subregions, layer types, tag types and enumerations.
  - `-import-image` without `-name` ends its ok line with `other commands name it "hero.png", extension included, or give -name to choose a name`. Its summary and the guide's Names section say the same.
- **Log noise on standard error:** 12 `[STEEL Core Log]` lines, `Version:`, `Closing Sprite Studio.`, JVM warnings when Jython loaded, and `Resizing, new palette is ...` appeared in every run.
  - In the CLI, `Engine.preinitializeCli` sends logs to standard output with `-d` and drops them without it: `Logging.logTo` for Sprite Studio's own `sysoutln` and `sysDebugln`, and `SCDebugging.setPrintStreams` for STEEL Core's `say` (STEEL Core's warnings stay on standard error). The version line is printed after `-d` is known (`Logging.initialize(printToFile , printVersion)`). `Launch` prints `Closing Sprite Studio.` through `Logging.sysoutln`.
  - `ArtboardPalette`'s `Resizing, new palette is ...` was printed with `syserrln`; it is information, so it is now `sysoutln` (in the app it moves from standard error to standard output). The other `syserrln` calls report real problems and stay.
  - `org.python.jython2.standalone` was added to the native access list in `pom.xml` and `SpriteStudioCLI.bat`, which ends the JVM's restricted method warnings when Jython loads. The app's own launch configuration may need it too.
  - The app's output is otherwise unchanged; its start was checked with the start-up harness.

### Agent feedback: tile sets (2026-12-14)
An agent built tile sets from a sheet with no prior knowledge and succeeded. It reported:
- **Picker group names:** Break Apart names the picker group each group makes in a tile set after the source and the group's number (`Castle 1`, …; `BreakApartEvent.pickerGroupName`, as in the app). The app has Rename Group; the CLI had nothing. Added:
  - **`-rename-tile-group SET NAME NEW_NAME`** (`TileSetCommands`), as the Tile Set Editor's Rename Group does: the new name must be unused in the set, one `TileSetChangeEvent`, one undo step (measured). Missing group names now go through `CliContext.notFound` (new helper `groupIndex`), in `-remove-tile-group` too.
  - **`-group-name NAME`** on `-break-apart`'s `-group` blocks: only with `-to-tile-set`, `-to-new-tile-set` or `-to-set-of-group` (otherwise exit 2). It must not be blank, not be a group the existing set already has, and not equal the name, given or default, of another group of the same break apart adding to the same set. `BreakApartEvent.GroupOutput` gained a `pickerGroupName` component (`null` means the default), `withPickerGroupName` and `addsToTileSet`; the app's Break Apart menu passes no name, so its behavior is unchanged.
  - Both have short help, `-verbose -help` references with examples, and `seeAlso` links from `-tile-group`, `-remove-tile-group` and `-break-apart`.
- **Quoted paths with spaces broke `SpriteStudioCLI.bat`:** not the batch file. Git Bash runs a `.bat` through `cmd /c`, which drops the first and last quote of a line with more than two, so the install path splits at its first space before the batch runs (reproduced with a three-line echo batch). PowerShell and `cmd` pass it correctly; piping commands in works from any shell. **Owner's decision: no change.** `cli.exe` won't have this problem.
- **A picker group smaller than its block** (5 × 6 rather than 6 × 6) when an edge column is empty: as designed; a group covers the cells its tiles occupy.

### Image import orientation (2026-12-14)
Found while testing the commands above: stb decodes the top row first but artboards start at the bottom row, and nothing turned on stb's flip on load except `BMP`'s static initializer. So PNG and JPEG imports came in upside down in the app and the CLI, and after the first BMP import every later import came in the right way up until the program restarted. `ImageImporter`'s constructor now turns `SCGraphic.setFlipVerticallyOnLoad(true)` on around the load and puts the previous setting back in a `finally`, which also undoes `BMP`'s global change. Artboards already imported upside down stay that way: flip them with Reflect Y (`-transform-artboard NAME reflect-y`). `TileLibrary` and `BrushIcons` decode with ImageIO, so they aren't affected.

### Known limits
- **Undo steps:** with `-artboards all` (layers, scripts) or several `-artboard`s, each artboard's change is its own undo step. One `-undo` reverts only the last one.
- **Not undoable,** as in the app: importing an image, a new visual layer, deleting an animation, frame times, moving a frame, layout settings, showing a palette, NVQ definitions, and exporting a tile set (its export settings change).
- **Blends after undo:** undoing a palette edit doesn't recompute blended colors until the next palette command or refresh.
- **Frame order:** undoing `-remove-frame` puts the frame back without rearranging, as the app's event does; `-arrange` or the next layout change fixes it.
- **Empty terrains** aren't written to the `.ctst` (the exporter's behavior).
- **Selection:** scripts that read the Select Area selection find none, so GradientSelection and SelectionToArtboard do nothing.
- **Packaging:** the batch file uses the development layout until the 1.0 packaging exists.
- **Translucent pixels in exports** (existing, not changed): the exporter draws onto a transparent framebuffer with alpha blending, so a pixel stored as `#00FF0080` is written as `(0, 128, 0, 64)`: its color multiplied by its alpha and its alpha squared. `-dump` prints `#00FF0080`. Opaque pixels are exact.
- **`-dump` and `-find-sprites` on blended pixels** use `Artboard.visualCompositeLookupAt`, which adds a blended color to the palette if it isn't there. Normally it is, since the artboard already shows it; after undoing a palette edit (see Blends after undo) it may be added, as a refresh would.

### Distribution (owner's plan, 2026-12-13; not built yet)
- **Packaging:** Sprite Studio used to be packaged with Launch4J and didn't use the module system. From 1.0 it ships with **jlink + jpackage**:
  - jlink builds a Java 25 runtime with only the modules Sprite Studio needs (it's already a named module, `CS_Sprite_Studio`);
  - jpackage wraps that runtime and the jars into an app folder for the Steam depot.
- **Users need neither Java nor Maven.** The bundled runtime runs both the app and the CLI, and the jars ship in the app folder.
  - The `target\lib` copy (`mvn dependency:copy-dependencies`) happens only in a source checkout, because a plain `java` command can't read Maven's `~\.m2` cache. It never happens on a user's machine.
- **`cli.exe` replaces `SpriteStudioCLI.bat` in the release.** It must be a **console** launcher. jpackage's main launcher is windowed, has no console and would cut off stdout and stdin. Ways to make it:
  - a second jpackage launcher built with `--win-console`;
  - a small native launcher that runs the bundled `runtime\bin\java.exe`.
- **What `cli.exe` must do** (what the batch file does now):
  - pass the caller's folder as `-cwd "<folder>"`, then start in the install folder so `assets/`, `program/` and `data/` are found;
  - pass `-cli` as the first argument, before Engine loads (`Launch.main` swaps stdout on it);
  - use the same `--enable-native-access` list as the POM and the GUI launcher;
  - pass on Java's exit code (0, 1, 2 or 3), and pass stdin and stdout through unchanged.
- **What needs no code change:** no Java code depends on the batch file. `-cwd`, `-cli` and the exit codes are the whole contract. When `cli.exe` exists, update §26's examples and the places that name `SpriteStudioCLI.bat` (`-help`'s usage text in `SessionCommands`, `CliArguments`, `Engine`'s comments, `package-info`), and decide whether the batch file stays for development.

### Verification (2026-12-13)
All runs used a scratch `javac` build or `target/classes` after `mvn compile`, through `SpriteStudioCLI.bat` too. `program/user settings2` was hashed before and after every run and never changed.
- **Base:** `-help` without OpenGL in 0.7 s. Every log line reaches standard error (2026-12-13; since 2026-12-14 logs print only with `-d`, to standard output). A one-shot run, a piped batch with a byte order mark, comments, blank lines and quotes, `type | bat`, and a run from another folder with relative paths. Exit codes 0, 1, 2 and 3 as designed, `-keep-going`, and `-quit`.
- **Projects:** `GrassWorld.ctsp3`, `sprites.ctsp3`, `test.ctsp2` and `Axe Spin 3.ctsp` load, save and reload with the same structure. A reloaded project saved again is byte for byte identical.
- **Scripts:** GrayGradient, ColoredGradient and Mandelbrot with an argument, plus a project script. Undo and redo restore the pixel counts. A raising script fails the command, with its traceback on standard error. A script with no API version is refused. A fake Workshop item is refused until approved, runs once approved, and is refused again after it changes; it is also found by name through its `.ctsim` tag. Brush scripts are refused.
- **Export:** PNG pixels match the gradient, top row first. `sprites.ctsp3` with every option wrote a 512 × 1024 power of two image, a JPEG, the `.nvq`, nine `.ctsa` files (magic `CTSA`, version 2), the palettes and `ExportRaw`'s `.raw` files.
- **Text, animations, layout:** text lands at the given top-left position, and notes place, move, edit, remove and undo. A `.ctsa` read with STEEL's Sprites JS has the right frame order and times (80, 120.5, 80 ms). The layout commands rearrange as expected.
- **Break Apart:** two groups into an animation and a new tile set, with the source removed, undo as one step; the dialogue's checks.
- **Palette:** setting a cell recolors the art; a variant recolors it only while shown; undo touches only the variant. An import leaves the image byte for byte the same, and the art then follows its new cells.
- **NVQ:** definitions, Apply Value To Art (64 texels, with undo), an origin at 4 7.5 and tags all survive a save and reload, and the `.nvq` is written.
- **Tile sets:** tiles get IDs 1, 2 and 3; a group, terrains with the corner rule and "any" warnings, and removal all work. The exported `.ctst` reads back with `CtstReader`: set ID, tiles, group and terrain. The error cases match the Tile Set Editor's and the terrain editor's.
- **The GUI** still starts, opens the last project and runs its main loop (a harness, 30 updates, exited without writing settings).
- **Grid (2026-12-14):** sheets with sprites placed at random inside their cells: 512 x 512 on 64 x 64 cells with rows of 8, 8, 8, 4 (cells 0 1 2 4), 6 and 2; 352 x 169 on 48 x 40 cells from 5 3, neither dividing the sheet, with 3 empty cells; and 2057 x 892 on 64 x 68 cells with 351 sprites (254 ms). Each grid was found exactly, its suggestion was run, and every new artboard held exactly one sprite of the size drawn, at the same place in its cell (a script compared them with the positions it drew). The earlier sheets get their pitch as the grid (26 x 27, 24 x 24), an irregular one gets `grid: none found`, and one sprite gets no grid.
- **Inspecting (2026-12-14):**
  - Import: a sheet imported as PNG, BMP, JPEG, and PNG again after the BMP all read the same way up, and an export with `-hide-checker` equals the source PNG.
  - `-find-sprites`: on a 132 x 84 sheet of 13 centered, bottom-aligned sprites, rows and boxes were right; a detached sword split its row until `-merge-gap 1` joined it. Its per-row suggestion, run, made 13 artboards of exactly one sprite each. On an even grid (20 x 22 cells from 3 1, gap 4, line gap 2, rows of 4, 4 and 2) it suggested exactly that as one group, which also cut 10 one-sprite artboards. `-no-merge`, `-min-pixels`, `-merge-gap 10` and an empty artboard behaved as described.
  - `-dump`: compared pixel by pixel with the source images (a script rebuilt each image from the key and rows): whole artboards, `-trim`, regions away from the corner, and 143 colors at two symbols per pixel, with no differences. With two layers and translucent text, the composite, `-layer` (each layer) and a hidden layer matched the exports except translucent pixels (see Known limits); with a palette variant shown it matched the export exactly. The limit, a region off the artboard, a nonvisual layer and an unknown layer give clear errors.

### Owner's tests (all closed complete 2026-12-14)
1. Run `SpriteStudioCLI.bat -help` from any folder; the commands are listed by area. Run it again with `-version`.
2. Make a batch file, for example:
   ```
   -load "C:\path\to\a copy of a project.ctsp3"
   -run-script artboard GrayGradient -artboards all
   -save "C:\path\to\result.ctsp3"
   -export -folder out -name result -png -ctsa
   ```
   Run `SpriteStudioCLI.bat < batch.txt`. Then open `result.ctsp3` in the app: the gradients are there, and undo isn't needed.
3. Run a command that fails (`-load missing.ctsp3`): the error is on standard error and `echo %ERRORLEVEL%` prints 1.
4. Run the CLI while the app is open: both work, and the app's settings are as you left them.
5. Type commands at the console (`SpriteStudioCLI.bat`, then `-new-project T`, `-new-artboard 16 16`, `-info`, `-quit`).
6. Try a Workshop script you approved in the app, by name with `-run-script`, and one you haven't: the second is refused.
7. Break a sheet apart with `-break-apart` into an animation, export with `-ctsa`, and check the frames in the app.
8. Export a tile set with `-export-tile-set` and load it in Level Tiles.
9. **Import orientation (the app):** drag a PNG, a JPEG and a BMP into the app; all three are the right way up. Then drag the PNG in again: still the right way up.
10. **`-find-sprites` and `-dump`:** import one of your sprite sheets and run `-find-sprites SHEET`. The boxes and rows match the sheet. If there's a `suggest:` line, run it with `-to-animation Test` on each `-group` and check the frames in the app. Then `-dump SHEET -region X Y W H` with one sprite's box: the symbols draw the sprite.
11. **`-verbose`:** run `SpriteStudioCLI.bat -help`: `-verbose` is in the general switches and the last lines point to it. Run `SpriteStudioCLI.bat -verbose -help -break-apart` and `-verbose -help`; read a few commands. Then `SpriteStudioCLI.bat -verbose -new-project T -new-artboard 8 8 -name A -load missing.ctsp3`: each command is echoed with its time and undo steps, and the error is followed by the usage. Misspell a switch (`-dmp`): the error suggests `-dump`.
12. **Names and quiet output:** run `SpriteStudioCLI.bat -new-project T -import-image <a png> -find-sprites <its name without .png>`. The ok line says the artboard keeps the extension, the error suggests the name with `.png`, and nothing else appears: no `[STEEL Core Log]` lines. Run it again with `-d`: the logs are on standard output among the ok lines. Run `SpriteStudioCLI.bat -d -help -d 2>nul` to confirm nothing goes to standard error.
13. **Grid suggestion:** import a sheet whose sprites sit off-centre in a regular grid (the one the agent used is ideal) and run `-find-sprites SHEET`. The `grid:` line gives the cell size and start, the grid rows list the occupied cells, and `suggest:` cuts the grid. Run the suggestion with `-to-animation Test` added after its `-group`, and check in the app that every frame holds one whole sprite.

### Owner's tests: picker group names (2026-12-14, pending)
14. **Help:** `SpriteStudioCLI.bat -help` lists `-rename-tile-group` under Tile sets. `-help -rename-tile-group` and `-verbose -help -rename-tile-group` describe it; `-verbose -help -break-apart` lists `-group-name`, has a note on picker group names and an example with Walls and Towers.
15. **`-group-name`:** on a tile sheet, run `-break-apart SHEET -group … -to-new-tile-set Castle -group-name Walls -group … -to-set-of-group 1 -group-name Towers`, then `-info`: the `group:` lines say Walls and Towers. Save, open in the app: the Tile Set Editor shows the two groups by those names.
16. **`-rename-tile-group`:** without `-group-name`, the groups are `SHEET 1`, `SHEET 2`. Run `-rename-tile-group Castle "SHEET 1" Walls`, `-info`, `-undo`, `-info`: the name changes and comes back.
17. **Errors:** `-group-name` with `-to-animation` (exit 2), the same `-group-name` on two groups of one set, and `-rename-tile-group` to a name the set already has are refused, and nothing changes. A misspelt group name lists the set's groups.
18. **The app's Break Apart** into a tile set still names its picker groups `SHEET 1`, `SHEET 2` (the shared event changed).

## 14. Time and space complexity of code changes

The owner asked (2026-10-24) for every code change to list its complexity here, or NA. Notation: B = artboards in the project (shallow copies included), A = animations, F = frames of an animation, V and N = visual and nonvisual layer prototypes, T = text notes, R = tree rows visible at once (about 8–25), C = thumbnail cache capacity (48), K = shallow copies of one artboard, L = length of an artboard name.

### Rename artboard (2026-10-29)
The Inspector has a **Rename** button beside **Break Apart**. It opens `RenameMenu` (shared with animations; prefilled with the current name; a blank or taken name disables Rename), then pushes `RenameArtboardEvent`, a non-render, undoable event. `Artboard.name` is now a non-final `volatile` field; only `CSSSProject.renameArtboard` changes it (it also renames the source's shallow copies, which share the name). `canRenameArtboard` is the check the menu uses. Not visually tested yet.
- **`CSSSProject.canRenameArtboard` / `renameArtboard`:** O(B + K) time (name scan plus a scan per suffix tried), O(1) space.
- **`RenameArtboardEvent` `_do` / `undo`:** same as `renameArtboard`.
- **`RenameMenu`:** O(B · L) time per frame while open (the name check), O(L) space for the text buffer.
- **Rename button, `Engine`/`Editor.startRenameArtboard`:** NA.

### Animation list filter and sort (2026-10-29)
The Animations group in `AnimationPanel` has a Filter field with an X button that clears it. The list is always sorted alphabetically (case-insensitive). With a filter, only animations whose name contains the filter text (case-insensitive) are listed, as in the RHS panel's artboard filter. (A first version ranked by character similarity; the owner asked for plain substring matching.) The list is rebuilt only when the filter, project, animation count or an identity checksum changes. Typing in the field blocks hotkeys (`Engine` checks `AnimationPanel.typingInFilter()`). The field's buffers are freed in `AnimationPanel.shutDown`. Not visually tested yet.
- **`refreshListedAnimations`:** O(A) per frame when nothing changed; O(A · L + A log A) on a change (L = name length), O(A) space.
- **X button, filter field:** O(1) per frame.

### Select Area overhaul, subtasks A to E (2026-10-29)
Notation here: w and h are a region's size, L is the number of layers an operation acts on, d = destination width times height of a transform, G = size of the set of excluded layers.
- **`Artboard.removePixelsFrom` / `putColorsInLayer` / `replaceInLayer`:** O(w · h) time, O(1) space, the same as the active-layer methods they now back (`removePixels`, `putColorsInImage`, `replace`).
- **`compositeLookupAtExcluding` and the set-aware `visualCompositeLookupAt`:** O(V + G · V) per pixel (the exclusion test walks the set for each layer; G is 1 to a few). Allocation: none.
- **`RegionLayerMode.layersOf`:** O(layers of the artboard) time and space, called on lift, place and copy, not per frame.
- **`PixelSelection` / `SelectionBox` / `SelectionOutline`:** NA, the selection code only moved. Rendering is O(perimeter / dash length) per frame with no allocation, as before.
- **`SubregionBrush`:** O(1) per update and per render. The screen-to-world scale uses two preallocated fields, so it allocates nothing per frame.
- **`TransformMap` (via `ExactMapBuilder`):** build O(d) time and space (one `int[]`) per scroll notch, `apply` O(d) per grid, so O(d · L) once layer sets use it. Not per frame. The brush no longer allocates a rotated intermediate grid as well as the scaled one. The map is garbage after `apply`, so there is no cache to shut down.

- **Layer-set events (D):** constructors O(L · w · h) time and space for the per-layer snapshots (clipped contents and previous contents; before it was O(w · h)). Do and undo O(L · w · h) plus O(L · A) for the liveness check (`EventLayers.live` walks the artboard's layers per layer; A is the layer count, small), and two `refreshImage` calls for transforms, one for paste and delete (the old transform refreshed twice as well). Masks add O(w · h) for the source removal. Not per frame; events only.
- **RotSprite:** per lift, the signature is O(B · L) time and O(B) memory (B = region area, L = lifted layers) and Scale2x is O(64 · B) time and memory at 8x (less above 62500 pixels, none above about 1M), kept until `endSession`. Per scroll notch or pivot step, one `int[]` map of the destination area d: O(d) time and space, plus O(d · L) to apply it and rebuild the preview quads. Nothing per frame; the cached grid is the only new retained buffer, released in `endSession` (idempotent `shutDown()`). The destination box of a turned region is at most about 1.4 times the scaled region's side, so the `maxSide` cap bounds it as before.
- **Preview blending:** a lift, scroll notch or paste start now builds L textures and VAOs (one `SelectionAreaRender` per lifted visual layer) instead of one: O(L · d) time and GPU memory, freed by `resetRender` on the next notch and at `endSession`. Per frame it is L draw calls and no allocation. `SelectionAreaRenders` implements `SCShutDown`; the existing `Engine` shutdown call frees the current one.
- **Preview with nonvisual layers:** `Artboard.hideFromUnderlay` is O(w · h · (V + G · V)) time and O(w) transient space, once per lift, and does nothing while a visual layer is active. `RegionPreview.stack` is O(L) time and space per lift or scroll notch. With a nonvisual layer active the preview draws one more quad, so O(d) more time and GPU memory per lift or notch and one more draw call per frame. `SelectionAreaRender.draw` allocates less for nonvisual quads, since they skip the `PalettePixel`s of the checkered background calls. `RegionClipboard.previewStack` is O(S · w · h) as before. `hasDisplayPalette`: O(1). No new cache or native memory, so no `SCShutDown`.
- **Lasso:** adding a point is O(P) (scan back for an equal earlier point); closing is O(P + H + C log C) time and O(P + C) transient memory (P points, H bounding box rows, C row crossings), the mask O(B) for bounding box area B, the outline O(perimeter runs) built once. Render is O(P) while open and O(runs) once closed, with no per-frame allocation (the path arrays only grow on a new point and are dropped at close). Hit test O(1). Lift and place add O(B) per mask pass; the cursor-corner and hover use a preallocated `int[2]`. No native memory or cache, so no `SCShutDown`.
- **Brush wiring (F):** lift O(L · w · h) plus O(w · h · V) for the hide composite; each scroll notch O(L · d) (one map, L applies, one preview composite); copy, cut and paste start O(S · w · h). `layersOf` is only called when a key is struck or a lift starts, never every frame while idle. The per-frame check for freed lifted layers is O(L) and only runs during a lift. `BrushOptionsMenu` iterates a static `LAYER_MODES` array, so laying it out makes no array per frame. No cache or native memory, so no `SCShutDown`.
- **Clipboard slices (E):** `copy` and `toLookups(target , targets , project)` O(S · w · h) time and space for S slices (before O(w · h)); once per copy or paste start, not per frame. Pairing a visual target walks the artboard's visual layers, O(V). No cache or native memory kept, so no `SCShutDown`.

### ModifyArtboardInAnimationStatusEvent undoable (2026-10-29)
- **`ModifyArtboardInAnimationStatusEvent`:** no longer transient. It keeps the animation it was made for, so undo and redo don't depend on the current animation. Constructor: O(F) (`hasArtboard`, `indexOf`). Do and undo: O(F) for the frame search plus `arrangeArtboards`; restoring a removed shallow copy also makes a new copy through the existing `copier.copy`. Space: O(1) per event (a few references and an index).
- **`CSSSProject.removeFrameFromAnimation(Animation , int)`:** the old body of `removeArtboardFromCurrentAnimation(int)`, which now delegates to it. Same cost as before.

### CreateAnimationEvent (2026-10-29)
- **`CreateAnimationEvent`:** new undoable event; `Engine.startNewAnimation()` pushes it instead of calling `createAnimation` directly. Do: O(1) amortized (`ArrayList.add`). Undo: O(A) (`animations.remove`, previous-current membership check, `arrangeArtboards`; the animation is empty so no frame work). Space: O(1) per event (two references and the name). Debug project, file load and Break Apart still call `createAnimation` directly.

### Break Apart: Copy N Previous Groups (2026-10-29, §7)
- **`BreakApartMenu.copyPreviousGroups(n)`:** O(n) time and space per press (n `Group` copies and n `NameField`s, freed by the existing Remove Group and `close()` paths). Add Group now goes through it with n = 1.
- **Per frame:** O(1) added (a clamp, a button and a slider). The slider reuses a field `int[1]`, so no per-frame allocation beyond the button label string.

### Break Apart menu freed at exit (2026-10-29)
- **`BreakApartMenu` now implements `SCShutDown`;** `Engine.shutDown` calls `BreakApartMenu.shutDownOpen()` before the editor shuts down. Before, closing the program with the menu open never freed the name fields' native buffers or the UI. `close()` now hides the menu and defers `shutDown()`, which is idempotent. Time: O(G) for G groups' name fields. Space: none.

### Reload and crosshair fixes (2026-10-28)
- **`NVQProjectLoader`:** adds, per artboard with an active nonvisual layer, O(w · h) to clear its index texture and O(K) for its shallow copies, once at load. Space: none.
- **`Editor.drawOrigin`:** NA.
- **`Engine.setWindowPosition`:** O(monitors), once at startup. Space: O(1) (stack buffers and one 4-int array).

### RHS tree without per-frame allocation (2026-10-24)
- **Per frame, nothing changed:** O(A + V + N) to refill the small section lists, O(64) to compare the filter bytes, O(A) for `numberRows()`, and O(R · A) to lay out the visible rows (each walks the section sizes). Heap allocation in the tree: none (the reused lists only grow when a section gets bigger than it has ever been).
- **When artboards are added or removed, the project changes, or the filter changes:** O(B · L) to rebuild the matching list (`toLowerCase` + `contains` per artboard). With a filter, this allocates one lowercase string per artboard, only on that frame.
- **Revealing the current artboard** (it changed from outside the tree): O(B) for `indexOf`.
- **Space:** O(B) references for the matching list (about 15 KB for 1800 artboards), O(A + V + N) for the small lists, a 128 character `StringBuilder`, and 65 bytes of filter copy. The old `Row` list (O(visible tree) objects rebuilt every frame) is gone.

### Thumbnail cache without allocation (2026-10-24)
- **Per frame:** O(C²) worst case to find or assign the slots of up to C wanted artboards (linear scans; at most 48 × 48 = 2304 comparisons), O(C) to publish when a slot changed, and O(R · C) for the layout's texture lookups. Up to C small renders when many new rows scroll in, otherwise 1 + 6.
- **Space:** O(C): two request arrays and two publish arrays of C entries, and C textures of 32 × 32 RGBA (4 KB each, about 192 KB of GPU memory). No heap allocation after construction.
- **`FramePreviewTarget.begin`:** O(1); it now reuses a field instead of allocating a 4 float array per call.

### Next current artboard after a removal (2026-10-24)
- **`CSSSProject.removeArtboard`:** adds O(B · K) to find the neighbour (`contains` on the list of copies removed with it; K is usually 0 or small, so effectively O(B), the same order as the removal's own `List.remove`). Space: O(K) for the list of copies. `artboardListVersion` is O(1) time and space.

### Middle mouse panning (2026-10-24)
- **Per frame while panning:** O(1): one cursor read into a reused `double[2]` and four screen-to-world conversions (STEEL allocates a small `Vector4f` and `Matrix4f` per conversion, as the old code's `getCursorWorldCoords` also did, which additionally allocated two arrays). Space: O(1), three fields.

### Skip Empty Selectors ignores transparent pixels (2026-10-24)
- **`Artboard.regionIsEmpty`:** O(w · h · (V + N)) per region, as before, with each stored visual pixel now also costing an O(1) palette read (`DynamicLayerDataStore.get` is O(stored pixels) per call, as its `modifiesAtIndex` already was). It runs only when the Break Apart preview's selectors or setting change, and once per selector when breaking apart. Space: O(1), but one small `PalettePixel` is allocated per stored visual pixel checked, until a visible one is found.

### Styler fixes (2026-10-24)
- NA: no change to the work per frame or memory beyond one `NkColor` (the original window color) kept while the styler is open.

### Styler hex color input (2026-10-25)
- NA: one parse per button press; one 9 byte buffer replaces four 4 byte buffers.

### Brush icons (2026-10-25)
- **Brush grid layout, per frame:** O(G) for G built in brushes (10), plus 3 script rows. No heap allocation: rects, images and colors are on the `MemoryStack`, tooltips are constant strings, the style and input views are made once, and the canvas is drawn through the `nnk_` functions to avoid a wrapper object. The icon set is looked up again only when the theme object changes: O(T) for T known themes, with a few small strings.
- **Loading a set:** O(I · P) for I icons (13) of P pixels (1024), once per set per run. Space: about 4 KB of GPU memory per icon, 53 KB per set, about 580 KB if all 11 sets are used; textures stay until the program exits.

### LHS rebuild and suggested colors (2026-10-26)
- **Brush strip, per frame:** O(E) for E entries (13), plus placing the popups. No heap allocation (stack rects and colors, cached style views, `Editor.windowDimensions(int[])` fills a reused array).
- **Brush options menu, per frame:** O(options + scripts listed). No heap allocation; its height is worked out again only when its rows change. Opening it copies the shape or line names (O(n)) and scans the script folders (O(files)).
- **Color customizer, per frame while open:** O(S) swatches. `currentPaletteColorsAsList` makes a list and `ColorPalette.palettes()` an iterator each frame, as the old LHS did; everything else reuses buffers. Its height is the color panel's, so O(1) to size (2026-10-26; the row height bookkeeping was removed).
- **Animation panel placement (2026-10-26):** O(1) per frame (four setter calls), no allocation (the setters are made once). `SCRow.computeValues()` is O(sections) and runs only when the panel's size changes.
- **Palette generation:** O(valueScale) per palette, only when the selected color or channel count changes. OKLCH conversion is O(1) per color, with a 16 step binary search when a color is out of gamut.
- **Recent colors (`AutoPalette.use`):** O(15) per frame of drawing, no allocation (15 reused buffers). Space: O(15).

### Shapes and lines as live pixels (2026-10-26)
- **Drawing an object (`reset`):** O(P) for P pixels it covers (Bresenham, Zingl ellipse, rectangle ring and inside; times thickness squared for lines). One `DrawnPixel` is allocated per pixel, since layers store immutable pixel objects. The records are parallel arrays reused between draws, so nothing else is allocated. One `refreshImage` of the changed box, O(box area · layers).
- **Bezier lines:** O(L · d^2) for control polygon length L and d points (de Casteljau per sample), plus O(L) Bresenham joins. **Curves:** O(L) over all spans (4 point cubics). No allocation: scratch arrays are shared on the render thread.
- **Withdraw and reapply:** O(R) for R records, with no allocation. Following a chain of covering objects is O(objects stacked on that pixel).
- **Saving, transforms, copies, Break Apart:** O(total object pixels) to withdraw and reapply around the work; transforms redraw instead.
- **Canvas picking:** shapes O(S) box tests; lines O(L + pixels of lines near the cursor's bounding boxes). Only on a right click.
- **Inspector list, per frame:** O(objects in the active layer) rows with no heap allocation except the label's encoding on the `MemoryStack`; editing a value posts one lambda. The hover outline is O(1) per frame (O(control points) for point lines) through a callback made once.
- **Space:** per object, O(P) records (2 ints and 2 references each).

### The palette as a texture (2026-10-27)
- **Appending:** amortized O(1) per color: the search hint only moves forward, except when a cell is freed. With a `PaletteSet`, each candidate cell costs O(palettes) to check, and an append writes O(palettes) cells and mirrors O(palettes) canvas pixels. Space: 8 KB of occupancy bits per palette, 4 bytes per appended color in the append log.
- **`reindex`:** O(cells) = O(65,536), only when a subregion is added, removed or edited, or a layout is set. Rebuilding `reserved` is O(subregion area).
- **Palette editor sync:** O(cells in the refreshed box) per edit (a `putCell` or `clearCell` each, O(1) amortized with the hash index), plus one GPU upload of the box. The blend refresh runs once when the editor closes instead of per stroke.
- **Canvas build (`rebuild`):** O(cells) once per palette when it's created or loaded. Space per palette: a 256×256 index texture, its layer data, and a scratch palette (256×256 texels).
- **Painter's palette, per frame:** O(visible cells + subregions + 8). No heap allocation.
- **Subregion overlay, per frame in the editor:** O(subregions). **Eye dropper and Alt-click:** O(subregions) to find the smallest containing one, on a click.
- **Inspector windows:** O(1) per frame to place them; the palette inspector is O(palettes + subregions) rows.
- **Saving and loading:** O(cells · palettes + objects). Loading redraws every object once more, O(object pixels).
- **Stamping:** O(w · h) once per drag.
- **Fix, `Artboard.doColorsMatch` with a cell:** it compared the cell with itself, so the pencil never drew with a palette cell. It now compares with the layer pixel. Time and space NA (same O(1) check).
- **Palette editor shows artboards:** rendering is the normal artboard cost plus one canvas. `placePaletteCanvases`: O(B + palettes) per editor open. `forEachArtboardInScene`: O(B), as before plus one.
- **Importing into the palette (`ImportToPaletteEvent`, `importSelectionInto`, `RegionClipboard.colorsOf`):** O(w * h) time and space per import (colors, lookups, the paste's previous pixels); the remap stores two `LayerPixel` references per remapped pixel, O(w * h). `canImportSelection`: O(1) per inspector frame.
- **Maven move and STEEL Core 1.0.0 port (2026-10-27):**
  - `Engine.screenToWorld`: O(1) time; no allocation (it writes into the caller's array and one reused `Vector2f`). Panning and Select Area reuse field arrays, so neither allocates per frame.
  - `CSSSRenderer` keyed posts: O(1) per post plus one map entry while queued; unkeyed posts and `make` cost the same as before.
  - The build setup, the UTF-8 re-encoding and the Nuklear field reads: NA.
  - Removing the `SCIntReferencer` and stale-scroll workarounds: NA. The focused-window scroll check now runs only when the scroll delta is nonzero, O(1).
- **Shutdown leak fixes (2026-10-27):** `LHSPanel`/`RHSPanel`/`PaintersPalette`/`ColorCustomizer`/`BrushOptionsMenu`/`BrushStrip.shutDown`: O(UI elements of the two windows) once at exit; frees about 1 KB. `Engine.shutDown` now waits for the last frame first (`awaitFrame`), O(1). No per-frame cost.

### NVQ in Sprite Studio (2026-10-27, §17)
- **Frame timing:** playback and the scrub bar are O(F) as before; skipping off frames is O(F) per advance at worst. Loading converts each frame in O(1). No allocation.
- **Values:** painting, filling, erasing and undo cost what they did for nonvisual layers. A value is stored once per layer type (4 bytes in each palette); `appended`/`popped` write one display cell, O(1). `refreshDisplay`: O(stored values), on a color, name or opacity change only.
- **Underlay:** O(w · h · V) once each time a nonvisual layer becomes active, then O(region · V) per `refreshImage` while one is active. Space: one index texture per artboard (shared by shallow copies), made only once a nonvisual layer is used. Drawing adds one draw call per artboard while a nonvisual layer is active.
- **Value picker, per frame:** O(listed items, at most 10), no heap allocation (labels use a reused `StringBuilder`; the refresh task is made once per layer type).
- **Inspectors and dialogs:** O(bits, entries or tags) rows per frame. The dialogs' number labels allocate small strings per frame while a dialog is open; the tree and inspectors don't.
- **Saving:** O(nonvisual texels + output) to build the NVQ document, plus O(w · h) per non-empty layer for its grid. **Loading:** O(nonvisual texels + document size). **Range check:** O(stored values), then O(texels of the type) only if a value falls outside.
- **Export:** O(nonvisual texels + frames + entries + output), once per export.
- **Origin overlay:** O(1) per frame while shown. **Tag and origin events:** O(tags) at most.
- **Old files:** dropping nonvisual data costs what parsing it did; skipping object cells is O(1) per kind.

### Apply Value To Art (2026-10-28, §17)
- **First do:** O(Σ artboard w · h + visual pixels) over artboards that aren't shallow copies, plus O(distinct values written) palette lookups, cached per event. Space: a w · h boolean mask per artboard while it's visited, and per changed texel its indices and two pixel references, kept for undo.
- **Undo and redo:** O(changed texels), plus refreshing each artboard's bounding box of changes, O(box · V).
- **The dialog:** O(layer types + bits or entries) rows per frame while open.

### NVQ previews (2026-10-27, §17)
- **Preview document:** O(nonvisual texels + document) to rebuild, on the render thread. It rebuilds once per edit, definition change or timing change, and only while a preview is shown. Space: one document of the project's nonvisual data while previews are used.
- **Rebuild check, per frame while a preview shows:** O(frames of the current animation + layer types), with no allocation.
- **`editVersion` and the schema version:** O(1) per event, undo, redo or definition change.
- **Find Values:**
  - **Queries:** O(runs) for `find`, `center` and `positions`, only when the condition, the artboard or the document changes, plus O(matches) to merge runs. Space: O(matches, at most 65,536) for the position buffer, reused, and the published runs.
  - **Per frame:** text only, no allocation, except that appending the anchor's coordinates formats two doubles.
- **Overlap tester:**
  - **Masks and queries:** O(runs of both masks) for the masks, the overlap query (spec costs in `nvq/handoff.md` §7) and the drawn runs, only when a choice or the document changes.
  - **Per frame:** the dialog allocates combo text and small strings while open, like the other dialogs.
- **Overlay drawing:** O(drawn runs) per frame while shown, with no allocation.
- **Tag timeline, per frame while the animation panel shows:** O(entries × tags + begins and ends + tags entered). No allocation once its buffers fit: begin/end and entered buffers grow only when a larger result is seen, and the entered line reuses one `StringBuilder`.

### STEEL Core font path without allocations (2026-10-27)
- **The problem:** a JFR recording of the debug project, idle with input moving, showed about 1 GB/s of garbage. About 98% of it came from Nuklear's font callbacks in steel-core, which run for every character measured or drawn, every frame:
  - `SCTTFFace.advance` made one `MemoryStack.mallocInt` per character;
  - `SCTTFBitmapGraphic.getPackedQuad` made two `floats` and an `STBTTAlignedQuad` per glyph;
  - `SCNuklear` made an `NkUserFontGlyph.create` per glyph and a `mallocInt` per string.

  Under LWJGL 3.4's FFM memory backend, each of these makes heap wrapper objects, and the JIT can't remove them across the native upcalls.
- **The changes, all in steel-core:**
  - **`SCTTFFace`:**
    - It fills `int[] advances` for its packed codepoints (`0 … numberPackedChars − 1`) when it is made.
    - Codepoints outside that range ask the font through one native scratch int. That path is `synchronized`, because the width callback (main thread) and the glyph query (render thread) both read advances.
    - `shutDown` frees the scratch int and nulls both.
  - **`SCTTFBitmapGraphic`:**
    - It fills `float[] quads` (8 per packed codepoint) when it is made, and adds `quadX0` … `quadT1`.
    - Unpacked codepoints read codepoint 0's quad, as `getPackedQuad` already did.
    - `getPackedQuad` is unchanged. `shutDown` nulls the array.
  - **`SCNuklear`:**
    - The width callback decodes characters into one native int, `decodedCharacter`, allocated in `setupFont` and freed and nulled in `shutDown`.
    - The glyph query writes Nuklear's glyph struct by address (`NkUserFontGlyph.nwidth` etc. and `NkVec2.nx`/`ny` at `OFFSET` and `UV`) instead of wrapping it.
- **Checked:**
  - **Equivalence:** for all 1,200 codepoints tested (256 packed), the cached advances and quads equal the live stb calls bit for bit, and `shutDown` nulls the arrays (a scratchpad `FontCheck`).
  - **Tests:** the steel-core tests pass, and so do `NVQLaunch` (160), `DebugLaunch` (46) and `PaletteLaunch` (67).
  - **The recording after:** the same 35 seconds measured about 8 MB/s, with 4 young collections instead of 29. The committed heap the debug panel shows also fell from over 300 MB to 64 MB, because G1 no longer needs a large young generation.
- **Complexity:**
  - **Time:** O(packed chars) once per face and per font bitmap. After that, O(1) per character with no native call for advances or quads.
  - **Space:** 4 bytes per packed char per face, 32 bytes per packed char per bitmap (9 KB for 256), and one native int per face and per Nuklear instance.
  - **Garbage:** none per character on the font path.

### STEEL Core: the rest of the per-frame garbage (2026-10-27)
The owner's rule for these changes: a class that owns a cache implements `SCShutDown`, and its `shutDown` nulls the cache's arrays or clears its collections.
- **`SCGLSL`: all 11 vector and matrix uniform uploads** (`2i`/`3i`/`4i`, `2f`/`3f`/`4f`, and `Matrix2f`, `3f`, `4f`, `3x2f`, `4x3f`):
  - **The scratch:** each shader allocates one 64-byte native scratch when it is made, with `FloatBuffer` and `IntBuffer` views and its address.
  - **An upload:** JOML writes the value into a view, and the address-taking `ngl…` call uploads one value.
  - **Why not `getToAddress`:** JOML's `getToAddress` needs `sun.misc.Unsafe`, which the `org.joml` module can't reach on the module path. It threw `NoClassDefFoundError`, so the views are used instead.
  - **Shutdown:** `shutDown` frees the scratch and nulls the views and the address.
  - **Sprite Studio's static shaders:** `CSSSProject`'s `thePaletteShader` and `theTextureShader` were never shut down. That was harmless until each shader held native memory, and then LWJGL reported their scratches leaking at exit.
    - The fix is `CSSSProject.shutDownArtboardShaders()`, which `Engine.shutDown` posts to the renderer right after the project's own shutdown.
    - It also deletes their GL programs, which was missing before.
- **`SCNuklearRenderer.draw`:**
  - The three `NkBuffer` structs and the command memory are stack addresses instead of objects.
  - The blend state is read through `nglGetIntegerv` into stack memory.
  - Draw commands are walked by address (`nnk__draw_begin`/`next`), and `elem_count`, the texture id and the clip rectangle are read by address.
  - Nothing is cached, so the shutdown is unchanged.
- **`SCMultiControl`:** `update`, `pressed`, `struck` and `released` loop by index instead of using streams and `forEach`.
  - The results are the same, including for an empty set: `pressed` and `struck` give false, and `released` gives true.
  - Nothing is cached.
- **Checked:**
  - **Done:** the steel-core tests pass, and so do `NVQLaunch` (160), `DebugLaunch` (46) and `PaletteLaunch` (67), which render artboards through the new uniform path with no GL errors.
  - **Still to do:** the Nuklear renderer change can only be seen in the running app. It needs the owner's visual check that the UI draws as before, and another JFR recording.
- **Complexity:**
  - **Uniforms:** O(1) per upload, with 64 native bytes and two views per shader.
  - **The Nuklear draw:** O(draw commands) as before, with no objects per frame or per command.
  - **Controls:** O(controls²/3) per check, because `SCMixedList.get` walks its nodes. With the usual one to three controls, that is a single node.

### STEEL Core: window input and NanoVG frames (2026-10-27)
A third JFR recording measured about 6.6 MB/s. The main remaining sources were the window's cursor callback, `cursorPosition`, and `SCNanoVG.getFrame`.
- **`SCGLFWWindow`, cursor-move and scroll callbacks:**
  - **Before:** they were stored in `SCFunctionHook2<Double , Double , …>`, so each event boxed two doubles and `invoke` made a capturing lambda and an iterator.
  - **Now:** a private `SCCallbackList<K , C>` holds keys and primitive callbacks (`SCWindowCursorMoveCallback`, `SCWindowScrollCallback`) in parallel `ArrayList`s, and the GLFW callbacks call them by index.
  - **Semantics:** hooking with a key that is already present replaces its callback, as `HashMap.put` did. `unhookCursorMove`/`unhookScroll` return the callback that was hooked.
  - **Shutdown:** `shutDown` clears both lists.
  - **Unchanged:** key, button and other events still use the boxed hooks. They are infrequent.
- **`SCGLFWWindow.cursorPosition(double[] , int)`:** reads through a 2-double native scratch held by the window (`nglfwGetCursorPos`), freed and nulled in `shutDown`.
- **`SCNanoVG` / `SCNanoVGFrame`:**
  - **One frame object:** `SCNanoVG` keeps one frame object, made on first use and nulled in `shutDown`. `getFrame` begins it again (`begin`: push the stack, begin the NanoVG frame, apply the transform) instead of constructing a new one.
  - **Colors:** `fillColor`/`strokeColor` write into one `NVGColor` slot reserved on the frame's stack when it begins, by address. NanoVG copies the color when it is set, so the slot is reused. The public `color(int)` is unchanged.
  - **Behavior change, for misuse only:** a frame reference kept after `close` no longer throws once a new frame has begun, because it is the same object.
- **Left alone:** Sprite Studio's `Engine.getCursorWorldCoords` and `getCursorScreenCoords` return new arrays that callers may keep. Reusing arrays there would change what callers receive, and they are under 1 MB in the profile.
- **Checked:**
  - **Done:** the steel-core tests pass, and so do `NVQLaunch` (160), `DebugLaunch` (46) and `PaletteLaunch` (67).
  - **Not covered by the harnesses:** the NanoVG frame and the cursor and scroll callbacks need the owner's live check (the origin crosshair, the overlays, hovering, scrolling) and a JFR recording.
- **Complexity:**
  - **Events:** O(hooked callbacks) per cursor or scroll event, with no allocation. Hooking and unhooking are O(callbacks).
  - **Cursor position:** O(1), 16 native bytes per window.
  - **NanoVG frames:** O(1) per frame and per color, with one frame object per `SCNanoVG`.

### Garbage work: where it stopped (2026-10-27)
- **The owner's live checks:**
  - The exit leak is fixed.
  - Mouse, scrolling and the overlays work.
  - A fourth JFR recording measured about 6.3 MB/s with 2 young collections in 35 s. The first measured about 1,030 MB/s with 29.
- **The owner stopped here, for diminishing returns.** What remains, if picked up later:
  - **`UIUtils.toByte`/`asByte`, the biggest remaining source:** a 1-byte `MemoryStack.bytes` buffer per checkbox or selectable per frame. One reused native byte would do, owned by an `SCShutDown` class such as `Engine` or `Editor`.
  - **`SCVAO` buffer mapping:** `APIUtil.apiGetMappedBuffer` wraps the mapped memory in a new buffer every frame.
  - **UI label text:** the `nUTF8` buffers made for `nk_button_text` and similar calls. The owner deferred this.
  - **`CSSSProject.setCurrentArtboardByMouse`** creates an iterator on every update.
  - **A leftover stream:** a stream `anyMatch` on an `SCMixedList`, from a caller not yet found.
- **Open issue, not yet investigated:**
  - **What the owner saw:** since these steel-core changes, the frame right after clicking the button that creates the debug project draws the UI only partly, with some widgets cut off or missing. Later frames are fine, and the owner doesn't think this happened before.
  - **Suspects, most likely first:**
    1. **The `SCNuklearRenderer.draw` rewrite:** commands walked by address, and the command buffer memory from `stack.nmalloc`. If `nnk_convert` fails, for example because the command buffer is too small on a frame that suddenly has many more widgets, the frame draws partly. The old code ignored the result too, but it's worth logging it on that frame.
    2. **The reused NanoVG frame:** if two frames ever overlap, for example when project creation runs on the render thread during a frame, the reuse could interact with `endFrame`.
  - **How to find it:** log `nnk_convert`'s return value and `nk_buffer` sizes on that frame. Or temporarily restore the old object-based draw loop and see whether the glitch goes away.


- **Tile Sets section in the RHS tree (2026-10-30):** `RHSPanel.layoutRow` and `firstArtboardRow` count a "Tile Sets" header plus one row per tile set when expanded, placed between Animations and Visual Layers. `TileSet.numberTiles`. Time: O(1) per row laid out (same as the other sections), `firstArtboardRow` O(1) in the tile sets. Space: NA.

- **Unified creation dialogues (2026-10-30):** `Dialogue(SCNuklear , title)` owns a 400 x 520 px `ui` (`Dialogue.WIDTH`/`HEIGHT`) and tiles itself: two to a row with 8 px between them at the window center, each new row above the others with 12 px between rows, the block vertically centered (clamped so `y >= 0`; three or more rows are taller than most windows and overlap at the top). Placement comes from `leftXSetter`/`topYSetter`, so it follows opens, closes and resizes. Subclasses call `closeDialogue()` (idempotent, defers `ui.shutDown`, calls `onFinish`) and keep their own `close()` for extra cleanup. Migrated: New Project, Animation, Visual Layer, Artboard, Layer Type, Tag Type, Enumeration, Tile Set, Script, Text, Vector Text, Rename. The other dialogues still use the no-arg `Dialogue()` and are not tiled. Also fixed: `NewScriptMenu` and `TileSetMenu` never decremented the open count. Time: O(n) per dialogue per frame for placement (n = open tiled dialogues, `indexOf`), O(1) space, no per-frame allocation.

### Artboard layout overhaul (2026-10-31)
- `ArtboardLayout.arrange`: time O(n^2) worst case for n items (each row scans the remaining animations and loose artboards; `List.remove` is O(n)), O(n log n) to sort; space O(n). `arrangeArtboards` O(n^2) plus O(n) `moveTo`s. `Animation.getTotalWidth`/`getMaxFrameHeight` O(frames), O(1) space.
- `isAppendedToTopRow`/`setAppendedToTopRow`: O(1) expected, O(1) space; the identity set holds one entry per flagged artboard (cleared with the project). CTSP3 write O(loose artboards), read O(names). Settings read/write O(1).

### Tile sets and live placement (2026-11-01, §20)
Notation here: P = placements in a layer, S = tile sets, n = tiles in a set, a = a tile's area, V = visual layers of a tile, g = grid lines in view.
- **`TileRules`, `TileGrid` slot math:** O(1), no allocation.
- **Grid drawing, per frame while the panel is open:** O(g) time, with g at most the columns plus rows in view. The tool itself allocates nothing per frame; each `moveTo` or `lineTo` converts its point through STEEL's existing world-to-screen path, and `Editor.cursorCoords` returns a new 2-float array, as elsewhere.
- **Hover checks, per frame:** `selectRefusal` O(S · n) (`isTile`), `placeRefusal` O(P), no allocation (constant strings).
- **`TileSetPanel` layout, per frame:** O(S + n), no heap allocation of its own (structs made once, text on the `MemoryStack`), except a small canvas wrapper for the selected tile's outline. Space: 1 native byte and 4 small structs, freed in `shutDown`.
- **`ArtboardTileThumbnails.render`:** the staleness check is O(n) per frame with no allocation. A redraw is O(n) artboard draws, only when the set, its tiles, the shown palette or the edit count changes. Space: one 64 x 64 RGBA target per tile (16 KB of GPU memory each), kept up to the largest set seen, freed in `shutDown`.
- **Placing:** O(a · V) time, plus one region refresh, O(a · V). Space: per placement, O(a) records and one `DrawnPixel` per drawn pixel, as with shapes.
- **Removing a placement:** O(a + P).
- **`Artboard.refreshImage`:** adds O(1) (a check of the usage list).
- **`Layer.forEachObject`:** adds O(P) wherever objects are withdrawn or shown (saving, hiding, showing).
- **`flushTileUpdates`:** only after a tile changed and the mouse is up. O(placements of changed tiles · a · V) to redraw, plus O(P · r) box tests per layer, where r is the placements being redrawn. Transient space: O(r).
- **Saving:** O(S · n + all placements). **Loading:** the same, plus drawing every placement, O(all placements · a · V). Only names and positions are stored in the file, not pixels.
- **`backupTileUse`, `forgetTileUse`, `restoreTileUse`:** O(S · n + placements of the artboard · P), only when an artboard is removed or restored.
- **Caches:** `ArtboardTileThumbnails` (owned, `SCShutDown`, freed on the render thread from `Engine.shutDown`) and `TileUpdates`' changed list (cleared by `CSSSProject.shutDown`).

### Break Apart tile set destinations (2026-11-01, §7)
Notation here: G = groups, S = tile sets, p = pieces.
- **Menu layout, per frame while it's open:** each group choosing Add to Tile Set costs O(G · S) for its fit count and removed-set check, and each group with a name costs O(G) for duplicate names, so O(G · (G + S)) in all. It allocates the status strings and name decoding as before, plus up to 2 small field buffers per group (128 bytes of native memory each, freed on Remove Group and in `shutDown`).
- **`BreakApartEvent`:** adds O(p + G) to the first do. Redo and undo add O(p), and undo's tile removal is O(n) per tile for a set of n tiles. Space: one small event and one `EnvironmentTile` per piece that joins a set.
- **Caches:** none added. The fields hold a `TileSet` reference only while the menu is open, cleared in `shutDown`.

### Break Apart rectangular groups (2026-11-01, §7)
- **`BreakApartLayout.compute`:** still O(G + n) time and O(n) space for G groups and n selectors, with O(1) added per group and per selector. It already runs every frame while the menu is open; this adds no allocation per selector.
- **`Group`:** two more fields, O(1) per group. `Group.copy` stays O(1).
- **Menu layout:** O(1) per group per frame for the new row. No new buffers.
- **Beside Previous, the Start combo's height:** NA.
- **Caches:** none added.

### Break Apart: Y Offset no longer sets the auto V gap (2026-11-03, §7)
- **`BreakApartLayout.compute`:** one branch removed. Time and space are unchanged: O(G + n) time, O(n) space.

### Break Apart: New Row under the first rectangle, Don't Copy Overlapping Groups (2026-11-03, §7)
- **`BreakApartLayout.compute`:** O(1) more per group and per selector; no allocation.
- **`BreakApartLayout.overlapsEarlierGroup`:** O(n²) worst case (each selector against the earlier groups' selectors), O(n) space for the result. It runs only when the laid-out selectors change, not every frame. About 500,000 rectangle tests for 1,000 selectors.
- **`BreakApartMenu.selectorsToBreak`:** O(n) per frame for the equality check, as `publishPreview` already did. The kept list is O(n), made only after a change or a toggle.
- **Caches:** `laidOut`, `kept` and `overlapping` in `BreakApartMenu`, nulled in its `shutDown` (it already implements `SCShutDown`).

### Break Apart: offsets on every group, pixel or Width/Height units (2026-11-03, §7)
- **`BreakApartLayout.compute`:** O(1) more per group (the offset in pixels, the row start); no allocation. Still O(G + n) time and O(n) space.
- **`Group.offsetPixelsX/Y`, `Group.offsetInSizes`:** O(1).
- **`BreakApartLayout.effectiveVerticalGap`:** O(G), only when the units checkbox is clicked.
- **Menu layout:** one more row per group, O(1) per group per frame. No new buffers.
- **Caches:** none added.

### Break Apart: groups joining other groups' new tile sets; row layout (2026-11-03, §7)
- **Menu, per frame:** a joiner's problem check and the fit checks are O(G) each (`addsTo` over earlier groups, plus `indexOf`). The drop-down's count adds O(G²) per Add to Tile Set group while its drop-down is laid out. Overall O(G · (G + S)) per frame, as before but with G more candidates per drop-down. No allocation besides the existing label strings.
- **Copy Previous Groups:** O(n²) reference remap for n copied groups, per press.
- **`BreakApartEvent.makeTileEvents`:** O(G²) to decide which new sets get pieces, plus O(p) adds as before. Space: one array of G set references during the first do.
- **Row layout:** NA.
- **Caches:** none added. `DestinationFields.newSet` is cleared in `free()` and when its group is removed.

### Break Apart: Select By Brush (2026-11-03, §7; revised the same day)
- **`BreakApartLayout.compute`:** for a group with edits, `applyBrushEdits` is O(m log m + a log a) for m selectors from the settings and a added cells: a sort to reading order, a `TreeSet` of taken cells, and one `Cell` per selector. Groups without edits cost nothing extra. Like the rest of `compute`, it runs every frame while the menu is open and allocates. **`Group.copy`:** O(a + r log r).
- **Brush update, every frame while on:** O(1). `hover` allocates nothing and calls into the render only when the cell changes.
- **`press` and `drag` (a new cell):** O(n) for the occupancy check over the laid-out selectors, plus O(log a + log r). An unchanged cell during a drag is O(1).
- **Menu layout:** O(1) per group; ticking is O(G) to untick the others.
- **`Editor.begin/endBreakApartBrush`:** O(1) plus closing a panel.
- **Space:** a + r `Cell`s per group, owned by the group.
- **Caches:** none added. The hover record in `BreakApartRender` is cleared when brushing ends.

### Color panel tabs (2026-11-05, §13 LHS)
- **What changed:** the color panel (`LHSPanel`) is now an `SCETabbedUserInterface` with a Colors tab (picker, Customize) and a Palette tab (`PaintersPalette`). The Colors/Palette switch row was removed, and `PICKER_HEIGHT` went from 200 to 228 so the picker takes the 28 px (row plus spacing) it freed; Colors-tab height is unchanged. The Palette tab is 28 px shorter than before. Selecting the Palette tab closes the customizer (`onTabSelected`), as the old switch did. Width still changes to `PaintersPalette.PANEL_WIDTH` on the Palette tab, through `sizePanel`. The tabs are made once there is a project, so with none the strip is empty. While a nonvisual layer's value picker shows, the tab strip still shows, but neither tab's content applies.
- **steel-core (reinstalled with `mvn install`):** `SCETabbedUserInterface` no longer strips `UI_ICONIFYABLE`, because the color panel must stay minimizable. It reserves room for the minimize button beside the close button, draws its tabs while minimized from the new protected hook `SCUserInterface.layoutMinimized()` (called between Nuklear's begin and end when the body is skipped), and closes the outline right under the tabs. `SCUserInterface.layout` now also sets `hovered`, `focused` and `collapsed = true` while minimized, so `minimized()` finally turns true (nothing else used it; `LHSPanel` still detects minimizing by `sizePanel` not running).
- **Not verified visually:** compiles only. Owner hand testing needed: minimize and restore, the minimize button against the last tab, tab clicks while minimized, and the Palette tab's width change.
- **Complexity:** `LHSPanel`: NA (O(1) per frame, as before; `SCETab.selected()` is O(1)). `layoutMinimized`: O(t) for t tabs, no allocation. Tab strip per frame is unchanged.

### RHS tree tabs (2026-11-06, §13 RHS)
- **What changed:** the RHS tree window (`RHSPanel.ui`) is now a multi-row `SCETabbedUserInterface` (`multiRow(true)`, still minimizable). Tabs: Animations, Tile Sets, Visual Layers, Nonvisual Layers, Artboards (selected at start), Text Notes. The project root row, the section headers and their expand flags are gone. Animations, Tile Sets, Artboards and Text Notes start with a row holding the tab's count and an Add button (the old `+` actions); Visual Layers has nothing to add. Nonvisual Layers keeps the Layer Types, Tag Types and Enumerations drop downs with their `+` buttons. Each tab's list has its own list-view name, so each scrolls on its own.
- **Filter:** the field above the tabs filters the shown tab by name (case-insensitive substring, no allocation); Nonvisual Layers filters its three lists together. The count beside the field is `shown/total` for that tab. Artboards use the same cached `matchingArtboards` as before. The full lists are still refilled each frame for `dropDeletedSelection`, so filtering never drops the selection.
- **Reveal:** an artboard made current from the canvas selects the Artboards tab and scrolls to it. With no project the tab strip still shows, over the "No project is active" text.
- **Not verified visually:** compiles only. Owner hand testing needed: tab wrapping and rotation, minimize and restore, Add buttons, the Nonvisual drop downs, filtering each tab, thumbnails on the Artboards and Animations tabs, content height with the two-row header.
- **Complexity:** per frame, refilling the full small lists is O(n) as before, plus filtering the shown tab's lists O(n·m) for filter length m with no allocation (a text note's name is built in the shared label). Row layout is O(visible rows), except the Animations and Nonvisual walks, which are O(animations) and O(1). Artboard cache unchanged. Add buttons' `Runnable`s are made once. steel-core untouched.

### Sprite Studio on STEEL's Tiles (2026-11-08, §21)

Notation: w × h is a tile or image size, n is the anchors of a map layer, k is the anchors in a changed box, P is the placements on one visual layer, t is the tiles of an authored set, g is the group entries, s is the loaded sets, and m is the levels in the project.

- **`TileLibrary.load`:** O(image pixels + file bytes) time (ImageIO decode, one palette lookup per opaque pixel, CRC, texture upload). Space is one `LookupPixel` slot per pixel, kept, plus the files' bytes, kept for saving. It runs when a set is loaded, not per frame. **`unload`:** O(1) plus freeing textures. **`entry(set)`:** O(s).
- **`LevelMap.tilesChanged`:** O(placed anchors on the layer + k) per applied batch. It allocates one `TilePlacement` per new anchor and boxes map keys. **`place`:** O(w · h) to draw. **`drawAll` / `withdrawAll`:** O(n · w · h). **`save`:** O(map content). **`load`/`copyTo`:** O(content + n · w · h).
- **`CSSSProject.removeTilePlacement`:** O(P · lifted) to find overlapping placements above the removed one, plus O(lifted · w · h) to redraw them. Within one map layer tiles don't overlap, so `lifted` is usually 1. It reuses the `liftedPlacements` list, which `shutDown` clears.
- **`CSSSProject.levelsUse`:** O(B + layers of levels) per unload attempt.
- **`LevelTiles`, every update while showing:** `follow` is O(1), apart from a `TileBrush` made when the level changes. `updateBrush` is O(1) plus the library brush's own cost; one `int[2]` comes from `LevelMap.cells`. **`render`:** O(visible grid lines + footprints) with no allocation, apart from `cells`. The `followLevelTiles` Runnable is made once. The stroke list is cleared at each stroke's end and in `shutDown`.
- **`TileMapEditEvent`:** undo and redo are O(edits + placements drawn).
- **`TileSetChangeEvent`, `RemoveTileEvent`, `MakeLevelEvent`:** O(t + g + terrain tiles) to copy lists. `MakeLevelEvent` redo is `drawAll`.
- **`TileSetEditorPanel` layout, per frame:** O(sets + t + groups). There is no allocation apart from Nuklear's canvas wrapper.
- **`TerrainEditorMenu` layout, per frame:** O(terrains · terrain tiles + t), plus `TerrainCoverage.missing`, which is O(47 · terrain tiles) and allocates its list each frame while open. Each change copies the terrain lists.
- **Terrain coverage chart (2026-12-10):** `TerrainEditorMenu` no longer calls `TerrainCoverage.missing` each frame, so its per-frame list allocation is gone. `TerrainCoverageMenu` layout, per frame: O(47 · R · 8) to count covering tiles (R = the terrain's tiles) plus O(47 · 8) for the selected tile's fits and 47 × 10 canvas rectangles; the hovered shape's tooltip adds O(R). No heap allocation apart from Nuklear's canvas wrapper; the counts array, label and 3 `NkRect`s and 8 `NkColor`s are made once and freed when it closes. `giveShape` and `click`: O(R), plus the usual terrain list copy of a change.
- **Any trap fix (2026-12-11):** `nextValue` unchanged, O(terrains) on a click. `looseNeighbors` is O(8); per frame it adds O(8) per shown thumbnail and once for the selected tile. Muted buttons push and pop two style colors through views looked up once (nulled when the menu closes); the tooltip and warning reuse the `StringBuilder`. Space: 2 `NkColor`s and 1 `NkRect`, freed when the menu closes.
- **Terrain tile thumbnails (2026-12-11):** layout of the middle group, per frame: O(t + terrain tiles · t) as the name list was, with no heap allocation apart from Nuklear's canvas wrapper (the tooltip label is the reused `StringBuilder`); 3 `NkColor`s are made once and freed when the menu closes. `showTerrainThumbnails` is O(1). `renderTerrainThumbnails` is O(t) per frame to check plus O(sets) for the deleted-set check; a redraw (on an edit, palette change or set change) is O(t) 64 × 64 draws. Space: one 64 × 64 RGBA texture and framebuffer per tile of the shown set (16 KB each), reused and freed in `shutDown`. The deleted `ArtboardPreview` and its texture are gone.
- **`TileSetExporter`:** `gather` is O(Σ tile pixels · V) (visual composite) and O(atlas pixels) space, and `layOut` is O(t + g). `write` is O(atlas pixels) for ImageIO and indexing, plus a `HashMap` of the colors used; the NVQ document is O(project nonvisual data). This runs per export only.
- **`BreakApartEvent.group`:** O(adds) per group. **`BreakApartMenu.fits`:** O(G) per call, with no allocation.
- **`CTSP3File` tile data:** O(sets · (t + g + terrain tiles) + library bytes + Σ level content) to write and to read.
- **Loading old 20261102 placements:** O(placements · w · h · V), once per load.
- **Caches:** `TileLibrary` (textures, lookups) is freed in `CSSSProject.shutDown`. `LevelTiles` is freed in `Editor.shutDown`. `CSSSProject.liftedPlacements` is cleared in its `shutDown`. `TileSetEditorPanel` frees its Nuklear structs in `shutDown`.

### Scripting API cleanup (2026-12-04, §9)

Notation: f is a script file's size, a is the length of typed arguments, w × h is a selection's bounds, L is a traceback's lines.

- **`JythonScriptExecutor.load`:** O(1) (one `lastModified` read and a map lookup) when the script is loaded and unchanged, which replaces compiling and running the module on every run. O(f) to compile and run it when it is new or changed. Space: one `PythonInterpreter` per script used, freed when the file changes and in `shutDown` (`Editor.shutDown`), as the cache rule requires.
- **`ScriptEvent`:** O(1) time and space over the script's own event, per `_do`, `undo` and `shutDown`. A wrapped event that isn't a `CSSSMemoryEvent` costs one extra `ShutDownEventEvent` when it leaves the stacks, which does nothing.
- **`ScriptErrors`:** O(L) per error to describe and shorten it; nothing is allocated while there are no errors. `showScriptErrors` is one queue poll per update.
- **`ScriptApi.splitArguments`:** O(a). **`template`:** O(template length), once per new script.
- **Exporter scripts:** one `ByteBuffer.duplicate()` per export call (O(1), shares the pixels).
- **`Select_AreaBrush.renderSelectionOutline`:** O(selection outline) per frame, only while the Script Brush is current and something is selected; no allocation (it reuses the brush's `screenToWorld` array).
- **Script brush use in `Editor`:** O(1) added per frame (the failed check and the wrap of its event).
- **`CSSSBrush.forget`:** O(brushes), once per script brush chosen.
- **The bundled selection scripts:** GradientSelection is O(w · h) and copies the mask, O(w · h) space. SelectionToArtboard is O(w · h).
- **Removals** (palette scripts, the selecting script machinery, `ScriptingUtils`, the extra hotkeys and icons): NA.

### Steam Workshop flow (2026-12-10, §22)
- **Download list fixes** (no duplicate on update, removal on unsubscribe): O(n installed items) per download event, as before; no new space.
- **`itemFor`:** O(n installed items) per script choice; nothing kept.
- **Staging:** O(script size) time per upload; disk space O(script size) per item, replaced each upload.
- **Query of the user's items:** O(k) time to read k ≤ 50 results per menu open; O(k) space for the results until the next query.
- **Update menu list:** O(k) per frame with no allocation (labels made once per result set; selection by identity). Name check O(k) per frame, no allocation (title compared before the ID is made).
- **`validate`:** O(script size) once per upload; the interpreter is the executor's cached one.
- **Trust:** O(t) to read t approvals once; O(1) per check; O(t) space in a `HashSet` owned by `WorkshopTrust` (`SCShutDown`, freed in `Engine.shutDown`).
- **Progress window:** O(1) per frame; one `ItemUpdateInfo` reused and nulled at shutdown; its text is remade only when the status or byte counts change.
- **Everything else** (crash fixes, radios, tags, the delete button): NA.

### Resizable bottom panels (2026-12-11, §23)
- **`PanelSlot.update`:** O(1) per frame. The panel lookup scans at most 3 entries. The STEEL widget makes a few LWJGL struct wrappers per frame (`context.input().mouse().pos()`, the style reads); this is a small garbage source, only while a panel shows.
- **Edge suppliers** (`topY`, `height` and the others): O(1) per frame, no allocation (method references made once in `attach`).
- **Space:** O(1): three widgets and two fixed arrays of 3, made once. Nothing native, so no `SCShutDown`.
- **Widget `setEdges`, `hovering`, `dragging`; `TilesPanel.ui()`:** O(1), no space.

### The color panel's width (2026-12-11, §23)
- **`LHSPanel.updateResizer`:** O(1) per frame. The widget's few LWJGL struct wrappers per frame, as for the slot, happen only while the edge can be grabbed. The width is applied by `sizePanel` only when the tab or mode changes.
- **Space:** O(1): one widget and two ints, made once.

### RHS panel refactor, step 1 (2026-12-11, §24)
- **`inspectorTopY`, `bottomY`, minimize detection:** O(1) per frame, no allocation (the setter is a method reference made once).
- **Space:** O(1): two booleans.
- **`SCETabbedUserInterface.headerHeight()`:** O(1), no space.

### RHS panel refactor, step 2 (2026-12-13, §24)
- **Right edge of the bottom slot:** O(1) per frame: `setEdges`, `setMinimumSize` and the clamp are a few comparisons, with no allocation. `width()` is O(1).
- **Inspector minimize detection:** O(1) per frame (`hasUserInterface` is a list lookup over the few UIs, as `Popups.sync` already does).
- **Space:** O(1): two booleans in `RHSPanel` and one int in `PanelSlot`.

### Dead code removal (2026-12-12, §25)
- **Deleted classes and methods:** NA (removal).
- **Startup:** no longer creates a NanoVG font for each of the G files in `assets/fonts`. That saves O(G) font loads, and the native memory of those fonts until exit.
- **Per frame:** `renderEverything`'s call over the always-empty vector text list is gone (O(1) saved). The `runFreemove` text checks are gone too.
- **`putColorInImage2` in place of `putColorInImage3`:** unchanged; the code was the same apart from one null check.
- **`CSFolder.createFile(name)`:** unchanged; the removed `write()` returned at once.

### Command line mode (2026-12-13, §26)
- **The GUI:** unchanged per frame. The constructor, `run`, `shutDown`, the notifications and `CSSSException` gained O(1) branches. `UserSettings2.read` calls the same layout code through a helper (O(1) more).
- **Start:** `-help` and `-version` without OpenGL, O(commands). Otherwise the GUI's start without Nuklear, the panels or the previous project. `readForCli` is O(settings lines).
- **Parsing:** O(tokens) per line or command line; each token is a hash lookup. The registry is built once, O(commands + options).
- **Per command:** O(1) more than the event it pushes (`handleEvents`, a temporal pass, draining script errors, a GLFW poll). The events cost what they do in the GUI.
- **`-info`:** O(artboards × layers + animations × frames + notes + palettes + subregions + NVQ definitions + tiles + groups + terrains).
- **Name lookups** (artboards, animations, sets, palettes, layer types): O(n) scans, done once per command.
- **`-palette-cells`:** O(cells + the cells' bounding box). The grid is the box's size, then one refresh of blends, O(artboard pixels), only for the shown palette.
- **`-text`:** O(text pixels) to rasterize and look up colors, then the paste.
- **`-break-apart`:** O(groups²) destination checks, O(selectors) for overlaps and validity, and O(selector area) for `-skip-empty`; then `BreakApartEvent`.
- **`-tile-group`:** O(entries + grid cells), with a boolean grid of the group's size. **`-terrain`:** O(tiles × terrains) for the one-terrain-per-tile rule, and O(1) per tile for neighbors.
- **`-export`:** the exporter's cost, plus O(files) existence checks.
- **Script lookup:** O(scripts in the folder) locally, O(items) in the Workshop folder, plus reading each candidate's small `.ctsim`.
- **Space:** O(1) session state. Each command allocates in proportion to its input (grids, lists of targets). Nothing is cached, so no `SCShutDown` owner is needed. `ProjectExporter` keeps one `Future` per export.

### CLI `-find-sprites` and `-dump`, image import orientation (2026-12-14, §26)
- **Reading pixels** (both commands): O(region pixels × visible visual layers) to find pixels a layer has, plus the composite (O(layers)) where one does; `-layer` is O(region pixels). One `int` per region pixel, so a 2057 x 892 sheet is about 7 MB, freed after the command.
- **`-find-sprites`:** O(region pixels) for the flood fill (a `boolean` per pixel and a growing `int` stack). Joining sorts by left edge and compares neighbors in reach, repeated until nothing joins: O(p log p + p × nearby) per pass, O(p²) in the worst case, with p at most 50,000. Rows: O(p log p). Spacing: O(boxes) per candidate, 3 candidates per row.
- **`-dump`:** O(region pixels) with a hash map of colors, O(colors) for the key, and output of O(region pixels × symbols per pixel). `-trim` adds O(region pixels).
- **`ImageImporter`:** O(1) more per import, two global flag changes.
- **Space:** nothing kept between commands, so no `SCShutDown` owner is needed. No change per frame.

### CLI `-verbose` and the full reference (2026-12-14, §26)
- **Per command, with `-verbose`:** O(tokens) to echo the command, O(1) for the time, undo counts and project counts (sizes kept by the lists). After an error: O(cause chain + stack depth). Without `-verbose`: O(1) more (one flag check).
- **Did-you-mean:** only on an unknown switch, O(switches × length²) Levenshtein distances, about 80 switches; nothing on success.
- **Start-up checks:** O(commands × (value words + examples × tokens)) once, when the registry loads; well under a millisecond's worth of the sub-second `-help`.
- **`-verbose -help`:** O(reference text), about 92 KB printed. `-help COMMAND`: O(that command's text).
- **`-add-frames`:** O(artboards²) for the duplicate check, on the few artboards given; then the events as before.
- **Space:** the reference is static text owned by the registry for the process's life, like the commands. No cache, no per-frame cost, no `SCShutDown` owner needed.

### CLI name suggestions and quiet logs (2026-12-14, §26)
- **Name suggestions:** only when a lookup fails: O(names × length²) for the distances, over the project's artboards, animations or the like; nothing on success.
- **Logs:** O(1) more per log line (a flag check); without `-d` the line is still formatted, then dropped. STEEL Core's `say` still builds its message, then writes to no stream. The app is unchanged.
- **Space:** none kept.

### `-find-sprites` grid (2026-12-14, §26)
- **Grid search:** per axis, O(S × (b + S)) for sizes S up to min(1,024, the artboard's side) and b boxes, with one `int[S + 1]` difference array reused across sizes; then up to 40 × 40 pairs, each O(b) with a hash map of cells. Skipped for one box or over 5,000 boxes. 254 ms for a 2057 x 892 sheet of 351 sprites, pixel reading and flood fill included.
- **Output:** O(cells) for the grid rows and the suggestion.
- **Space:** O(S + b) during the command; nothing kept.

### Picker group names: `-rename-tile-group`, `-group-name` (2026-12-14, §26)
- **`-rename-tile-group`:** O(groups) to find the group and check the name, O(groups) to copy the list for the `TileSetChangeEvent`; entries are shared, not copied. Space O(groups).
- **`-group-name`:** O(groups²) to check names against the other groups of the break apart, on the few groups given, plus O(set's groups) per named group for an existing set. Space O(1) more per group (one string reference in `GroupOutput`).
- **`BreakApartEvent`:** O(1) more per picker group to choose its name. The app is unchanged per frame.
- **Space:** nothing kept or cached; no `SCShutDown` owner needed.

### Version 1.0.0 (2026-12-16, §25)
- `Engine.VERSION_STRING` is now the constant `"1.0.0"` (it was `"Beta 1.19"`, built with `String.format`). NA: a compile-time constant, read only by `-version` and the startup log line.
