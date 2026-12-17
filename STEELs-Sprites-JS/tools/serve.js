/**
 * Serves this folder over HTTP so the example and browser test can load modules, which browsers refuse to do from file:// pages.
 *
 * Usage: node tools/serve.js [port]
 */

import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { extname , join , normalize , sep } from "node:path";
import { fileURLToPath } from "node:url";

const root = fileURLToPath(new URL(".." , import.meta.url));
const port = Number(process.argv[2] ?? 8080);

const types = {
	".html": "text/html; charset=utf-8" ,
	".js": "text/javascript; charset=utf-8" ,
	".json": "application/json; charset=utf-8" ,
	".png": "image/png" ,
	".css": "text/css; charset=utf-8" ,
	".md": "text/markdown; charset=utf-8"
};

createServer(async (request , response) => {

	const path = decodeURIComponent(new URL(request.url , "http://localhost").pathname);
	const file = normalize(join(root , path.endsWith("/") ? path + "index.html" : path));

	//nothing outside this folder is served
	if(!file.startsWith(root.endsWith(sep) ? root : root + sep)) {

		response.writeHead(403).end();
		return;

	}

	try {

		const body = await readFile(file);
		response.writeHead(200 , { "Content-Type": types[extname(file)] ?? "application/octet-stream" , "Cache-Control": "no-store" }).end(body);

	} catch {

		response.writeHead(404).end("Not found");

	}

}).listen(port , "127.0.0.1" , () => console.log(`Serving ${root} at http://localhost:${port}/example/`));
