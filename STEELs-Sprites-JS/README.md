# STEEL's Sprites JS

Plays animations exported by COLDSTEEL's Sprite Studio in browsers and Node. It's the JavaScript companion to the Java and C versions of STEEL's Sprites.

When you export a project with **Export Animations** checked, Sprite Studio writes an image of the project and one `.ctsa` file per animation. A `.ctsa` file says where that animation's frames are in the image and how long each frame lasts. This library reads those files and steps through the frames for you.

- **Dependencies:** none. It's plain ES modules, and works in modern browsers and Node 18 and later.
- **Formats:** it reads the current version 2 files (`CTSA` magic number, big endian) and version 1 files exported before 2026-10-22.

## Putting animations on a website

Copy `dist/steels-sprites.iife.js` next to your page along with the files Sprite Studio exported. Then:

```html
<script src="steels-sprites.iife.js"></script>

<steels-sprite src="export/Walk.ctsa" image="export/MyProject.png" scale="4"></steels-sprite>
```

That's all a page needs. Each `<steels-sprite>` loads its files and plays. Every sprite from the same export shares one download of the image.

| Attribute | Meaning |
| --- | --- |
| `src` | the `.ctsa` file |
| `image` | the image exported with it |
| `scale` | screen pixels per image pixel, a whole number, 1 by default |
| `speed` | playback speed, 1 by default; 2 is twice as fast |
| `loop` | `"false"` plays once, stops on the last frame and fires `end` |
| `autoplay` | `"false"` shows the first frame until `play()` is called |
| `fallback-frame-time` | milliseconds for frames of no length; Sprite Studio's default frame length is 0, so set this or custom frame times in Sprite Studio |

- **Methods:** `play()`, `pause()`, `goTo(index)`.
- **Properties:** `playing`, plus `animation` and `player` once the files have loaded.
- **Events:**
  - `load` and `error` when the files load or fail;
  - `frame`, with the new index in `event.detail.index`;
  - `end`, when a sprite that doesn't loop finishes.
- **Built in:**
  - pixel art stays sharp at any scale and on high-density screens;
  - sprites scrolled out of view pause and continue where they were;
  - visitors whose system asks for reduced motion see the first frame until `play()` is called.

**Which file to use:**
- **`dist/steels-sprites.iife.js`:** a classic script that makes `window.STEELsSprites`. It needs no modules or build step.
- **`dist/steels-sprites.js`:** the same as one ES module, `import { CSAnimation } from "./steels-sprites.js"`.
- **`src/index.js`:** the separate source modules, for bundlers. `index.d.ts` has the TypeScript types.

`npm run build` makes both files in `dist`. Each is about 33 KB unminified, and a minifier and gzip shrink them well.

**Hosting notes:**
- **Serve over HTTP.** The page has to come from a web server; opening it as a local file blocks `fetch` and modules. `npm run serve` serves this folder for trying things out.
- **Other domains need CORS.** A `.ctsa` file fetched from a different domain needs that server to send CORS headers. Images from other domains display fine.
- **Content type:** any type works for `.ctsa` files, for example `application/octet-stream`.
- **Fractional pixel ratios:** at 125% or 150% display scaling, image pixels can't all be the same number of screen pixels. Sprites stay sharp, but some pixels are one screen pixel wider than others. Whole-number ratios such as 1 and 2 are exact.

## Drawing it yourself

For a game loop or your own canvas, use `CSAnimation` directly:

```html
<canvas id="game" width="256" height="256"></canvas>
<script type="module">
	import { loadImage , loadAnimation } from "./steels-sprites.js";

	const sheet = await loadImage("export/MyProject.png");
	const walk = await loadAnimation("export/Walk.ctsa" , sheet , { fallbackFrameTime: 100 });

	const context = document.getElementById("game").getContext("2d");
	//keeps pixel art sharp when drawn larger
	context.imageSmoothingEnabled = false;

	function frame() {

		walk.update();
		context.clearRect(0 , 0 , 256 , 256);
		walk.draw(context , sheet , 64 , 64 , walk.frameWidth * 4 , walk.frameHeight * 4);
		requestAnimationFrame(frame);

	}

	requestAnimationFrame(frame);
</script>
```

To put an animation on a canvas you already have, `new SpritePlayer(canvas , animation , image , { scale })` does the sizing and drawing, and runs in the same shared loop as the element.

## Viewer

