// Service worker for the Chalk Jotto web player (scope: challenge.html and challenge/).
//
// Nothing is downloaded up front: every file is cached the first time the page asks
// for it, so a visit only fetches what that game needs. When the player turns on
// "Play Offline", every file in challenge/files.json is fetched as well.
//
// files.json maps each file to a content hash (build.sh writes it). On an update,
// only the cached files whose hash changed are dropped.
"use strict";

const VERSION = "dev"; // stamped by build.sh
const CACHE = "chalkjotto-files";
const META = "chalkjotto-meta";
const BASE = new URL("./", self.location).href;
const MANIFEST_KEY = BASE + "challenge/files.json";
const OFFLINE_KEY = BASE + "__offline__";
const NETWORK_TIMEOUT = 4000;

let manifest = null; // { path: hash }
let updated = Promise.resolve(); // settles once activate has read the new files.json

async function loadManifest() {
    if (manifest) return manifest;
    const r = await (await caches.open(META)).match(MANIFEST_KEY);
    manifest = r ? await r.json() : {};
    return manifest;
}

async function isOffline() {
    return !!(await (await caches.open(META)).match(OFFLINE_KEY));
}

const pathOf = (url) => url.slice(BASE.length).split(/[?#]/)[0];
// The hash makes a new URL per version, so neither Cloudflare nor the HTTP cache hands back an old copy
const networkUrl = (path) => BASE + path + (manifest && manifest[path] ? "?v=" + manifest[path] : "");

self.addEventListener("install", () => self.skipWaiting());

self.addEventListener("activate", (event) => {
    event.waitUntil((async () => {
        updated = update().catch((e) => console.warn("files.json update failed", e));
        await updated;
        await self.clients.claim();
        if (await isOffline()) await downloadAll().catch(() => {});
    })());
});

async function update() {
    if (VERSION === "dev") return;
    const r = await fetch(BASE + "challenge/files.json?v=" + VERSION, { cache: "no-store" });
    if (!r.ok) throw new Error("files.json " + r.status);
    const next = await r.clone().json();
    // Its listed hash is of the unstamped page; the stamped one changes with every build
    if (next["challenge.html"]) next["challenge.html"] = VERSION;
    const prev = await loadManifest();
    const cache = await caches.open(CACHE);
    for (const req of await cache.keys()) {
        const path = pathOf(req.url);
        if (!next[path] || next[path] !== prev[path]) await cache.delete(req);
    }
    await (await caches.open(META)).put(MANIFEST_KEY, r);
    manifest = next;
}

async function fetchAndCache(path) {
    const r = await fetch(networkUrl(path), { cache: "no-cache" });
    if (r.ok) await (await caches.open(CACHE)).put(BASE + path, r.clone());
    return r;
}

// "Play Offline": fetch every file that isn't cached yet
let downloading = null;
function downloadAll(onProgress) {
    if (!downloading) {
        downloading = (async () => {
            const paths = Object.keys(await loadManifest());
            const cache = await caches.open(CACHE);
            const missing = [];
            for (const p of paths) if (!(await cache.match(BASE + p))) missing.push(p);
            let done = paths.length - missing.length, failed = 0;
            const report = () => onProgress && onProgress(done, paths.length);
            report();
            const queue = missing.slice();
            await Promise.all([0, 1, 2, 3].map(async () => {
                while (queue.length) {
                    const p = queue.shift();
                    try { if (!(await fetchAndCache(p)).ok) failed++; } catch (e) { failed++; }
                    done++;
                    report();
                }
            }));
            return { total: paths.length, failed };
        })().finally(() => { downloading = null; });
    }
    return downloading;
}

async function status() {
    const paths = Object.keys(await loadManifest());
    const cache = await caches.open(CACHE);
    let cached = 0;
    for (const p of paths) if (await cache.match(BASE + p)) cached++;
    return { offline: await isOffline(), cached, total: paths.length, version: VERSION };
}

self.addEventListener("message", (event) => {
    const port = event.ports[0];
    const msg = event.data || {};
    const reply = (m) => port && port.postMessage(m);
    let work;
    if (msg.type === "status") {
        work = updated.then(status).then(reply);
    } else if (msg.type === "offline") {
        work = (async () => {
            await updated;
            const meta = await caches.open(META);
            if (!msg.on) {
                await meta.delete(OFFLINE_KEY);
                reply({ type: "done", offline: false });
                return;
            }
            await meta.put(OFFLINE_KEY, new Response("1"));
            const r = await downloadAll((done, total) => reply({ type: "progress", done, total }));
            reply({ type: "done", offline: true, total: r.total, failed: r.failed });
        })().catch((e) => reply({ type: "error", message: String(e) }));
    }
    if (work) event.waitUntil(work);
});

self.addEventListener("fetch", (event) => {
    const req = event.request;
    // Unbuilt (website/ served as is): always the network, so edits show up on reload
    if (VERSION === "dev") return;
    if (req.method !== "GET" || !req.url.startsWith(BASE)) return;
    const path = pathOf(req.url);
    if (req.mode === "navigate" || path === "challenge.html") {
        if (path === "challenge.html") event.respondWith(page(req));
    } else if (path.startsWith("challenge/")) {
        event.respondWith(asset(req, path));
    }
});

// The page: the network first so a deploy shows up at once; the cached copy when offline.
// Challenge links (?payload=...) all share the one cached copy.
async function page(req) {
    await loadManifest();
    const cache = await caches.open(CACHE);
    const key = BASE + "challenge.html";
    const network = fetch(req).then((r) => {
        if (r.ok) cache.put(key, r.clone());
        return r;
    });
    network.catch(() => {});
    const timeout = new Promise((resolve) => setTimeout(resolve, NETWORK_TIMEOUT));
    try {
        const r = await Promise.race([network, timeout]);
        if (r) return r;
    } catch (e) { /* offline */ }
    const cached = await cache.match(key);
    return cached || network;
}

// Everything else: the cached copy when there is one, else fetch it once and keep it
async function asset(req, path) {
    await loadManifest();
    // ?v= is the build (game.js, game.css) or the file's own hash (word lists, sounds, logo).
    // Neither matching means a page from a newer deploy than this worker: don't hand out our copy.
    const v = new URL(req.url).searchParams.get("v");
    if (v && VERSION !== "dev" && v !== VERSION && v !== manifest[path]) {
        try { return await fetch(req); } catch (e) { /* offline: fall back to what we have */ }
    }
    let r = await (await caches.open(CACHE)).match(BASE + path);
    if (!r) {
        try {
            r = await fetchAndCache(path);
        } catch (e) {
            return new Response("", { status: 504, statusText: "Offline" });
        }
    }
    return req.headers.has("range") ? rangeOf(r, req.headers.get("range")) : r;
}

// <audio> asks for byte ranges, and Safari won't play a plain 200 in reply
async function rangeOf(r, header) {
    const m = /^bytes=(\d*)-(\d*)$/.exec(header);
    if (!m || r.status !== 200) return r;
    const buf = await r.arrayBuffer();
    const start = m[1] ? Number(m[1]) : Math.max(0, buf.byteLength - Number(m[2]));
    const end = m[1] && m[2] ? Math.min(Number(m[2]), buf.byteLength - 1) : buf.byteLength - 1;
    return new Response(buf.slice(start, end + 1), {
        status: 206,
        headers: {
            "Content-Type": r.headers.get("Content-Type") || "audio/mpeg",
            "Content-Range": "bytes " + start + "-" + end + "/" + buf.byteLength,
            "Content-Length": String(end - start + 1),
        },
    });
}
