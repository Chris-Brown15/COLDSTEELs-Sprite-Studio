import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

import { readCTSA , writeCTSA , CTSAError , VERSION , SWAP_BY_TIME , SWAP_BY_UPDATES } from "../src/index.js";

const fixture = name => readFileSync(new URL(`./fixtures/${name}` , import.meta.url));
const expected = name => JSON.parse(readFileSync(new URL(`./fixtures/${name}.json` , import.meta.url) , "utf8"));

//the .ctsa and .json fixtures were written by Sprite Studio's exporter in its headless test harness, the .json holding what its Java
//reader read
for(const name of ["walk-plain-40" , "walk-plain-41" , "walk-pow2-40"]) {

	test(`reads ${name}.ctsa exactly as Sprite Studio does` , () => {

		const file = readCTSA(fixture(`${name}.ctsa`));
		const java = expected(name);

		assert.equal(file.version , 2);
		assert.equal(file.name , java.name);
		//the fixture holds Java's float printed in its shortest form, so compare at float precision
		for(const key of ["leftU" , "bottomV" , "topV" , "widthU"]) assert.equal(Math.fround(file[key]) , Math.fround(java[key]) , key);
		assert.equal(file.frames.length , java.frames.length);
		file.frames.forEach((frame , i) => {

			assert.equal(frame.time , java.frames[i].time);
			assert.equal(frame.updates , java.frames[i].updates);
			assert.equal(frame.swapType , java.frames[i].swapType);

		});

	});

}

test("reads a version 1 file in the machine's byte order" , () => {

	const file = readCTSA(fixture("old-v1-native.ctsa"));
	assert.equal(file.version , 1);
	assert.equal(file.name , "Old");
	assert.equal(file.leftU , 0.25);
	assert.equal(file.bottomV , 0.5);
	assert.equal(file.topV , 0.75);
	assert.equal(file.widthU , 0.125);
	assert.deepEqual(file.frames , [{ time: 100 , updates: 6 , swapType: SWAP_BY_UPDATES }]);

});

test("reads a big endian version 1 file when told to" , () => {

	//"Old" then the same values as the native fixture, big endian
	const view = new DataView(new ArrayBuffer(36));
	const bytes = new Uint8Array(view.buffer);
	bytes.set([3 , 0 , 79 , 0 , 108 , 0 , 100]);
	view.setInt32(7 , 1);
	[0.25 , 0.5 , 0.75 , 0.125 , 100].forEach((value , i) => view.setFloat32(11 + i * 4 , value));
	view.setInt32(31 , 6);
	view.setUint8(35 , 1);

	assert.throws(() => readCTSA(bytes) , CTSAError);
	const file = readCTSA(bytes , { v1LittleEndian: false });
	assert.equal(file.leftU , 0.25);
	assert.deepEqual(file.frames , [{ time: 100 , updates: 6 , swapType: 1 }]);

});

test("writes the same bytes Sprite Studio exports" , () => {

	const exported = fixture("walk-plain-40.ctsa");
	const rewritten = writeCTSA(readCTSA(exported));
	assert.deepEqual(Buffer.from(rewritten) , exported);

});

test("round trips names of every size prefix length" , () => {

	for(const length of [0 , 1 , 63 , 64 , 16383 , 16384 , 70000]) {

		const name = "é".repeat(length);
		const file = { name , leftU: 0 , bottomV: 0 , topV: 1 , widthU: 1 , frames: [{ time: 16 , updates: 2 , swapType: SWAP_BY_TIME }] };
		const read = readCTSA(writeCTSA(file));
		assert.equal(read.name , name , `length ${length}`);
		assert.deepEqual(read.frames , file.frames);

	}

});

test("size prefixes match FileOperations.writeSize" , () => {

	const prefix = length => Array.from(writeCTSA({ name: "a".repeat(length) , leftU: 0 , bottomV: 0 , topV: 0 , widthU: 0 , frames: [] }).slice(8 , 12));
	assert.deepEqual(prefix(4).slice(0 , 1) , [4]);
	//one extra byte: tag 01 in the top bits of a big endian short
	assert.deepEqual(prefix(64).slice(0 , 2) , [0x40 , 0x40]);
	//two extra bytes: tag 10
	assert.deepEqual(prefix(0x4000).slice(0 , 3) , [0x80 , 0x40 , 0x00]);

});

test("refuses newer versions and truncated files" , () => {

	const newer = writeCTSA({ name: "x" , leftU: 0 , bottomV: 0 , topV: 0 , widthU: 0 , frames: [] });
	new DataView(newer.buffer).setInt32(4 , VERSION + 1);
	assert.throws(() => readCTSA(newer) , /newer/);

	const exported = fixture("walk-plain-40.ctsa");
	assert.throws(() => readCTSA(exported.subarray(0 , exported.length - 1)) , /ends early/);

});

test("accepts ArrayBuffers and offset views" , () => {

	const exported = fixture("walk-plain-40.ctsa");
	const padded = new Uint8Array(exported.length + 10);
	padded.set(exported , 10);
	assert.equal(readCTSA(padded.subarray(10)).name , "Walk");
	assert.equal(readCTSA(padded.slice(10).buffer).name , "Walk");

});
