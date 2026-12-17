import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

import { readCTSA , CSAnimation , SWAP_BY_TIME , SWAP_BY_UPDATES } from "../src/index.js";

const fixture = name => readFileSync(new URL(`./fixtures/${name}` , import.meta.url));
const expected = name => JSON.parse(readFileSync(new URL(`./fixtures/${name}.json` , import.meta.url) , "utf8"));

function clock() {

	const time = { now: 0 };
	time.read = () => time.now;
	return time;

}

function animation(frames , time = clock()) {

	const file = { name: "Test" , leftU: 0.25 , bottomV: 0.5 , topV: 1 , widthU: 0.25 , frames };
	return new CSAnimation(file , 40 , 20 , { now: time.read });

}

//each fixture comes with the image Sprite Studio exported, as raw RGBA rows from the bottom up; frame i's pixel at (column , row from
//the bottom) is column * 40 + 10 + row in the red channel for frame 0 and the green channel for frame 1
for(const name of ["walk-plain-40" , "walk-plain-41" , "walk-pow2-40"]) {

	test(`source rectangles of ${name} hold the exported frames` , () => {

		const java = expected(name);
		const pixels = fixture(`${name}.rgba`);
		const walk = new CSAnimation(readCTSA(fixture(`${name}.ctsa`)) , java.imageWidth , java.imageHeight);

		assert.equal(walk.frameWidth , 5);
		assert.equal(walk.frameHeight , 3);

		for(let i = 0 ; i < 2 ; i++) {

			walk.goTo(i);
			const rect = walk.sourceRect();
			assert.deepEqual(rect , java.frameRects[i] , `frame ${i}`);

			for(let column = 0 ; column < 5 ; column++) for(let rowFromTop = 0 ; rowFromTop < 3 ; rowFromTop++) {

				const x = rect.x + column , yFromTop = rect.y + rowFromTop;
				const offset = ((java.imageHeight - 1 - yFromTop) * java.imageWidth + x) * 4;
				const rowFromBottom = 2 - rowFromTop;
				assert.equal(pixels[offset + i] , column * 40 + 10 + rowFromBottom , `frame ${i} (${column} , ${rowFromBottom})`);

			}

		}

	});

}

test("UVs step across side by side frames" , () => {

	const a = animation([{ time: 10 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 10 , updates: 0 , swapType: SWAP_BY_TIME }]);
	assert.deepEqual(a.frameUVs() , { leftU: 0.25 , rightU: 0.5 , bottomV: 0.5 , topV: 1 });
	a.goTo(1);
	assert.deepEqual(a.frameUVs() , { leftU: 0.5 , rightU: 0.75 , bottomV: 0.5 , topV: 1 });
	assert.deepEqual(a.sourceRect() , { x: 20 , y: 0 , width: 10 , height: 10 });

});

test("time frames last their time, starting from the first update" , () => {

	const time = clock();
	const a = animation([{ time: 100 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 50 , updates: 0 , swapType: SWAP_BY_TIME }] , time);

	time.now = 1000;
	assert.equal(a.update() , false , "the first update starts frame 0 instead of ending it");
	time.now = 1099;
	assert.equal(a.update() , false);
	time.now = 1100;
	assert.equal(a.update() , true);
	assert.equal(a.currentFrame , 1);
	time.now = 1150;
	a.update();
	assert.equal(a.currentFrame , 0 , "loops");

});

test("a slow update is caught up on, one frame per update" , () => {

	const time = clock();
	const a = animation([{ time: 100 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 100 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 100 , updates: 0 , swapType: SWAP_BY_TIME }] , time);
	a.update();
	time.now = 250;
	assert.equal(a.update() , true);
	assert.equal(a.currentFrame , 1 , "one frame per update");
	assert.equal(a.update() , true , "frame 1 was due to end at 200, so the next update at 250 ends it");
	assert.equal(a.currentFrame , 2);
	time.now = 299;
	assert.equal(a.update() , false);
	time.now = 300;
	a.update();
	assert.equal(a.currentFrame , 0 , "frame 2 began at 200, not 250");

});

test("a backlog longer than the animation is dropped" , () => {

	const time = clock();
	const a = animation([{ time: 100 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 100 , updates: 0 , swapType: SWAP_BY_TIME }] , time);
	a.update();
	time.now = 10000;
	a.update();
	assert.equal(a.currentFrame , 1);
	time.now = 10099;
	assert.equal(a.update() , false , "frame 1 began at 10000, not at 100");

});

test("zero length frames each show for one update" , () => {

	const a = animation([{ time: 0 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 0 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 0 , updates: 0 , swapType: SWAP_BY_TIME }]);
	const seen = [];
	for(let i = 0 ; i < 4 ; i++) { a.update(); seen.push(a.currentFrame); }
	assert.deepEqual(seen , [1 , 2 , 0 , 1]);

});

test("update frames last their number of updates" , () => {

	const a = animation([{ time: 0 , updates: 3 , swapType: SWAP_BY_UPDATES } , { time: 0 , updates: 1 , swapType: SWAP_BY_UPDATES }]);
	assert.deepEqual([a.update() , a.update() , a.update()] , [false , false , true]);
	assert.equal(a.currentFrame , 1);
	assert.equal(a.update() , true);
	assert.equal(a.currentFrame , 0);

});

