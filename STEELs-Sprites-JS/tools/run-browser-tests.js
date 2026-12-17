/**
 * Runs the test pages in headless Chrome or Edge and reports their results, letting each page run in real time so animations play.
 * Optionally takes screenshots of the example while it plays.
 *
 * Usage: node tools/run-browser-tests.js [--screenshots <folder>]
 * Set CHROME to the browser's path if it isn't in a usual place. Needs Node 22 or later, which has WebSocket built in.
 */

import { spawn } from "node:child_process";
import { existsSync , mkdtempSync , rmSync , writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createServer } from "node:net";
import { fileURLToPath } from "node:url";

const candidates = [
	process.env.CHROME ,
	"C:/Program Files/Google/Chrome/Application/chrome.exe" ,
	"C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe" ,
	"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" ,
	"/usr/bin/google-chrome" ,
	"/usr/bin/chromium"
].filter(Boolean);

const browserPath = candidates.find(path => existsSync(path));
if(!browserPath) {

	console.error("No Chrome or Edge found. Set CHROME to its path.");
	process.exit(2);

}

const screenshotIndex = process.argv.indexOf("--screenshots");
const screenshotFolder = screenshotIndex === -1 ? null : process.argv[screenshotIndex + 1];

const freePort = () => new Promise(resolve => {

	const server = createServer().listen(0 , "127.0.0.1" , () => { const { port } = server.address(); server.close(() => resolve(port)); });

});

const sleep = milliseconds => new Promise(resolve => setTimeout(resolve , milliseconds));

const httpPort = await freePort();
const debugPort = await freePort();

//the static server from tools/serve.js
const server = spawn(process.execPath , [fileURLToPath(new URL("./serve.js" , import.meta.url)) , String(httpPort)] , { stdio: "ignore" });
const profile = mkdtempSync(join(tmpdir() , "steels-sprites-"));
const browser = spawn(browserPath , [
	"--headless=new" ,
	"--no-first-run" ,
	"--no-default-browser-check" ,
	`--user-data-dir=${profile}` ,
	`--remote-debugging-port=${debugPort}` ,
	"--window-size=800,900" ,
	"about:blank"
] , { stdio: "ignore" });

let exitCode = 1;

try {

	//waits for the browser's debugging endpoint
	let target = null;
	for(let i = 0 ; i < 100 && !target ; i++) {

		try { target = (await (await fetch(`http://127.0.0.1:${debugPort}/json/list`)).json()).find(x => x.type === "page"); }
		catch { await sleep(100); }

	}

	if(!target) throw new Error("The browser didn't start.");

	const socket = new WebSocket(target.webSocketDebuggerUrl);
	await new Promise((resolve , reject) => { socket.onopen = resolve; socket.onerror = reject; });

	let nextId = 1;
	const pending = new Map();
	socket.onmessage = event => {

		const message = JSON.parse(event.data);
		if(message.id && pending.has(message.id)) {

			pending.get(message.id)(message);
			pending.delete(message.id);

		}

	};

	const send = (method , params = {}) => new Promise(resolve => {

		const id = nextId++;
		pending.set(id , resolve);
		socket.send(JSON.stringify({ id , method , params }));

	});

	const evaluate = async expression => (await send("Runtime.evaluate" , { expression , returnByValue: true })).result?.result?.value;

	//each test page sets its title to PASS or FAIL when it's done
	const pages = [
		{ path: "test/browser.html" } ,
		{ path: "test/element.html" } ,
		{ path: "test/element.html?reduced" , reducedMotion: true } ,
		{ path: "test/bundle-script.html" } ,
		{ path: "test/bundle-module.html" }
	];

	exitCode = 0;
	for(const page of pages) {

		await send("Emulation.setEmulatedMedia" , { features: [{ name: "prefers-reduced-motion" , value: page.reducedMotion ? "reduce" : "no-preference" }] });
		await send("Page.navigate" , { url: `http://127.0.0.1:${httpPort}/${page.path}` });

		let title = "";
		for(let i = 0 ; i < 300 && !/^(PASS|FAIL)/.test(title) ; i++) {

			await sleep(100);
			title = await evaluate("document.title") ?? "";

		}

		const pageLog = (await evaluate("document.getElementById('log').textContent") ?? "").trim();
		console.log(`${page.path}${page.reducedMotion ? " (reduced motion)" : ""}: ${title || "never finished"}`);
		if(pageLog) console.log(pageLog.replace(/^/gm , "  "));
		if(!title.startsWith("PASS")) exitCode = 1;

	}

	await send("Emulation.setEmulatedMedia" , { features: [] });

	if(screenshotFolder) {

		await send("Page.navigate" , { url: `http://127.0.0.1:${httpPort}/example/` });
		await sleep(1500);
		for(let i = 0 ; i < 6 ; i++) {

			const frame = await evaluate("document.getElementById('info').textContent.split('\\n')[0]");
			const { result } = await send("Page.captureScreenshot" , { format: "png" });
			const file = join(screenshotFolder , `example-${i}.png`);
			writeFileSync(file , Buffer.from(result.data , "base64"));
			console.log(`${file}: ${frame}`);
			await sleep(45);

		}

		await send("Page.navigate" , { url: `http://127.0.0.1:${httpPort}/example/embed.html` });
		await sleep(1500);
		const { result } = await send("Page.captureScreenshot" , { format: "png" , captureBeyondViewport: true });
		const file = join(screenshotFolder , "embed.png");
		writeFileSync(file , Buffer.from(result.data , "base64"));
		console.log(file);

	}

	socket.close();

} catch(error) {

	console.error(error);

} finally {

	browser.kill();
	server.kill();
	//the browser can hold its profile for a moment after it is killed
	await sleep(500);
	try { rmSync(profile , { recursive: true , force: true }); } catch {}

}

process.exit(exitCode);
