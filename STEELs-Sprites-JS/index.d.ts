// Type definitions for STEEL's Sprites JS. They describe src/index.js and both builds in dist/.

/** A frame swaps after its time in milliseconds has passed. */
export const SWAP_BY_TIME: 0;
/** A frame swaps after it has been updated its number of updates. */
export const SWAP_BY_UPDATES: 1;
/** The first four bytes of every version 2 file, the ASCII characters "CTSA". */
export const MAGIC: readonly number[];
/** The newest file version this library reads and the version it writes. */
export const VERSION: 2;

/** Timing of one frame. */
export interface CTSAFrame {
	/** Milliseconds the frame lasts when it swaps by time. */
	time: number;
	/** Updates the frame lasts when it swaps by updates. */
	updates: number;
	/** SWAP_BY_TIME or SWAP_BY_UPDATES. */
	swapType: number;
}

/** Contents of a .ctsa file. */
export interface CTSAFile {
	/** File version, 1 for files from before the magic number. */
	version: number;
	name: string;
	/** Left edge of frame 0 as a fraction of the image's width. */
	leftU: number;
	/** Bottom edge of the frames as a fraction of the image's height, measured from the image's bottom. */
	bottomV: number;
	/** Top edge of the frames as a fraction of the image's height, measured from the image's bottom. */
	topV: number;
	/** Width of one frame as a fraction of the image's width. */
	widthU: number;
	frames: CTSAFrame[];
}

/** Thrown for data that is not a readable animation file. */
export class CTSAError extends Error {}

/** Reads a .ctsa file. v1LittleEndian is the byte order assumed for version 1 files, true by default. */
export function readCTSA(data: ArrayBuffer | ArrayBufferView , options?: { v1LittleEndian?: boolean }): CTSAFile;

/** Writes a version 2 .ctsa file, the same bytes Sprite Studio exports. */
export function writeCTSA(file: Omit<CTSAFile , "version">): Uint8Array;

export interface FrameUVs {
	leftU: number;
	rightU: number;
	/** Measured from the image's bottom, as in OpenGL and WebGL. */
	bottomV: number;
	topV: number;
}

export interface FrameRect {
	x: number;
	/** Measured from the image's top, as canvas and most image APIs expect. */
	y: number;
	width: number;
	height: number;
}

export interface AnimationOptions {
	/** Returns the current time in milliseconds, performance.now() by default. */
	now?: () => number;
	/** Playback speed, 1 by default. 0 or less holds the current frame. */
	speed?: number;
	/** Whether to start over after the last frame, true by default. */
	loop?: boolean;
	/** Milliseconds that frames of no length last, 0 by default. Sprite Studio's default frame length is 0. */
	fallbackFrameTime?: number;
}

/** An animation whose frames are side by side in the image exported with it. */
export class CSAnimation {
	constructor(file: Omit<CTSAFile , "version"> , imageWidth: number , imageHeight: number , options?: AnimationOptions);
	readonly name: string;
	readonly leftU: number;
	readonly bottomV: number;
	readonly topV: number;
	readonly widthU: number;
	readonly frames: readonly Readonly<CTSAFrame>[];
	readonly imageWidth: number;
	readonly imageHeight: number;
	/** Width of one frame in pixels. */
	readonly frameWidth: number;
	/** Height of one frame in pixels. */
	readonly frameHeight: number;
	/** Index of the current frame. */
	readonly currentFrame: number;
	/** Whether a non looping animation has stopped on its last frame. */
	readonly ended: boolean;
	speed: number;
	loop: boolean;
	fallbackFrameTime: number;
	/** The current frame, or undefined for an animation with no frames. */
	current(): Readonly<CTSAFrame> | undefined;
	/** Advances at most one frame. Returns true if the frame changed. */
	update(): boolean;
	reset(): void;
	goTo(index: number): void;
	pause(): void;
	resume(): void;
	paused(): boolean;
	/** Returns a function that removes the callback. */
	onAdvanceFrame(callback: (frameIndex: number , uvs: FrameUVs) => void): () => void;
	/** Returns a function that removes the callback. */
	onEnd(callback: () => void): () => void;
	frameUVs(): FrameUVs;
	sourceRect(): FrameRect | null;
	draw(context: CanvasRenderingContext2D , image: CanvasImageSource , x: number , y: number , width?: number , height?: number): void;
	totalMilliseconds(millisecondsPerUpdate?: number): number;
	clone(): CSAnimation;
}

/** Returns whether the visitor asked their system for less motion. */
export function prefersReducedMotion(): boolean;

/** Draws an animation on a canvas and keeps it playing, sharing one requestAnimationFrame loop with every other player. */
export class SpritePlayer {
	constructor(canvas: HTMLCanvasElement , animation: CSAnimation , image: CanvasImageSource , options?: { scale?: number , autoplay?: boolean });
	readonly canvas: HTMLCanvasElement;
	readonly animation: CSAnimation;
	readonly image: CanvasImageSource;
	/** Screen pixels per image pixel, a whole number of at least 1. */
	scale: number;
	readonly playing: boolean;
	play(): void;
	pause(): void;
	render(): void;
	resize(): void;
	destroy(): void;
}

/** The <steels-sprite> element. */
export interface SteelsSpriteElement extends HTMLElement {
	/** The animation, once the files have loaded. */
	readonly animation: CSAnimation | null;
	/** The player, once the files have loaded. */
	readonly player: SpritePlayer | null;
	/** Whether the animation is playing, or would be if it were on screen. */
	readonly playing: boolean;
	play(): void;
	pause(): void;
	goTo(index: number): void;
	load(): Promise<void>;
	addEventListener(type: "frame" , listener: (event: CustomEvent<{ index: number }>) => void , options?: boolean | AddEventListenerOptions): void;
	addEventListener(type: "error" , listener: (event: CustomEvent<{ error: unknown }>) => void , options?: boolean | AddEventListenerOptions): void;
	addEventListener(type: "load" | "end" , listener: (event: Event) => void , options?: boolean | AddEventListenerOptions): void;
	addEventListener(type: string , listener: EventListenerOrEventListenerObject , options?: boolean | AddEventListenerOptions): void;
}

/** Defines the sprite element under a tag name; loading the library already defines steels-sprite in a browser. */
export function defineSpriteElement(tagName?: string): CustomElementConstructor | undefined;

/** Loads an image once per URL, shared between every caller. */
export function loadSharedImage(url: string | URL): Promise<HTMLImageElement>;
/** Fetches and reads a .ctsa file once per URL, shared between every caller. */
export function loadSharedCTSA(url: string | URL): Promise<CTSAFile>;

/** Fetches a .ctsa file and makes an animation for the image exported with it. */
export function loadAnimation(url: string | URL , image: { width: number , height: number } , options?: AnimationOptions & { v1LittleEndian?: boolean }): Promise<CSAnimation>;
/** Loads an image in a browser. */
export function loadImage(url: string | URL): Promise<HTMLImageElement>;

declare global {
	interface HTMLElementTagNameMap {
		"steels-sprite": SteelsSpriteElement;
	}
}