test("onAdvanceFrame reports the new frame and can be removed" , () => {

	const a = animation([{ time: 0 , updates: 1 , swapType: SWAP_BY_UPDATES } , { time: 0 , updates: 1 , swapType: SWAP_BY_UPDATES }]);
	const seen = [];
	const remove = a.onAdvanceFrame((index , uvs) => seen.push([index , uvs.leftU]));
	a.update();
	remove();
	a.update();
	assert.deepEqual(seen , [[1 , 0.5]]);

});

test("draw passes the source rectangle to drawImage" , () => {

	const a = animation([{ time: 0 , updates: 1 , swapType: SWAP_BY_UPDATES } , { time: 0 , updates: 1 , swapType: SWAP_BY_UPDATES }]);
	a.goTo(1);
	const calls = [];
	a.draw({ drawImage: (...args) => calls.push(args) } , "image" , 3 , 4 , 40 , 40);
	assert.deepEqual(calls , [["image" , 20 , 0 , 10 , 10 , 3 , 4 , 40 , 40]]);

});

test("total time, reset, clone and empty animations" , () => {

	const time = clock();
	const a = animation([{ time: 100 , updates: 0 , swapType: SWAP_BY_TIME } , { time: 0 , updates: 6 , swapType: SWAP_BY_UPDATES }] , time);
	assert.equal(a.totalMilliseconds(10) , 160);

	a.goTo(1);
	const copy = a.clone();
	assert.equal(copy.currentFrame , 0 , "a clone starts at frame 0");
	a.reset();
	assert.equal(a.currentFrame , 0);
	assert.throws(() => a.goTo(2) , RangeError);

	const empty = new CSAnimation({ name: "Empty" , leftU: -1 , bottomV: -1 , topV: -1 , widthU: -1 , frames: [] } , 10 , 10);
	assert.equal(empty.update() , false);
	assert.equal(empty.sourceRect() , null);
	assert.equal(empty.current() , undefined);

});

function timed(times , options = {} , time = clock()) {

	const file = { name: "Timed" , leftU: 0 , bottomV: 0 , topV: 1 , widthU: 0.25 , frames: times.map(t => ({ time: t , updates: 0 , swapType: SWAP_BY_TIME })) };
	return new CSAnimation(file , 40 , 10 , { now: time.read , ...options });

}

test("speed scales frame times" , () => {

	const time = clock();
	const a = timed([100 , 100] , { speed: 2 } , time);
	a.update();
	time.now = 49;
	assert.equal(a.update() , false);
	time.now = 50;
	assert.equal(a.update() , true , "twice as fast");
	a.speed = 0;
	time.now = 500;
	assert.equal(a.update() , false , "speed 0 holds the frame");

});

test("fallbackFrameTime times frames of no length" , () => {

	const time = clock();
	const a = timed([0 , 0] , { fallbackFrameTime: 80 } , time);
	a.update();
	time.now = 79;
	assert.equal(a.update() , false);
	time.now = 80;
	assert.equal(a.update() , true);

	const updates = new CSAnimation({ name: "U" , leftU: 0 , bottomV: 0 , topV: 1 , widthU: 0.5 , frames: [{ time: 0 , updates: 0 , swapType: SWAP_BY_UPDATES } , { time: 0 , updates: 2 , swapType: SWAP_BY_UPDATES }] } , 20 , 10 , { now: time.read , fallbackFrameTime: 30 });
	time.now = 1000;
	updates.update();
	time.now = 1030;
	assert.equal(updates.update() , true , "a frame of 0 updates uses the fallback time too");
	assert.equal(updates.update() , false , "a frame with updates still counts them");
	assert.equal(updates.update() , true);

});

test("an animation that doesn't loop stops on its last frame and calls onEnd" , () => {

	const time = clock();
	const a = timed([10 , 10 , 10] , { loop: false } , time);
	let ends = 0;
	a.onEnd(() => ends++);
	a.update();
	for(const t of [10 , 20 , 30 , 40 , 50]) { time.now = t; a.update(); }
	assert.equal(a.currentFrame , 2);
	assert.equal(a.ended , true);
	assert.equal(ends , 1 , "onEnd runs once");
	assert.equal(a.update() , false);
	a.reset();
	assert.equal(a.ended , false);

});

test("pause keeps the time a frame had left" , () => {

	const time = clock();
	const a = timed([100 , 100] , {} , time);
	a.update();
	time.now = 60;
	a.pause();
	assert.equal(a.paused() , true);
	time.now = 5000;
	assert.equal(a.update() , false , "paused");
	a.resume();
	time.now = 5039;
	assert.equal(a.update() , false , "40 ms were left");
	time.now = 5040;
	assert.equal(a.update() , true);

	a.pause();
	a.goTo(0);
	time.now = 9000;
	a.resume();
	time.now = 9099;
	assert.equal(a.update() , false , "goTo while paused keeps the whole frame for later");
	time.now = 9100;
	assert.equal(a.update() , true);

});

test("clone keeps the options" , () => {

	const a = timed([10] , { speed: 3 , loop: false , fallbackFrameTime: 7 });
	const copy = a.clone();
	assert.deepEqual([copy.speed , copy.loop , copy.fallbackFrameTime] , [3 , false , 7]);

});

test("the bundles export the same things as the source" , async () => {

	const source = await import("../src/index.js");
	const bundle = await import("../dist/steels-sprites.js");
	assert.deepEqual(Object.keys(bundle).sort() , Object.keys(source).sort());
	const exported = readFileSync(new URL("../test/fixtures/walk-plain-40.ctsa" , import.meta.url));
	assert.deepEqual(bundle.readCTSA(exported) , source.readCTSA(exported));

});