Run `npm run serve`, then open `http://localhost:8080/example/`. `example/embed.html` shows the element: different scales and speeds, and a sprite that plays once when a button is pressed. The viewer starts with the axe spin from `data/projects/Axe Spin 3.ctsp`, exported by Sprite Studio into `example/axe-spin/`: eight 75×75 frames of 62.8 ms each. To play your own:
- choose an exported image and one of its `.ctsa` files, or drop both on the page;
- Pause, Step and Scale control playback;
- **Show the whole image** outlines the current frame on the full image;
- **Frames of no length last** sets `fallbackFrameTime` for frames left at 0 ms;
- the info lines list each frame's length and warn about frames that last 0 ms or 0 updates.

## Node

```js
import { readFile } from "node:fs/promises";
import { readCTSA , CSAnimation } from "steels-sprites";

const file = readCTSA(await readFile("export/Walk.ctsa"));
//pass the width and height of the image exported with it
const walk = new CSAnimation(file , 256 , 128);
```

## API

### `readCTSA(data , { v1LittleEndian = true })`
Reads a `.ctsa` file from an `ArrayBuffer`, typed array, `DataView` or Node `Buffer`. It returns:
```js
{ version , name , leftU , bottomV , topV , widthU , frames: [{ time , updates , swapType }] }
```
- **Errors:** throws a `CTSAError` if the data is cut short or comes from a newer version than this library reads.
- **`v1LittleEndian`:** only matters for version 1 files. Version 1 stored everything after the name in the exporting machine's byte order, which is little endian on every machine Sprite Studio runs on.

### `writeCTSA(file)`
Writes a version 2 `.ctsa` file as a `Uint8Array`. For a file Sprite Studio exported, the output is byte-for-byte the same file. It's mainly useful for tools and tests.

### `loadAnimation(url , image , options)` and `loadImage(url)`
- **`loadAnimation`** fetches a `.ctsa` file and returns a `CSAnimation`. `image` is the exported image, or anything with its `width` and `height`.
- **`loadImage`** loads an image in a browser.

### `new CSAnimation(file , imageWidth , imageHeight , { now , speed , loop , fallbackFrameTime })`
An animation with its own playback position. Make one per sprite, or `clone()` one you've loaded.
- **`now`** returns the current time in milliseconds and defaults to `performance.now()`. Pass your own clock for a game loop with fixed steps or for tests.
- **`speed`** (1 by default), **`loop`** (true) and **`fallbackFrameTime`** (0 ms) are also properties you can change while it plays.

| Member | What it does |
| --- | --- |
| `update()` | Call once per game frame. It advances at most one frame per call, like Sprite Studio's own player, so every frame shows for at least one update, even a frame of 0 ms. A swap-by-updates frame counts one update per call. A swap-by-time frame ends once its time has passed, and the next frame is timed from when this one was due to end, so after a slow update the animation catches up instead of falling behind. A backlog longer than the whole animation, such as from a hidden tab, is dropped. The first call starts timing frame 0. Returns `true` if the frame changed. |
| `draw(context , image , x , y , width? , height?)` | Draws the current frame on a 2D canvas. |
| `sourceRect()` | The current frame in image pixels, `{ x , y , width , height }`, with y measured from the **top**, the way canvas and most image APIs expect. |
| `frameUVs()` | The current frame's `{ leftU , rightU , bottomV , topV }`, with V measured from the **bottom**, as in OpenGL/WebGL. |
| `frameWidth` , `frameHeight` | Size of one frame in pixels. |
| `currentFrame` , `current()` | Index and timing of the current frame. |
| `goTo(index)` , `reset()` | Jump to a frame, or go back to frame 0. |
| `pause()` , `resume()` , `paused()` | Hold the current frame; resuming keeps the time it had left. |
| `speed` , `loop` , `fallbackFrameTime` | Playback speed; whether to start over after the last frame; milliseconds for frames of no length. |
| `ended` , `onEnd(callback)` | Whether a non-looping animation has stopped on its last frame, and a callback for when it does. Returns a function that removes the callback. |
| `onAdvanceFrame(callback)` | Calls `callback(index , uvs)` when `update()` changes the frame. Returns a function that removes the callback. |
| `totalMilliseconds(msPerUpdate = 1000 / 60)` | Length of one playthrough. |
| `clone()` | A copy that starts at frame 0. |
| `frames` , `name` , `leftU` , `bottomV` , `topV` , `widthU` | The file's contents. |

