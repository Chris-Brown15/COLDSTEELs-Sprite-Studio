/* STEEL's Sprites JS 2.0.0: plays animations exported by COLDSTEEL's Sprite Studio. Built from src/ by tools/build.js. */
var STEELsSprites = (function() {

"use strict";

// ---- src/ctsa.js

/**
 * Reading and writing COLDSTEEL's Sprite Studio animation files ({@code .ctsa}).
 *
 * Version 2 files, which Sprite Studio exports since 2026-10-22, are laid out as follows. Every multibyte value is big endian.
 *
 *   magic        4 bytes   the ASCII characters "CTSA"
 *   version      int32     2
 *   name         string    a list size prefix of 1 to 4 bytes, the top two bits of the first byte giving the number of bytes after it,
 *                          then that many UTF-16 code units, 2 bytes each
 *   frames       int32     number of frames
 *   leftU        float32   left edge of frame 0 as a fraction of the image's width
 *   bottomV      float32   bottom edge of frame 0 as a fraction of the image's height, measured from the image's bottom
 *   topV         float32   top edge of frame 0, measured the same way
 *   widthU       float32   width of one frame as a fraction of the image's width
 *   then, for each frame:
 *     time       float32   milliseconds the frame lasts when it swaps by time
 *     updates    int32     updates the frame lasts when it swaps by updates
 *     swapType   uint8     0 to swap by time, 1 to swap by updates
 *
 * Frames sit side by side, so frame i spans leftU + i * widthU to leftU + (i + 1) * widthU. Every UV is -1 for an animation with no frames.
 *
 * Version 1 files have no magic number or version. They start with the name, and everything after the name is in the byte order of the
 * machine that exported them, which is little endian on the machines Sprite Studio runs on.
 *
 * @module ctsa
 */

/** Frame swaps after its time in milliseconds has passed. */
const SWAP_BY_TIME = 0;

/** Frame swaps after it has been updated its number of updates. */
const SWAP_BY_UPDATES = 1;

/** The first four bytes of every version 2 file. */
const MAGIC = Object.freeze([0x43 , 0x54 , 0x53 , 0x41]);

/** The newest file version this library reads and the version it writes. */
const VERSION = 2;

/**
 * Contents of an animation file.
 *
 * @typedef {Object} CTSAFile
 * @property {number} version file version, 1 for files from before the magic number
 * @property {string} name name of the animation
 * @property {number} leftU left edge of frame 0 as a fraction of the image's width
 * @property {number} bottomV bottom edge of the frames as a fraction of the image's height, from the image's bottom
 * @property {number} topV top edge of the frames as a fraction of the image's height, from the image's bottom
 * @property {number} widthU width of one frame as a fraction of the image's width
 * @property {Array<{time: number , updates: number , swapType: number}>} frames timing of each frame
 */

/**
 * Error thrown for data that is not a readable animation file.
 */
class CTSAError extends Error {

	constructor(message) {

		super(message);
		this.name = "CTSAError";

	}

}

/**
 * Reads an animation file.
 *
 * @param {ArrayBuffer | ArrayBufferView} data contents of a .ctsa file
 * @param {{v1LittleEndian?: boolean}} [options] v1LittleEndian is the byte order assumed for version 1 files after the name, true by
 * 	default since Sprite Studio runs on little endian machines
 * @returns {CTSAFile} The file's contents.
 * @throws {CTSAError} if the data is cut short, or is from a version newer than this library reads.
 */
function readCTSA(data , options = {}) {

	const { v1LittleEndian = true } = options;
	const reader = new Reader(toBytes(data));

	let version = 1;
	if(reader.startsWith(MAGIC)) {

		reader.skip(MAGIC.length);
		version = reader.int32(false);
		if(version > VERSION) throw new CTSAError(`This file is version ${version}, newer than the version ${VERSION} this library reads.`);
		if(version < 2) throw new CTSAError(`Version ${version} is not valid after the magic number.`);

	}

	const name = reader.string();

	//version 1 wrote everything after the name in the exporting machine's byte order
	const littleEndian = version === 1 ? v1LittleEndian : false;

	const numberFrames = reader.int32(littleEndian);
	if(numberFrames < 0) throw new CTSAError(`Invalid number of frames ${numberFrames}. A version 1 file may be big endian; try v1LittleEndian: false.`);

	const leftU = reader.float32(littleEndian);
	const bottomV = reader.float32(littleEndian);
	const topV = reader.float32(littleEndian);
	const widthU = reader.float32(littleEndian);

	const frames = [];
	for(let i = 0 ; i < numberFrames ; i++) frames.push({

		time: reader.float32(littleEndian) ,
		updates: reader.int32(littleEndian) ,
		swapType: reader.uint8()

	});

	return { version , name , leftU , bottomV , topV , widthU , frames };

}

/**
 * Writes an animation file in the current version, the same bytes Sprite Studio exports.
 *
 * @param {Omit<CTSAFile , "version">} file the animation to write
 * @returns {Uint8Array} Contents of a .ctsa file.
 */
function writeCTSA(file) {

	const bytes = [];
	const scratch = new DataView(new ArrayBuffer(4));
	const int32 = value => { scratch.setInt32(0 , value , false); bytes.push(...new Uint8Array(scratch.buffer)); };
	const float32 = value => { scratch.setFloat32(0 , value , false); bytes.push(...new Uint8Array(scratch.buffer)); };

	bytes.push(...MAGIC);
	int32(VERSION);

	bytes.push(...sizePrefix(file.name.length));
	for(let i = 0 ; i < file.name.length ; i++) {

		const unit = file.name.charCodeAt(i);
		bytes.push(unit >> 8 , unit & 0xff);

	}

	int32(file.frames.length);
	float32(file.leftU);
	float32(file.bottomV);
	float32(file.topV);
	float32(file.widthU);

	for(const frame of file.frames) {

		float32(frame.time);
		int32(frame.updates);
		bytes.push(frame.swapType & 0xff);

	}

	return Uint8Array.from(bytes);

}

/**
 * Encodes a list size the way Sprite Studio's FileOperations.writeSize does: 1 to 4 big endian bytes whose top two bits give the number of
 * bytes after the first.
 */
function sizePrefix(size) {

	if(size < 0 || size > 0x3fffffff) throw new CTSAError(`${size} is too large a list size.`);

	const extraBytes = size <= 0x3f ? 0 : size <= 0x3fff ? 1 : size <= 0x3fffff ? 2 : 3;
	//>>> 0 keeps the tag in the top bit from making the value negative
	const composed = ((extraBytes << (6 + 8 * extraBytes)) | size) >>> 0;

	const prefix = [];
	for(let i = extraBytes ; i >= 0 ; i--) prefix.push((composed >>> (8 * i)) & 0xff);
	return prefix;

}

function toBytes(data) {

	if(data instanceof ArrayBuffer) return new Uint8Array(data);
	if(ArrayBuffer.isView(data)) return new Uint8Array(data.buffer , data.byteOffset , data.byteLength);
	throw new TypeError("Expected an ArrayBuffer, typed array or DataView.");

}

/**
 * Reads values from bytes in order, failing clearly when the data runs out.
 */
class Reader {

	constructor(bytes) {

		this.bytes = bytes;
		this.view = new DataView(bytes.buffer , bytes.byteOffset , bytes.byteLength);
		this.position = 0;

	}

	need(count) {

		if(this.position + count > this.bytes.length) throw new CTSAError(`The file ends early: needed ${count} more bytes at byte ${this.position}.`);

	}

	startsWith(expected) {

		return this.bytes.length >= expected.length && expected.every((value , i) => this.bytes[i] === value);

	}

	skip(count) {

		this.need(count);
		this.position += count;

	}

	uint8() {

		this.need(1);
		return this.bytes[this.position++];

	}

	int32(littleEndian) {

		this.need(4);
		const value = this.view.getInt32(this.position , littleEndian);
		this.position += 4;
		return value;

	}

	float32(littleEndian) {

		this.need(4);
		const value = this.view.getFloat32(this.position , littleEndian);
		this.position += 4;
		return value;

	}

	/**
	 * Reads a size prefixed string of big endian UTF-16 code units, as FileOperations.putString writes it.
	 */
	string() {

		const first = this.uint8();
		const extraBytes = first >> 6;
		let size = first & 0x3f;
		for(let i = 0 ; i < extraBytes ; i++) size = size * 256 + this.uint8();

		this.need(size * 2);
		let text = "";
		for(let i = 0 ; i < size ; i++) text += String.fromCharCode(this.view.getUint16(this.position + i * 2 , false));
		this.position += size * 2;
		return text;

	}

}

// ---- src/animation.js

/**
 * Plays animations exported by COLDSTEEL's Sprite Studio.
 *
 * @module animation
 */


const defaultNow = () => (globalThis.performance ? globalThis.performance.now() : Date.now());

/**
 * Options for playing an animation.
 *
 * @typedef {Object} AnimationOptions
 * @property {() => number} [now] returns the current time in milliseconds, performance.now() by default
 * @property {number} [speed] playback speed, 1 by default
 * @property {boolean} [loop] whether to start over after the last frame, true by default
 * @property {number} [fallbackFrameTime] milliseconds that frames of no length last, 0 by default
 */

/**
 * An animation whose frames are side by side in an image exported with it. Call {@link CSAnimation#update} once per frame of your game;
 * it moves to the next frame when the current one has lasted its time or its number of updates. Then draw the current frame with
 * {@link CSAnimation#draw}, or read its position with {@link CSAnimation#sourceRect} or {@link CSAnimation#frameUVs}.
 *
 * Each animation keeps its own playback position, so make one per sprite, or {@link CSAnimation#clone} a loaded one.
 */
class CSAnimation {

	/**
	 * Creates an animation from a read animation file.
	 *
	 * @param {import("./ctsa.js").CTSAFile} file the animation file
	 * @param {number} imageWidth width in pixels of the image exported with the file
	 * @param {number} imageHeight height in pixels of the image exported with the file
	 * @param {AnimationOptions} [options] playback options
	 */
	constructor(file , imageWidth , imageHeight , options = {}) {

		/** Name of the animation. */
		this.name = file.name;
		/** Left edge of frame 0 as a fraction of the image's width. */
		this.leftU = file.leftU;
		/** Bottom edge of every frame as a fraction of the image's height, measured from the image's bottom. */
		this.bottomV = file.bottomV;
		/** Top edge of every frame as a fraction of the image's height, measured from the image's bottom. */
		this.topV = file.topV;
		/** Width of one frame as a fraction of the image's width. */
		this.widthU = file.widthU;
		/** Timing of each frame. */
		this.frames = Object.freeze(file.frames.map(frame => Object.freeze({ ...frame })));

		/** Width of the exported image in pixels. */
		this.imageWidth = imageWidth;
		/** Height of the exported image in pixels. */
		this.imageHeight = imageHeight;
		//rounded rather than truncated, since a fraction times the size it came from can land just under a whole number
		/** Width of one frame in pixels. */
		this.frameWidth = this.frames.length === 0 ? 0 : Math.round(imageWidth * this.widthU);
		/** Height of one frame in pixels. */
		this.frameHeight = this.frames.length === 0 ? 0 : Math.round(imageHeight * (this.topV - this.bottomV));

		this.now = options.now ?? defaultNow;
		/** How fast the animation plays: 2 is twice as fast, 0.5 half as fast. 0 or less holds the current frame. */
		this.speed = options.speed ?? 1;
		/** Whether the animation starts over after its last frame. When false, it stops on its last frame and calls its onEnd callbacks. */
		this.loop = options.loop ?? true;
		/**
		 * Milliseconds that frames of no length last, 0 by default. Sprite Studio's default frame length is 0, so animations exported without
		 * custom frame times change frame every update unless this is set.
		 */
		this.fallbackFrameTime = options.fallbackFrameTime ?? 0;
		/** Whether the animation has stopped on its last frame, which only happens when it doesn't loop. */
		this.ended = false;

		this.currentFrame = 0;
		this.updates = 0;
		this.frameStart = null;
		this.pausedAt = null;
		this.listeners = [];
		this.endListeners = [];

	}

	/**
	 * Returns the timing of the current frame.
	 *
	 * @returns {{time: number , updates: number , swapType: number} | undefined} The current frame, or undefined for an animation with no
	 * 	frames.
	 */
	current() {

		return this.frames[this.currentFrame];

	}

	/**
	 * Goes back to frame 0. The first {@link CSAnimation#update} afterward starts timing it.
	 */
	reset() {

		this.currentFrame = 0;
		this.updates = 0;
		this.frameStart = null;
		this.ended = false;

	}

	/**
	 * Shows the given frame, starting its timing over.
	 *
	 * @param {number} index index of a frame
	 */
	goTo(index) {

		if(!Number.isInteger(index) || index < 0 || index >= this.frames.length) throw new RangeError(`${index} is not a frame index of ${this.name}.`);
		this.currentFrame = index;
		this.updates = 0;
		this.frameStart = this.now();
		this.ended = false;
		//a paused animation keeps the whole frame for when it resumes
		if(this.pausedAt !== null) this.pausedAt = this.frameStart;

	}

	/**
	 * Holds the current frame until {@link CSAnimation#resume}. Updates while paused do nothing.
	 */
	pause() {

		if(this.pausedAt === null) this.pausedAt = this.now();

	}

	/**
	 * Continues after {@link CSAnimation#pause}. The current frame keeps the time it had left, rather than counting the pause against it.
	 */
	resume() {

		if(this.pausedAt === null) return;
		if(this.frameStart !== null) this.frameStart += this.now() - this.pausedAt;
		this.pausedAt = null;

	}

	/**
	 * Returns whether the animation is paused.
	 *
	 * @returns {boolean} true between {@link CSAnimation#pause} and {@link CSAnimation#resume}.
	 */
	paused() {

		return this.pausedAt !== null;

	}

	/**
	 * Advances the animation by at most one frame, like Sprite Studio's own player, so every frame shows for at least one update, even one
	 * that lasts 0 milliseconds or 0 updates. Frames that swap by updates count one update per call. Frames that swap by time end once their
	 * time has passed since they began, and the next frame begins when this one was due to end, not when the update happened. After a slow
	 * update the following frames end sooner, catching up to the animation's pace instead of falling behind it. A backlog longer than the
	 * whole animation, from a paused game or a hidden browser tab, is dropped rather than fast forwarded.
	 *
	 * @returns {boolean} true if the current frame changed.
	 */
	update() {

		if(this.frames.length === 0 || this.ended || this.pausedAt !== null || !(this.speed > 0)) return false;

		const now = this.now();
		//the first update starts timing rather than ending a frame that was never shown
		if(this.frameStart === null) this.frameStart = now;

		const frame = this.current();
		const duration = this.frameDuration(frame);

		if(duration === null) {

			this.updates += this.speed;
			if(this.updates < frame.updates) return false;
			return this.finishFrame(now);

		}

		if(now - this.frameStart < duration) return false;
		const due = this.frameStart + duration;
		return this.finishFrame(now - due > this.playthroughMilliseconds() ? now : due);

	}

	/**
	 * Returns how many milliseconds a frame lasts at the current speed, or null if it lasts a number of updates.
	 */
	frameDuration(frame) {

		if(frame.swapType === SWAP_BY_UPDATES && frame.updates > 0) return null;
		const time = frame.swapType === SWAP_BY_TIME && frame.time > 0 ? frame.time : this.fallbackFrameTime;
		return time / this.speed;

	}

	playthroughMilliseconds() {

		return this.frames.reduce((total , frame) => total + (this.frameDuration(frame) ?? frame.updates * 1000 / 60 / this.speed) , 0);

	}

	/**
	 * Moves past the current frame, or ends the animation on its last frame when it doesn't loop.
	 */
	finishFrame(nextFrameStart) {

		if(!this.loop && this.currentFrame === this.frames.length - 1) {

			this.ended = true;
			for(const listener of this.endListeners) listener();
			return false;

		}

		this.currentFrame = (this.currentFrame + 1) % this.frames.length;
		this.updates = 0;
		this.frameStart = nextFrameStart;
		this.notify();
		return true;

	}

	notify() {

		const uvs = this.frameUVs();
		for(const listener of this.listeners) listener(this.currentFrame , uvs);

	}

	/**
	 * Calls back whenever {@link CSAnimation#update} changes the current frame.
	 *
	 * @param {(frameIndex: number , uvs: {leftU: number , rightU: number , bottomV: number , topV: number}) => void} callback code to run
	 * @returns {() => void} A function that removes the callback.
	 */
	onAdvanceFrame(callback) {

		this.listeners.push(callback);
		return () => { this.listeners = this.listeners.filter(x => x !== callback); };

	}

	/**
	 * Calls back when an animation that doesn't loop finishes its last frame.
	 *
	 * @param {() => void} callback code to run
	 * @returns {() => void} A function that removes the callback.
	 */
	onEnd(callback) {

		this.endListeners.push(callback);
		return () => { this.endListeners = this.endListeners.filter(x => x !== callback); };

	}

	/**
	 * Returns the current frame's texture coordinates, with V measured from the image's bottom as in OpenGL and WebGL with flipped textures.
	 *
	 * @returns {{leftU: number , rightU: number , bottomV: number , topV: number}} UVs of the current frame.
	 */
	frameUVs() {

		const leftU = this.leftU + this.currentFrame * this.widthU;
		return { leftU , rightU: leftU + this.widthU , bottomV: this.bottomV , topV: this.topV };

	}

	/**
	 * Returns the current frame's rectangle in image pixels with y measured from the image's top, which is what canvas drawImage and most
	 * image APIs expect.
	 *
	 * @returns {{x: number , y: number , width: number , height: number} | null} The rectangle, or null for an animation with no frames.
	 */
	sourceRect() {

		if(this.frames.length === 0) return null;
		return {

			x: Math.round((this.leftU + this.currentFrame * this.widthU) * this.imageWidth) ,
			y: Math.round((1 - this.topV) * this.imageHeight) ,
			width: this.frameWidth ,
			height: this.frameHeight

		};

	}

	/**
	 * Draws the current frame on a canvas.
	 *
	 * @param {CanvasRenderingContext2D} context a 2D canvas context; set imageSmoothingEnabled to false on it to keep pixel art sharp
	 * @param {CanvasImageSource} image the image exported with the animation
	 * @param {number} x left of the drawn frame on the canvas
	 * @param {number} y top of the drawn frame on the canvas
	 * @param {number} [width] drawn width, the frame's width by default
	 * @param {number} [height] drawn height, the frame's height by default
	 */
	draw(context , image , x , y , width = this.frameWidth , height = this.frameHeight) {

		const source = this.sourceRect();
		if(source === null) return;
		context.drawImage(image , source.x , source.y , source.width , source.height , x , y , width , height);

	}

	/**
	 * Returns how long one full playthrough lasts.
	 *
	 * @param {number} [millisecondsPerUpdate] how long one update lasts for frames that swap by updates, 60 updates a second by default
	 * @returns {number} Length of the animation in milliseconds.
	 */
	totalMilliseconds(millisecondsPerUpdate = 1000 / 60) {

		return this.frames.reduce((total , frame) => total + (frame.swapType === SWAP_BY_TIME ? frame.time : frame.updates * millisecondsPerUpdate) , 0);

	}

	/**
	 * Returns a new animation with the same frames, image size, clock and options, starting at frame 0.
	 *
	 * @returns {CSAnimation} The copy.
	 */
	clone() {

		const { now , speed , loop , fallbackFrameTime } = this;
		return new CSAnimation(this , this.imageWidth , this.imageHeight , { now , speed , loop , fallbackFrameTime });

	}

	toString() {

		return `CSAnimation ${this.name} with ${this.frames.length} frames`;

	}

}

// ---- src/player.js

/**
 * Plays an animation on a canvas in a browser.
 *
 * @module player
 */

//every playing player updates from one requestAnimationFrame loop, which only runs while something is playing
const playing = new Set();
let looping = false;

function tick() {

	for(const player of playing) player.tick();
	looping = playing.size > 0;
	if(looping) requestAnimationFrame(tick);

}

function startLoop() {

	if(looping) return;
	looping = true;
	requestAnimationFrame(tick);

}

/**
 * Returns whether the visitor asked their system for less motion.
 *
 * @returns {boolean} true if prefers-reduced-motion is set to reduce.
 */
function prefersReducedMotion() {

	return typeof matchMedia === "function" && matchMedia("(prefers-reduced-motion: reduce)").matches;

}

/**
 * Draws an animation on a canvas and keeps it playing. The canvas is sized to one frame times a whole number scale and drawn without
 * smoothing, so pixel art stays sharp, including on high density screens.
 */
class SpritePlayer {

	/**
	 * Creates a player.
	 *
	 * @param {HTMLCanvasElement} canvas the canvas to draw on; the player sets its size
	 * @param {import("./animation.js").CSAnimation} animation the animation to play
	 * @param {CanvasImageSource} image the image exported with the animation
	 * @param {{scale?: number , autoplay?: boolean}} [options] scale is how many screen pixels each image pixel covers, 1 by default;
	 * 	autoplay starts playing right away, true by default unless the visitor prefers reduced motion
	 */
	constructor(canvas , animation , image , options = {}) {

		this.canvas = canvas;
		this.context = canvas.getContext("2d");
		this.animation = animation;
		this.image = image;
		this.scaleValue = 1;
		this.playingValue = false;

		canvas.style.imageRendering = "pixelated";
		this.scale = options.scale ?? 1;

		//a visitor who prefers less motion sees the first frame until something calls play
		if(options.autoplay ?? !prefersReducedMotion()) this.play();
		else this.render();

	}

	/**
	 * How many screen pixels each pixel of the image covers. Values are rounded to whole numbers of at least 1.
	 *
	 * @type {number}
	 */
	get scale() {

		return this.scaleValue;

	}

	set scale(value) {

		this.scaleValue = Math.max(1 , Math.round(Number(value) || 1));
		this.resize();

	}

	/**
	 * Sizes the canvas for the animation, the scale and the screen's pixel density, then draws.
	 */
	resize() {

		const ratio = globalThis.devicePixelRatio || 1;
		const width = this.animation.frameWidth * this.scaleValue , height = this.animation.frameHeight * this.scaleValue;
		this.canvas.style.width = `${width}px`;
		this.canvas.style.height = `${height}px`;
		this.canvas.width = Math.round(width * ratio);
		this.canvas.height = Math.round(height * ratio);
		this.render();

	}

	/**
	 * Whether the animation is playing.
	 *
	 * @type {boolean}
	 */
	get playing() {

		return this.playingValue;

	}

	/**
	 * Plays the animation, from the start if it had ended.
	 */
	play() {

		if(this.animation.ended) this.animation.reset();
		this.animation.resume();
		this.playingValue = true;
		playing.add(this);
		startLoop();

	}

	/**
	 * Holds the current frame. Playing again continues the frame with the time it had left.
	 */
	pause() {

		this.animation.pause();
		this.playingValue = false;
		playing.delete(this);

	}

	/**
	 * Updates the animation and draws it if its frame changed. The shared loop calls this every animation frame while playing.
	 */
	tick() {

		if(this.animation.update()) this.render();
		if(this.animation.ended) {

			this.playingValue = false;
			playing.delete(this);

		}

	}

	/**
	 * Draws the current frame.
	 */
	render() {

		const { canvas , context } = this;
		context.imageSmoothingEnabled = false;
		context.clearRect(0 , 0 , canvas.width , canvas.height);
		this.animation.draw(context , this.image , 0 , 0 , canvas.width , canvas.height);

	}

	/**
	 * Stops the player for good, removing it from the shared loop.
	 */
	destroy() {

		this.pause();

	}

}

// ---- src/element.js

/**
 * The {@code <steels-sprite>} element, which plays an animation on a web page with no code:
 *
 *   <steels-sprite src="export/Walk.ctsa" image="export/MyProject.png" scale="4"></steels-sprite>
 *
 * It is defined when this module loads in a browser.
 *
 * @module element
 */


//one download per URL, however many elements use it; an export's animations all share one image
const imageCache = new Map();
const fileCache = new Map();

/**
 * Loads an image once per URL, sharing it between every caller. A failed load is forgotten so it can be tried again.
 *
 * @param {string | URL} url location of the image
 * @returns {Promise<HTMLImageElement>} The decoded image.
 */
function loadSharedImage(url) {

	const key = new URL(url , document.baseURI).href;
	if(!imageCache.has(key)) {

		const image = new Image();
		image.src = key;
		const loading = image.decode().then(() => image);
		loading.catch(() => imageCache.delete(key));
		imageCache.set(key , loading);

	}

	return imageCache.get(key);

}

/**
 * Fetches and reads an animation file once per URL, sharing it between every caller. A failed load is forgotten so it can be tried again.
 *
 * @param {string | URL} url location of the .ctsa file
 * @returns {Promise<import("./ctsa.js").CTSAFile>} The file's contents.
 */
function loadSharedCTSA(url) {

	const key = new URL(url , document.baseURI).href;
	if(!fileCache.has(key)) {

		const loading = fetch(key).then(response => {

			if(!response.ok) throw new Error(`Could not load ${key}: ${response.status} ${response.statusText}`);
			return response.arrayBuffer();

		}).then(data => readCTSA(data));

		loading.catch(() => fileCache.delete(key));
		fileCache.set(key , loading);

	}

	return fileCache.get(key);

}

/**
 * Defines the sprite element under the given tag name, unless something is already defined there. This module calls it with
 * {@code steels-sprite} when it loads in a browser.
 *
 * Attributes:
 *   src                  the .ctsa file
 *   image                the image exported with it
 *   scale                screen pixels per image pixel, 1 by default
 *   speed                playback speed, 1 by default
 *   loop                 "false" plays once and stops on the last frame
 *   autoplay             "false" waits for play(); it also waits when the visitor prefers reduced motion
 *   fallback-frame-time  milliseconds that frames of no length last; Sprite Studio's default frame length is 0
 *
 * Events: load and error when the files load or fail, frame (detail.index) when the frame changes, end when a non looping animation
 * finishes.
 *
 * Properties and methods: play() , pause() , goTo(index) , playing , animation , player.
 *
 * @param {string} [tagName] the element's tag name
 * @returns {CustomElementConstructor | undefined} The element's class, or undefined outside a browser.
 */
function defineSpriteElement(tagName = "steels-sprite") {

	if(typeof customElements === "undefined" || typeof HTMLElement === "undefined") return undefined;
	if(customElements.get(tagName)) return customElements.get(tagName);

	class SteelsSpriteElement extends HTMLElement {

		static get observedAttributes() {

			return ["src" , "image" , "scale" , "speed" , "loop" , "fallback-frame-time"];

		}

		constructor() {

			super();
			const shadow = this.attachShadow({ mode: "open" });
			shadow.innerHTML = "<style>:host { display: inline-block; line-height: 0; } canvas { display: block; }</style><canvas part=\"canvas\"></canvas>";
			this.canvas = shadow.querySelector("canvas");
			/** The player, once the files have loaded. */
			this.player = null;
			/** The animation, once the files have loaded. */
			this.animation = null;
			this.loadNumber = 0;
			//until the observer first reports, a sprite counts as out of view, so one far down the page doesn't start early
			this.visible = typeof IntersectionObserver !== "function";
			this.wantsToPlay = false;

		}

		connectedCallback() {

			//sprites scrolled out of view stop updating, and continue where they were when they come back
			if(typeof IntersectionObserver === "function" && !this.observer) {

				this.observer = new IntersectionObserver(entries => {

					this.visible = entries[entries.length - 1].isIntersecting;
					this.applyPlaying();

				});

				this.observer.observe(this);

			}

			if(!this.player) this.load();
			else this.applyPlaying();

		}

		disconnectedCallback() {

			this.observer?.disconnect();
			this.observer = null;
			this.player?.pause();

		}

		attributeChangedCallback(name , oldValue , newValue) {

			if(oldValue === newValue || !this.isConnected) return;

			if(name === "src" || name === "image") this.load();
			else if(this.animation) this.applyOptions();

		}

		/**
		 * Loads the files named by src and image, replacing the current animation.
		 */
		async load() {

			const src = this.getAttribute("src") , image = this.getAttribute("image");
			if(!src || !image) return;

			//a later load replaces an earlier one that finishes after it
			const number = ++this.loadNumber;

			try {

				const [file , sheet] = await Promise.all([loadSharedCTSA(src) , loadSharedImage(image)]);
				if(number !== this.loadNumber) return;

				this.player?.destroy();
				this.animation = new CSAnimation(file , sheet.naturalWidth , sheet.naturalHeight);
				this.animation.onAdvanceFrame(index => this.dispatchEvent(new CustomEvent("frame" , { detail: { index } })));
				this.animation.onEnd(() => {

					//finished until play() is called again, even if the sprite scrolls out of view and back
					this.wantsToPlay = false;
					this.dispatchEvent(new Event("end"));

				});
				this.applyOptions(false);

				this.wantsToPlay = this.getAttribute("autoplay") !== "false" && !prefersReducedMotion();
				this.player = new SpritePlayer(this.canvas , this.animation , sheet , { scale: this.getAttribute("scale") ?? 1 , autoplay: false });
				this.applyPlaying();
				this.dispatchEvent(new Event("load"));

			} catch(error) {

				if(number !== this.loadNumber) return;
				this.dispatchEvent(new CustomEvent("error" , { detail: { error } }));

			}

		}

		applyOptions(resize = true) {

			const number = (name , fallback) => {

				const value = Number(this.getAttribute(name));
				return this.hasAttribute(name) && Number.isFinite(value) ? value : fallback;

			};

			this.animation.speed = number("speed" , 1);
			this.animation.loop = this.getAttribute("loop") !== "false";
			this.animation.fallbackFrameTime = number("fallback-frame-time" , 0);
			if(resize && this.player) this.player.scale = number("scale" , 1);

		}

		applyPlaying() {

			if(!this.player) return;
			if(this.wantsToPlay && !this.animation.ended && this.visible && this.isConnected) {

				if(!this.player.playing) this.player.play();

			} else if(this.player.playing) this.player.pause();

		}

		/** Plays the animation, from the start if it had ended. */
		play() {

			this.wantsToPlay = true;
			if(this.animation?.ended) this.animation.reset();
			this.applyPlaying();

		}

		/** Holds the current frame. */
		pause() {

			this.wantsToPlay = false;
			this.applyPlaying();

		}

		/**
		 * Shows a frame.
		 *
		 * @param {number} index index of a frame
		 */
		goTo(index) {

			if(!this.animation) return;
			this.animation.goTo(index);
			if(!this.player.playing) this.animation.pause();
			this.player.render();

		}

		/** Whether the animation is playing, or would be if it were on screen. */
		get playing() {

			return this.wantsToPlay && !this.animation?.ended;

		}

	}

	customElements.define(tagName , SteelsSpriteElement);
	return SteelsSpriteElement;

}

defineSpriteElement();

// ---- src/index.js

/**
 * STEEL's Sprites JS: plays animations exported by COLDSTEEL's Sprite Studio.
 *
 * @module steels-sprites
 */



/**
 * Fetches an animation file and makes an animation for the image exported with it.
 *
 * @param {string | URL} url location of the .ctsa file
 * @param {{width: number , height: number}} image the exported image, or anything with its width and height, such as an HTMLImageElement
 * 	or ImageBitmap that has loaded
 * @param {import("./animation.js").AnimationOptions & {v1LittleEndian?: boolean}} [options] passed on to readCTSA and the CSAnimation
 * 	constructor
 * @returns {Promise<CSAnimation>} The animation.
 */
async function loadAnimation(url , image , options = {}) {

	const response = await fetch(url);
	if(!response.ok) throw new Error(`Could not load ${url}: ${response.status} ${response.statusText}`);
	const file = readCTSA(await response.arrayBuffer() , options);
	return new CSAnimation(file , image.width , image.height , options);

}

/**
 * Loads an image in a browser.
 *
 * @param {string | URL} url location of the image
 * @returns {Promise<HTMLImageElement>} The image, once loaded.
 */
function loadImage(url) {

	return new Promise((resolve , reject) => {

		const image = new Image();
		image.onload = () => resolve(image);
		image.onerror = () => reject(new Error(`Could not load ${url}`));
		image.src = String(url);

	});

}

return Object.freeze({ SWAP_BY_TIME , SWAP_BY_UPDATES , MAGIC , VERSION , CTSAError , readCTSA , writeCTSA , CSAnimation , prefersReducedMotion , SpritePlayer , loadSharedImage , loadSharedCTSA , defineSpriteElement , loadAnimation , loadImage });

})();
