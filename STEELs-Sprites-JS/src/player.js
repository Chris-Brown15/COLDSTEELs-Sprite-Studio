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
export function prefersReducedMotion() {

	return typeof matchMedia === "function" && matchMedia("(prefers-reduced-motion: reduce)").matches;

}

/**
 * Draws an animation on a canvas and keeps it playing. The canvas is sized to one frame times a whole number scale and drawn without
 * smoothing, so pixel art stays sharp, including on high density screens.
 */
export class SpritePlayer {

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
