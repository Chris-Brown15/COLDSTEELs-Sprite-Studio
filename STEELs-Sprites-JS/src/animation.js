/**
 * Plays animations exported by COLDSTEEL's Sprite Studio.
 *
 * @module animation
 */

import { SWAP_BY_TIME , SWAP_BY_UPDATES } from "./ctsa.js";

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
export class CSAnimation {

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
