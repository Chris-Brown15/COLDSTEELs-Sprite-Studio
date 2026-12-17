/**
 * STEEL's Sprites JS: plays animations exported by COLDSTEEL's Sprite Studio.
 *
 * @module steels-sprites
 */

import { readCTSA } from "./ctsa.js";
import { CSAnimation } from "./animation.js";

export { readCTSA , writeCTSA , CTSAError , MAGIC , VERSION , SWAP_BY_TIME , SWAP_BY_UPDATES } from "./ctsa.js";
export { CSAnimation } from "./animation.js";
export { SpritePlayer , prefersReducedMotion } from "./player.js";
export { defineSpriteElement , loadSharedImage , loadSharedCTSA } from "./element.js";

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
export async function loadAnimation(url , image , options = {}) {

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
export function loadImage(url) {

	return new Promise((resolve , reject) => {

		const image = new Image();
		image.onload = () => resolve(image);
		image.onerror = () => reject(new Error(`Could not load ${url}`));
		image.src = String(url);

	});

}