`SWAP_BY_TIME` (0) and `SWAP_BY_UPDATES` (1) are the values of a frame's `swapType`.

### `SpritePlayer` , `<steels-sprite>` and loading
- **`new SpritePlayer(canvas , animation , image , { scale , autoplay })`** sizes a canvas to one frame times `scale`, draws without smoothing, and plays in one `requestAnimationFrame` loop shared by every player. It has `play()`, `pause()`, `playing`, `scale`, `render()` and `destroy()`.
- **The element** is described under "Putting animations on a website". `defineSpriteElement(tagName)` defines it under another name.
- **`loadSharedImage(url)` and `loadSharedCTSA(url)`** load each URL once and share the result. The element uses them.
- **`prefersReducedMotion()`** reports the visitor's motion setting.

## Differences from the Java version

- **Frame timing starts on the first update.** Java's timer was never started, so its first frame ended immediately.
- **Playback keeps its pace.** Each frame is timed from when the previous one was due to end, so slow updates are caught up on.
- **Zero-update frames advance.** A frame set to swap after 0 updates moves on each update, where Java would never reach it.
- **Canvas rectangles are built in.** `sourceRect()` and `draw()` give image rectangles with y from the top. Java only gives UVs.
- **Version 2 files are supported**, as well as version 1 files.
- **Website extras:** speed, play-once, pause that keeps timing, a fallback for frames of no length, the `<steels-sprite>` element and the bundles have no Java equivalent.

## The file format (version 2)

Every multibyte value is big endian.

| Field | Type | Meaning |
| --- | --- | --- |
| magic | 4 bytes | the ASCII characters `CTSA` |
| version | int32 | 2 |
| name | string | a 1 to 4 byte size prefix (the top two bits of the first byte give the number of bytes after it, and the remaining bits hold the length), then that many UTF-16 code units of 2 bytes each |
| frames | int32 | number of frames |
| leftU | float32 | left edge of frame 0, as a fraction of the image's width |
| bottomV | float32 | bottom edge of the frames, as a fraction of the image's height, measured from the image's bottom |
| topV | float32 | top edge of the frames, measured the same way |
| widthU | float32 | width of one frame, as a fraction of the image's width |
| then per frame: time | float32 | milliseconds the frame lasts when it swaps by time |
| updates | int32 | updates the frame lasts when it swaps by updates |
| swapType | uint8 | 0 swaps by time, 1 swaps by updates |

- **Frame positions:** frames sit side by side, so frame `i` spans `leftU + i * widthU` to `leftU + (i + 1) * widthU`.
- **Empty animations:** an animation with no frames has every UV set to `-1`.
- **Version 1:** these files have no magic number or version. They start with the name, followed by the same fields in the exporting machine's byte order.

## Tests

```
npm test
```

That runs the Node tests, including the new playback options and a check that the bundle matches the source. `npm run test:browser` runs every test page in headless Chrome or Edge, in real time; set `CHROME` if the browser isn't in a usual place.
- **`browser.html`:** draws every frame of Sprite Studio's exported PNGs on a canvas and checks the pixels. It also plays the axe spin on the browser's clock and checks that the frames advance in order at their speed.
- **`element.html`:** tests `<steels-sprite>`:
  - the image downloads once for two sprites;
  - scale, speed, pause, `goTo` and play-once, with pixel-exact frames;
  - `autoplay="false"`, pausing offscreen, error events, an empty animation, and removal.
  - It runs a second time with reduced motion emulated.
- **`bundle-script.html` and `bundle-module.html`:** check that both builds define the element and play from plain markup.

Add `--screenshots <folder>` to also save screenshots of the viewer and the embed page.

You can also open `http://localhost:8080/test/browser.html` while `npm run serve` is running. Its title and result line say `PASS n checks` or list the failures.

The fixtures in `test/fixtures` were written by Sprite Studio's own exporter in its headless test harness:
- `.ctsa` files from three exports: an even-width image, an odd-width image and a power-of-two image;
- a `.json` file with what Sprite Studio's Java reader read from each;
- the exported pixels as raw RGBA, bottom row first;
- the same image as a PNG, written with Sprite Studio's stb PNG writer and flipped to top row first, as real exports are.

The tests check that this library reads each file the same way. They also check that every `sourceRect()` covers exactly the right pixels of the exported image.
