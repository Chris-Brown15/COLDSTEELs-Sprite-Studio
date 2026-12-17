/**
 * The {@code <steels-sprite>} element, which plays an animation on a web page with no code:
 *
 *   <steels-sprite src="export/Walk.ctsa" image="export/MyProject.png" scale="4"></steels-sprite>
 *
 * It is defined when this module loads in a browser.
 *
 * @module element
 */

import { readCTSA } from "./ctsa.js";
import { CSAnimation } from "./animation.js";
import { SpritePlayer , prefersReducedMotion } from "./player.js";

//one download per URL, however many elements use it; an export's animations all share one image
const imageCache = new Map();
const fileCache = new Map();

/**
 * Loads an image once per URL, sharing it between every caller. A failed load is forgotten so it can be tried again.
 *
 * @param {string | URL} url location of the image
 * @returns {Promise<HTMLImageElement>} The decoded image.
 */
export function loadSharedImage(url) {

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
export function loadSharedCTSA(url) {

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
export function defineSpriteElement(tagName = "steels-sprite") {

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
