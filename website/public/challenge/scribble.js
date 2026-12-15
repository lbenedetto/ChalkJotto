// Hand-scribbled chalk backgrounds for keys, tiles and buttons: a port of the app's ScribbleDrawable and
// ChalkTexture.chalkify. Each element gets a render made for its exact size, set as --scribble on it.
"use strict";

(function () {
    // java.util.Random, so the same seeds draw the same shapes as the app
    const MULT = 0x5DEECE66Dn, MASK = (1n << 48n) - 1n;
    class JavaRandom {
        constructor(seed) { this.s = (BigInt.asIntN(64, BigInt(seed)) ^ MULT) & MASK; this.g = null; }
        next(bits) {
            this.s = (this.s * MULT + 0xBn) & MASK;
            return Number(BigInt.asIntN(32, this.s >> BigInt(48 - bits)));
        }
        nextFloat() { return this.next(24) / (1 << 24); }
        nextDouble() { return (this.next(26) * 134217728 + this.next(27)) / 9007199254740992; }
        nextInt(bound) {
            let r = this.next(31);
            const m = bound - 1;
            if ((bound & m) === 0) return Number((BigInt(bound) * BigInt(r)) >> 31n);
            for (let u = r; u - (r = u % bound) + m > 0x7FFFFFFF; u = this.next(31));
            return r;
        }
        nextGaussian() {
            if (this.g !== null) { const g = this.g; this.g = null; return g; }
            let v1, v2, s;
            do {
                v1 = 2 * this.nextDouble() - 1;
                v2 = 2 * this.nextDouble() - 1;
                s = v1 * v1 + v2 * v2;
            } while (s >= 1 || s === 0);
            const m = Math.sqrt(-2 * Math.log(s) / s);
            this.g = v2 * m;
            return v1 * m;
        }
    }

    const WHITE = "#FFFFFF";
    const BASE = {
        seed: 7,
        fillColor: WHITE, outlineColor: WHITE, shadowColor: WHITE,
        marginDp: 1, outlineDp: 2.5, cornerDp: 6, cornerJitterDp: 1, wobbleDp: 0.6,
        outlineAlpha: 80, fillAlpha: 38, shadowOffsetDp: 0, shadowAlpha: 85,
        penMinDp: 3, penMaxDp: 5, spacingMinDp: 2, spacingMaxDp: 5.5,
        shortChance: 0.3, shortMax: 0.2, angleDriftDeg: 4, angleStepDeg: 1.2, angleJitterDeg: 1.5,
    };
    /** Shapes elements rotate through, so neighbours are drawn differently */
    const VARIANTS = 4;
    /** ScribbleDrawable.CHALK: fine per-pixel speckle */
    const CHALK = {
        seed: 42, scale: 10, octaves: 6, persistence: 0.5, lacunarity: 2,
        trendWeight: 0.15, gain: 2, bias: 0, maxFactor: 2.2, erosion: 2,
    };

    const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
    const rgba = (hex, a) => "rgba(" + rgb(hex).join(",") + "," + a / 255 + ")";

    function canvas(w, h) {
        const c = document.createElement("canvas");
        c.width = w;
        c.height = h;
        return c;
    }

    function render(s, w, h, d) {
        const { shape, shadow } = buildShape(s, w, h, d);
        const outline = s.outlineDp * d;

        // Fill: crisp strokes, softened together in one pass, then cut to the shape
        const fill = canvas(w, h);
        const fc = fill.getContext("2d", { willReadFrequently: true });
        drawScribble(fc, s, w, h, d);
        const sigma = 0.57735 * ((s.penMinDp + s.penMaxDp) / 2 * d * 0.25) + 0.5;
        const box = Math.max(1, Math.round((Math.sqrt(1 + 6 * sigma * sigma) - 1) / 2));
        blurAlpha(fc, w, h, s.fillColor, box);
        fc.globalCompositeOperation = "destination-in";
        fc.fillStyle = "#000";
        fc.fill(shape);

        const out = canvas(w, h);
        const c = out.getContext("2d", { willReadFrequently: true });
        c.lineWidth = outline;
        // Drop shadow, then clear the button's whole area so it only shows outside the outline
        if (s.shadowOffsetDp > 0) {
            c.strokeStyle = rgba(s.shadowColor, s.shadowAlpha);
            c.stroke(shadow);
            c.globalCompositeOperation = "destination-out";
            c.fillStyle = c.strokeStyle = "#000";
            c.fill(shape);
            c.stroke(shape);
            c.globalCompositeOperation = "source-over";
        }
        c.drawImage(fill, 0, 0);

        // Outline: clear the fill beneath it first so their alphas don't stack, then draw it
        c.globalCompositeOperation = "destination-out";
        c.strokeStyle = "#000";
        c.stroke(shape);
        c.globalCompositeOperation = "source-over";
        c.strokeStyle = rgba(s.outlineColor, s.outlineAlpha);
        c.stroke(shape);

        const img = c.getImageData(0, 0, w, h);
        chalkify(img.data, w, h, CHALK);
        c.putImageData(img, 0, 0);
        return out;
    }

    /** Box-blurs the alpha twice with r (close to a gaussian), and paints every pixel colour. */
    function blurAlpha(ctx, w, h, colour, r) {
        const img = ctx.getImageData(0, 0, w, h);
        const px = img.data;
        const n = w * h;
        const a = new Int32Array(n), t = new Int32Array(n);
        for (let i = 0; i < n; i++) a[i] = px[i * 4 + 3];
        const div = 2 * r + 1;
        const clamp = (v, lo, hi) => (v < lo ? lo : v > hi ? hi : v);
        for (let pass = 0; pass < 2; pass++) {
            for (let y = 0; y < h; y++) {
                const row = y * w;
                let sum = 0;
                for (let i = -r; i <= r; i++) sum += a[row + clamp(i, 0, w - 1)];
                for (let x = 0; x < w; x++) {
                    t[row + x] = (sum / div) | 0;
                    sum += a[row + Math.min(x + r + 1, w - 1)] - a[row + Math.max(x - r, 0)];
                }
            }
            for (let x = 0; x < w; x++) {
                let sum = 0;
                for (let i = -r; i <= r; i++) sum += t[clamp(i, 0, h - 1) * w + x];
                for (let y = 0; y < h; y++) {
                    a[y * w + x] = (sum / div) | 0;
                    sum += t[Math.min(y + r + 1, h - 1) * w + x] - t[Math.max(y - r, 0) * w + x];
                }
            }
        }
        const [cr, cg, cb] = rgb(colour);
        for (let i = 0; i < n; i++) {
            px[i * 4] = cr; px[i * 4 + 1] = cg; px[i * 4 + 2] = cb; px[i * 4 + 3] = a[i];
        }
        ctx.putImageData(img, 0, 0);
    }

    /**
     * A rectangle as drawn by hand: each corner lands a little off where it should, the sides between them bow
     * gently, and the corners are rounded. Room is left at the right and bottom for the shadow.
     */
    function buildShape(s, w, h, d) {
        const rng = new JavaRandom(BigInt(s.seed) * 31n + 1n);
        const inset = (s.marginDp + s.outlineDp / 2 + s.cornerJitterDp) * d;
        const far = inset + s.shadowOffsetDp * d;
        const jitter = () => (rng.nextFloat() * 2 - 1) * s.cornerJitterDp * d;
        const corners = [];
        for (const [cx, cy] of [[inset, inset], [w - far, inset], [w - far, h - far], [inset, h - far]]) {
            const x = cx + jitter();
            corners.push([x, cy + jitter()]);
        }
        const pts = [corners[0]];
        const step = 4 * d;
        for (let i = 0; i < 4; i++) {
            const [ax, ay] = corners[i];
            const [bx, by] = corners[(i + 1) % 4];
            const dx = bx - ax, dy = by - ay;
            const len = Math.hypot(dx, dy);
            const nx = -dy / len, ny = dx / len;
            const waves = 0.5 + rng.nextFloat() * 1.5;
            const phase = rng.nextFloat() * 2 * Math.PI;
            const amp = s.wobbleDp * d * (0.5 + rng.nextFloat() * 0.5);
            const n = Math.max(2, Math.floor(len / step));
            for (let k = 1; k <= n; k++) {
                const t = k / n;
                const off = amp * Math.sin(t * waves * 2 * Math.PI + phase) * Math.sin(t * Math.PI);
                pts.push([ax + dx * t + nx * off, ay + dy * t + ny * off]);
            }
        }
        pts.pop(); // the last side ends back on the first corner
        const o = s.shadowOffsetDp * d;
        return { shape: rounded(pts, s.cornerDp * d, 0), shadow: rounded(pts, s.cornerDp * d, o) };
    }

    /** The closed polygon pts with every vertex rounded off, as Android's CornerPathEffect does. */
    function rounded(pts, radius, o) {
        const p = new Path2D();
        const n = pts.length;
        const toward = (a, b) => {
            const dist = Math.hypot(b[0] - a[0], b[1] - a[1]);
            const f = dist > radius * 2 ? radius / dist : 0.5;
            return [a[0] + (b[0] - a[0]) * f + o, a[1] + (b[1] - a[1]) * f + o];
        };
        for (let i = 0; i < n; i++) {
            const v = pts[i], prev = pts[(i + n - 1) % n], next = pts[(i + 1) % n];
            const a = toward(v, prev), b = toward(v, next);
            if (i === 0) p.moveTo(a[0], a[1]); else p.lineTo(a[0], a[1]);
            p.quadraticCurveTo(v[0] + o, v[1] + o, b[0], b[1]);
        }
        p.closePath();
        return p;
    }

    /**
     * The fill as pen strokes running lower left to upper right, each drawn over the last at low alpha. The angle
     * drifts slightly across the button the way a hand turns, and each stroke strays a little more.
     */
    function drawScribble(c, s, w, h, d) {
        const rng = new JavaRandom(s.seed);
        const midY = h / 2;
        c.lineCap = "round";
        const strokeAlpha = s.fillAlpha * 0.8;
        let x = -h - s.penMaxDp * d;
        let drift = (rng.nextFloat() * 2 - 1) * s.angleDriftDeg;
        while (x < w + h + s.penMaxDp * d) {
            drift = Math.min(s.angleDriftDeg, Math.max(-s.angleDriftDeg, drift + rng.nextGaussian() * s.angleStepDeg));
            const angle = (45 + drift + (rng.nextFloat() * 2 - 1) * s.angleJitterDeg) * (Math.PI / 180);
            const dx = Math.cos(angle), dy = -Math.sin(angle);
            const width = (s.penMinDp + rng.nextFloat() * (s.penMaxDp - s.penMinDp)) * d;
            const pressure = 0.75 + 0.5 * rng.nextFloat();
            const from = rng.nextFloat() < s.shortChance ? rng.nextFloat() * s.shortMax : 0;
            const to = rng.nextFloat() < s.shortChance ? 1 - rng.nextFloat() * s.shortMax : 1;
            const span = clipToRect(x, midY, dx, dy, w, h);
            if (span) {
                const [t0, t1] = span;
                const a = t0 + (t1 - t0) * from, b = t0 + (t1 - t0) * to;
                c.lineWidth = width;
                c.strokeStyle = rgba(s.fillColor, Math.max(0, Math.min(255, Math.trunc(strokeAlpha * pressure))));
                c.beginPath();
                c.moveTo(x + dx * a, midY + dy * a);
                c.lineTo(x + dx * b, midY + dy * b);
                c.stroke();
            }
            x += (s.spacingMinDp + rng.nextFloat() * (s.spacingMaxDp - s.spacingMinDp)) * d;
        }
    }

    /** The range of t for which (x, y) + t(dx, dy) lies within 0..w, 0..h, or null if the line misses it. */
    function clipToRect(x, y, dx, dy, w, h) {
        let t0 = -Infinity, t1 = Infinity;
        const clip = (p, dp, max) => {
            if (dp === 0) return p >= 0 && p <= max;
            const a = -p / dp, b = (max - p) / dp;
            t0 = Math.max(t0, Math.min(a, b));
            t1 = Math.min(t1, Math.max(a, b));
            return true;
        };
        if (!clip(x, dx, w) || !clip(y, dy, h) || t0 >= t1) return null;
        return [t0, t1];
    }

    /** Grain and Perlin trend in the alpha of RGBA px, eroded towards transparent edges. */
    function chalkify(px, w, h, p) {
        const n = w * h;
        const edgeDist = new Int32Array(n);
        const erosion = Math.max(1, p.erosion);
        const wm1 = w - 1, hm1 = h - 1;
        let idx = 0;
        for (let y = 0; y < h; y++) {
            for (let x = 0; x < w; x++) {
                if (px[idx * 4 + 3] === 0 || x === 0 || y === 0 || x === wm1 || y === hm1) edgeDist[idx] = 0;
                else edgeDist[idx] = Math.min(erosion + 1, edgeDist[idx - 1] + 1, edgeDist[idx - w] + 1);
                idx++;
            }
        }
        idx = n - 1;
        for (let y = hm1; y >= 0; y--) {
            for (let x = wm1; x >= 0; x--) {
                if (edgeDist[idx] !== 0) {
                    if (x < wm1) edgeDist[idx] = Math.min(edgeDist[idx], edgeDist[idx + 1] + 1);
                    if (y < hm1) edgeDist[idx] = Math.min(edgeDist[idx], edgeDist[idx + w] + 1);
                }
                idx--;
            }
        }

        const perm = buildPermutation(p.seed);
        const seedOffset = p.seed * 31.7;
        const invPixelScale = p.scale / Math.max(w, h);
        const invErosion = 1 / erosion;
        const invMaxInt = 1 / 2147483647;

        // Perlin noise at reduced resolution, bilinearly interpolated
        const noiseStep = 4;
        const nw = Math.floor((w + noiseStep - 1) / noiseStep) + 1;
        const nh = Math.floor((h + noiseStep - 1) / noiseStep) + 1;
        const grid = new Float32Array(nw * nh);
        for (let ny = 0; ny < nh; ny++) {
            const py = ny * noiseStep * invPixelScale + seedOffset;
            for (let nx = 0; nx < nw; nx++) {
                const v = perlin2d(nx * noiseStep * invPixelScale + seedOffset, py, p.octaves, p.persistence, p.lacunarity, perm);
                grid[ny * nw + nx] = (v + 1) * 0.5;
            }
        }
        const invStep = 1 / noiseStep;

        // xorshift32 for the grain, seeded as the app does
        let rng = Number(BigInt.asIntN(32, BigInt(p.seed) * 2654435761n)) || 1;

        idx = 0;
        for (let y = 0; y < h; y++) {
            const gy = y * invStep;
            const gy0 = Math.min(Math.trunc(gy), nh - 2);
            const fy = gy - gy0;
            const r0 = gy0 * nw, r1 = r0 + nw;
            for (let x = 0; x < w; x++, idx++) {
                const alpha = px[idx * 4 + 3];
                if (alpha === 0) continue;
                const gx = x * invStep;
                const gx0 = Math.min(Math.trunc(gx), nw - 2);
                const fx = gx - gx0;
                const top = grid[r0 + gx0] + (grid[r0 + gx0 + 1] - grid[r0 + gx0]) * fx;
                const bottom = grid[r1 + gx0] + (grid[r1 + gx0 + 1] - grid[r1 + gx0]) * fx;
                const trend = Math.min(1, Math.max(0, top + (bottom - top) * fy));
                rng ^= rng << 13;
                rng ^= rng >> 17;
                rng ^= rng << 5;
                const grain = (rng >>> 1) * invMaxInt;
                const combined = trend * p.trendWeight + grain * (1 - p.trendWeight);
                let factor = Math.min(p.maxFactor, Math.max(0, combined * p.gain + p.bias));
                const dist = edgeDist[idx];
                if (dist <= erosion) factor *= dist * invErosion;
                px[idx * 4 + 3] = Math.min(255, Math.trunc(alpha * factor));
            }
        }
    }

    function buildPermutation(seed) {
        const p = Array.from({ length: 256 }, (_, i) => i);
        const rng = new JavaRandom(seed);
        for (let i = 255; i >= 1; i--) {
            const j = rng.nextInt(i + 1);
            const tmp = p[i]; p[i] = p[j]; p[j] = tmp;
        }
        return Int32Array.from({ length: 512 }, (_, i) => p[i & 255]);
    }

    const fade = (t) => t * t * t * (t * (t * 6 - 15) + 10);
    const lerp = (a, b, t) => a + t * (b - a);
    function grad(hash, x, y) {
        switch (hash & 3) {
            case 0: return x + y;
            case 1: return -x + y;
            case 2: return x - y;
            default: return -x - y;
        }
    }
    function perlinNoise(x, y, perm) {
        const fx = Math.floor(x), fy = Math.floor(y);
        const xi = fx & 255, yi = fy & 255;
        const xf = x - fx, yf = y - fy;
        const u = fade(xf), v = fade(yf);
        const pi = perm[xi], pi1 = perm[xi + 1];
        const aa = perm[pi + yi], ab = perm[pi + yi + 1], ba = perm[pi1 + yi], bb = perm[pi1 + yi + 1];
        return lerp(
            lerp(grad(aa, xf, yf), grad(ba, xf - 1, yf), u),
            lerp(grad(ab, xf, yf - 1), grad(bb, xf - 1, yf - 1), u),
            v
        );
    }
    function perlin2d(x, y, octaves, persistence, lacunarity, perm) {
        let total = 0, amplitude = 1, frequency = 1, max = 0;
        for (let i = 0; i < octaves; i++) {
            total += perlinNoise(x * frequency, y * frequency, perm) * amplitude;
            max += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }
        return total / max;
    }

    // ChalkTextView's grain: each pixel keeps between 35% and all of the text's alpha
    function grainTile() {
        const SIZE = 128, MIN_KEEP = 0.35;
        const c = canvas(SIZE, SIZE);
        const ctx = c.getContext("2d");
        const img = ctx.createImageData(SIZE, SIZE);
        const rng = new JavaRandom(1234);
        for (let i = 0; i < SIZE * SIZE; i++) {
            const r = rng.nextFloat();
            img.data[i * 4] = img.data[i * 4 + 1] = img.data[i * 4 + 2] = 245; // --white
            img.data[i * 4 + 3] = Math.trunc((1 - (1 - MIN_KEEP) * r * r) * 255);
        }
        ctx.putImageData(img, 0, 0);
        return c.toDataURL();
    }

    // What each element is drawn as, from colors.xml and the drawable XMLs
    const KEY_COLOURS = {
        BLANK: "#FFFFFF", NO: "#FF3221", YES: "#91FD94", MAYBE: "#FFE966", MAYBE_BLUE: "#66C0FF", MAYBE_PINK: "#EC66FE",
    };
    const TINTS = { green: "#4CAF50", red: "#F44336", orange: "#FF9800" };
    const FEATURED = {
        fillColor: "#F44336", fillAlpha: 60, outlineColor: WHITE, outlineAlpha: 105, outlineDp: 3.5,
        shadowColor: "#FF9800", shadowAlpha: 85, shadowOffsetDp: 3.5,
    };
    function styleOf(el) {
        if (el.classList.contains("chalk-btn")) {
            if (el.classList.contains("new-game")) return FEATURED;
            const tint = TINTS[el.dataset.tint];
            return tint ? { fillColor: tint, outlineColor: tint } : {};
        }
        const c = KEY_COLOURS[el.dataset.s] || WHITE;
        return { fillColor: c, outlineColor: c, fillAlpha: 25 };
    }

    const SELECTOR = ".tile, .key, .chalk-btn";
    const screen = document.getElementById("screen");
    const renders = new Map(); // description -> data URL, oldest first
    const MAX_RENDERS = 300;
    const sizes = new WeakMap(); // element -> [w, h] in CSS px
    const variants = new WeakMap();
    const shown = new WeakMap(); // element -> description it shows
    let nextVariant = 0;

    function update(el) {
        const size = sizes.get(el);
        if (!size || screen.classList.contains("hc")) return;
        const d = window.devicePixelRatio || 1;
        const w = Math.round(size[0] * d), h = Math.round(size[1] * d);
        if (w <= 0 || h <= 0) return;
        if (!variants.has(el)) variants.set(el, nextVariant++ % VARIANTS);
        const s = Object.assign({}, BASE, styleOf(el));
        s.seed = BASE.seed + variants.get(el);
        const key = JSON.stringify(s) + "|" + d + "|" + w + "x" + h;
        if (shown.get(el) === key) return;
        let url = renders.get(key);
        if (url) {
            renders.delete(key);
        } else {
            url = 'url("' + render(s, w, h, d).toDataURL() + '")';
            if (renders.size >= MAX_RENDERS) renders.delete(renders.keys().next().value);
        }
        renders.set(key, url);
        shown.set(el, key);
        el.style.setProperty("--scribble", url);
    }

    const resized = new ResizeObserver((entries) => {
        for (const e of entries) {
            const b = e.borderBoxSize && e.borderBoxSize[0];
            sizes.set(e.target, b ? [b.inlineSize, b.blockSize] : [e.target.offsetWidth, e.target.offsetHeight]);
            update(e.target);
        }
    });
    const watch = (el) => { if (el.matches(SELECTOR)) resized.observe(el); };

    new MutationObserver((records) => {
        for (const r of records) {
            if (r.type === "childList") {
                r.addedNodes.forEach((n) => {
                    if (n.nodeType !== 1) return;
                    watch(n);
                    n.querySelectorAll(SELECTOR).forEach(watch);
                });
            } else if (r.target === screen) {
                screen.querySelectorAll(SELECTOR).forEach(update); // high contrast turned off
            } else if (r.target.matches(SELECTOR)) {
                update(r.target);
            }
        }
    }).observe(screen, { childList: true, subtree: true, attributes: true, attributeFilter: ["data-s", "data-tint", "class"] });
    screen.querySelectorAll(SELECTOR).forEach(watch);

    screen.style.setProperty("--grain", 'url("' + grainTile() + '")');
    screen.style.setProperty("--grain-size", 128 / (window.devicePixelRatio || 1) + "px");
})();
