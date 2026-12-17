/**
 * Builds the single file versions of the library into dist/:
 *
 *   steels-sprites.js        an ES module: import { ... } from "./steels-sprites.js"
 *   steels-sprites.iife.js   a classic script: <script src="steels-sprites.iife.js"></script> makes window.STEELsSprites
 *
 * Both define the <steels-sprite> element when loaded in a browser. The source modules only import each other, so building is joining
 * them in dependency order without their imports.
 *
 * Usage: node tools/build.js
 */

import { mkdirSync , readFileSync , writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const root = fileURLToPath(new URL(".." , import.meta.url));
const { version } = JSON.parse(readFileSync(`${root}package.json` , "utf8"));

//dependencies first
const modules = ["ctsa.js" , "animation.js" , "player.js" , "element.js" , "index.js"];

const banner = `/* STEEL's Sprites JS ${version}: plays animations exported by COLDSTEEL's Sprite Studio. Built from src/ by tools/build.js. */\n`;

const exported = [];
const bodies = modules.map(name => {

	const source = readFileSync(`${root}src/${name}` , "utf8");
	const kept = source.split("\n").filter(line => {

		//imports between the modules, and index.js re-exporting what the other modules already export
		if(/^import\s.*\sfrom\s+"\.\/[\w-]+\.js";\s*$/.test(line)) return false;
		if(/^export\s*\{.*\}\s*from\s+"\.\/[\w-]+\.js";\s*$/.test(line)) return false;
		return true;

	});

	for(const line of kept) {

		const match = /^export\s+(?:async\s+)?(?:const|let|function|class)\s+([A-Za-z_$][\w$]*)/.exec(line);
		if(match) exported.push(match[1]);

	}

	return `// ---- src/${name}\n\n${kept.join("\n").trim()}\n`;

});

const unresolved = bodies.join("\n").match(/^import\s.*$/m);
if(unresolved) throw new Error(`The build can't join a module that imports from outside the library: ${unresolved[0]}`);

const moduleBuild = banner + "\n" + bodies.join("\n");

//the classic script keeps everything inside a function and returns the exports
const scriptBodies = bodies.map(body => body.replace(/^export\s+(?=(?:async\s+)?(?:const|let|function|class)\s)/gm , ""));
const scriptBuild = banner + `var STEELsSprites = (function() {\n\n"use strict";\n\n${scriptBodies.join("\n")}\nreturn Object.freeze({ ${exported.join(" , ")} });\n\n})();\n`;

mkdirSync(`${root}dist` , { recursive: true });
writeFileSync(`${root}dist/steels-sprites.js` , moduleBuild);
writeFileSync(`${root}dist/steels-sprites.iife.js` , scriptBuild);

console.log(`Built dist/steels-sprites.js and dist/steels-sprites.iife.js with ${exported.length} exports: ${exported.join(" , ")}`);
