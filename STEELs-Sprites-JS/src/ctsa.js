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
export const SWAP_BY_TIME = 0;

/** Frame swaps after it has been updated its number of updates. */
export const SWAP_BY_UPDATES = 1;

/** The first four bytes of every version 2 file. */
export const MAGIC = Object.freeze([0x43 , 0x54 , 0x53 , 0x41]);

/** The newest file version this library reads and the version it writes. */
export const VERSION = 2;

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
export class CTSAError extends Error {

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
export function readCTSA(data , options = {}) {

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
export function writeCTSA(file) {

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
