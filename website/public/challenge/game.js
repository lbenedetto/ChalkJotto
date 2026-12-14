// Chalk Jotto web player for challenge links. A port of the app's game screen
// (GameActivity / GamePresenter / GameModel / GameState) for friend challenges.
(function () {
    "use strict";

    // Same key and IV as Utils.kt; they ship in the app, so there is nothing to hide here.
    const SECRET_KEY = "aesEncryptionKey";
    const INIT_VECTOR = "encryptionIntVec";
    const PLAY_STORE = "https://play.google.com/store/apps/details?id=com.benedetto.chalkjotto";
    const DIFFICULTIES = ["Normal", "Hard", "Insane"];
    // GameModel.luckyWinOdds: unique words across the top/middle/bottom lists of each length
    const LUCKY_WIN_ODDS = { 4: 4569, 5: 7861, 6: 10566, 7: 12741 };
    const ASSET = "challenge/";
    // The build version that build.sh stamps on this script's URL (?v=...)
    const ownScript = document.currentScript || document.querySelector('script[src*="game.js"]');
    const BUILD = (ownScript && new URL(ownScript.src, location.href).searchParams.get("v")) || "dev";
    // challenge/ file -> content hash, stamped by build.sh (empty when unbuilt)
    const FILE_HASHES = {};
    // A file's URL changes only when its content does, so caches keep it across deploys
    const assetUrl = (file) => ASSET + file + "?v=" + (FILE_HASHES[file] || BUILD);
    const LENGTH_NAMES = { 4: "four", 5: "five", 6: "six", 7: "seven" };
    const TIERS = ["top", "middle", "bottom"]; // GameModel.pickTargetWord: Normal, Hard, Insane
    const CLASSIC_SAVE_KEY = "chalkjotto.classic";
    const RECORDS_KEY = "chalkjotto.records";

    const KeyState = { BLANK: "BLANK", MAYBE: "MAYBE", MAYBE_BLUE: "MAYBE_BLUE", MAYBE_PINK: "MAYBE_PINK", YES: "YES", NO: "NO" };
    // GameState field for each colour (serial names y m b p n)
    const STATE_FIELD = { YES: "y", MAYBE: "m", MAYBE_BLUE: "b", MAYBE_PINK: "p", NO: "n" };

    const $ = (id) => document.getElementById(id);
    const screen = $("screen");

    // ---------- Settings (DataManager) ----------
    const SETTINGS_KEY = "chalkjotto.settings";
    const settings = Object.assign(
        { sound: true, highContrast: false, vibration: true, assistance: true, difficulty: 0, wordLength: 5, seenTutorial: false, offline: null },
        safeJson(localStorage.getItem(SETTINGS_KEY)) || {}
    );
    function saveSettings() { localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings)); }
    function applyTheme() { screen.classList.toggle("hc", settings.highContrast); }

    function safeJson(s) { try { return s ? JSON.parse(s) : null; } catch (e) { return null; } }

    // ---------- Sound (Sound.kt) ----------
    const sounds = {};
    function sound(name, volume) {
        if (!sounds[name]) {
            sounds[name] = new Audio(assetUrl(name + ".mp3"));
            sounds[name].preload = "auto";
            if (volume) sounds[name].volume = volume;
        }
        return sounds[name];
    }
    function play(name) {
        if (!settings.sound) return;
        const a = sound(name, name === "tap" ? 0.5 : 1);
        try { a.currentTime = 0; const p = a.play(); if (p) p.catch(() => {}); } catch (e) { /* ignore */ }
    }
    const tapSound = () => play("tap");
    const penClickSound = () => play("pen_click");
    function vibrate() { if (settings.vibration && navigator.vibrate) navigator.vibrate(25); }
    ["tap", "pen_click", "pen_click_up", "pen_click_down"].forEach((n) => sound(n, n === "tap" ? 0.5 : 1));

    // ScaleOnTouch + PenClickOnTouch for any element with .press / .pen
    document.addEventListener("pointerdown", (e) => {
        const el = e.target.closest(".press");
        if (!el) return;
        el.classList.add("pressed");
        if (el.classList.contains("pen")) play("pen_click_down");
        const up = () => {
            el.classList.remove("pressed");
            if (el.classList.contains("pen")) play("pen_click_up");
            window.removeEventListener("pointerup", up);
            window.removeEventListener("pointercancel", up);
        };
        window.addEventListener("pointerup", up);
        window.addEventListener("pointercancel", up);
    });

    // ---------- Toast ----------
    let toastTimer = 0;
    function toast(text, long) {
        const t = $("toast");
        t.textContent = text;
        t.classList.add("show");
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => t.classList.remove("show"), long ? 3500 : 2000);
    }

    // ---------- Payload (GameState.fromPayload) ----------
    function b64ToBytes(s) {
        s = s.replace(/-/g, "+").replace(/_/g, "/").replace(/\s/g, "");
        while (s.length % 4) s += "=";
        const bin = atob(s);
        const out = new Uint8Array(bin.length);
        for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
        return out;
    }

    async function decrypt(value) {
        const enc = new TextEncoder();
        const key = await crypto.subtle.importKey("raw", enc.encode(SECRET_KEY), { name: "AES-CBC" }, false, ["decrypt"]);
        const plain = await crypto.subtle.decrypt({ name: "AES-CBC", iv: enc.encode(INIT_VECTOR) }, key, b64ToBytes(value));
        return new TextDecoder().decode(plain);
    }

    async function fromPayload(payload) {
        const json = JSON.parse(new TextDecoder().decode(b64ToBytes(payload)));
        const target = (await decrypt(json.t)).toUpperCase();
        const length = Number(json.l);
        if (!/^[A-Z]+$/.test(target) || target.length !== length) throw new Error("bad target");
        const set = (a) => new Set((a || []).map((x) => String(x).toUpperCase()));
        return {
            y: set(json.y), m: set(json.m), b: set(json.b), p: set(json.p), n: set(json.n),
            w: (json.w || []).map((x) => String(x).toUpperCase()),
            t: target,
            d: Number(json.d) || 0,
            l: length,
            s: Number(json.s) || 0,
            ng: Number(json.ng) || 0,
            o: !!json.o,
            dw: !!json.dw,
            a: json.a !== false,
            allowSettingRecords: true,
        };
    }

    function cloneState(st) {
        return Object.assign({}, st, {
            y: new Set(st.y), m: new Set(st.m), b: new Set(st.b), p: new Set(st.p), n: new Set(st.n), w: st.w.slice(),
        });
    }
    function serialize(st) {
        const o = Object.assign({}, st);
        ["y", "m", "b", "p", "n"].forEach((k) => { o[k] = Array.from(st[k]); });
        return o;
    }
    function deserialize(o) {
        const st = Object.assign({}, o);
        ["y", "m", "b", "p", "n"].forEach((k) => { st[k] = new Set(o[k] || []); });
        return st;
    }

    const hasDeductions = (st) => st.y.size || st.m.size || st.b.size || st.p.size || st.n.size;
    const sortLetters = (w) => w.split("").sort().join("");
    const isAnagramOfTarget = (st, word) => sortLetters(st.t) === sortLetters(word);
    const firstAnagramIndex = (st) => st.w.findIndex((w) => isAnagramOfTarget(st, w));
    const isInOvertime = (st) => st.allowSettingRecords && firstAnagramIndex(st) >= 0;
    const overtimeGuesses = (st) => (isInOvertime(st) ? st.w.length - firstAnagramIndex(st) - 1 : 0);

    function secondsToTimeDisplay(n) {
        const m = Math.floor((n % 3600) / 60), s = n % 60;
        return String(m).padStart(2, "0") + ":" + String(s).padStart(2, "0");
    }

    // ---------- Word lists (tools/challenge-gen/words, as in the app's content.db) ----------
    const lists = {};
    function fetchList(file) {
        if (!lists[file]) {
            lists[file] = fetch(assetUrl(file))
                .then((r) => { if (!r.ok) throw new Error(file + " " + r.status); return r.text(); })
                .then((t) => t.split(/\r?\n/).map((w) => w.trim().toUpperCase()).filter(Boolean));
            lists[file].catch(() => { delete lists[file]; }); // try again next time
        }
        return lists[file];
    }

    // Valid guesses: the three target tiers plus the guess-only words of that length
    const wordSets = {};
    function loadWords(n) {
        if (!wordSets[n]) {
            const files = TIERS.map((t) => t + "_" + LENGTH_NAMES[n] + ".txt").concat("guess_only_" + LENGTH_NAMES[n] + ".txt");
            wordSets[n] = Promise.all(files.map(fetchList)).then((all) => new Set([].concat(...all).filter((w) => w.length === n)));
            wordSets[n].catch(() => { delete wordSets[n]; });
        }
        return wordSets[n];
    }

    // ---------- Views ----------
    function show(viewId) {
        document.querySelectorAll(".view").forEach((v) => v.classList.toggle("active", v.id === viewId));
        const dark = viewId === "viewGame";
        document.querySelector(".status-bar").style.background = dark ? "var(--primary-dark)" : "transparent";
    }

    // ---------- App state ----------
    const payload = new URLSearchParams(location.search).get("payload");
    const saveKey = payload ? "chalkjotto.challenge." + payload.slice(-64) : null;
    let challenge = null;   // decoded payload, untouched
    let gs = null;          // GameState being played
    let validWords = null;
    let keyStates = {};     // letter -> KeyState
    let entered = "";
    let running = false;
    let timerId = 0;
    let showPauseOnReturn = false;

    function newBlankTile(letter) {
        const t = document.createElement("span");
        t.className = "tile";
        t.dataset.s = KeyState.BLANK;
        if (letter) setTileLetter(t, letter);
        return t;
    }
    function setTileLetter(t, letter) {
        t.textContent = letter;
        t.dataset.l = letter;
        t.dataset.s = keyStates[letter] || KeyState.BLANK;
        t.classList.add("press");
    }
    function popIn(el) { el.classList.remove("pop"); void el.offsetWidth; el.classList.add("pop"); }

    const currentSaveKey = () => (gs && gs.mode === "friend" ? saveKey : CLASSIC_SAVE_KEY);
    function save() {
        if (!gs || !currentSaveKey()) return;
        try { localStorage.setItem(currentSaveKey(), JSON.stringify(serialize(gs))); } catch (e) { /* ignore */ }
    }
    function clearSave() { if (gs && currentSaveKey()) localStorage.removeItem(currentSaveKey()); }

    // ---------- Accept screen ----------
    function renderAccept() {
        const st = challenge;
        $("acceptDifficulty").textContent = DIFFICULTIES[st.d] || DIFFICULTIES[0];
        $("acceptLength").textContent = st.l;
        $("acceptSolvedIn").hidden = !st.dw;
        $("acceptLost").hidden = st.dw;
        $("acceptGuesses").textContent = st.ng;
        $("acceptTime").textContent = secondsToTimeDisplay(st.s);
        const sharingDeductions = !!hasDeductions(st), sharingGuesses = st.w.length > 0;
        const shared = $("acceptShared");
        shared.hidden = !(sharingDeductions || sharingGuesses);
        shared.textContent = sharingDeductions && sharingGuesses
            ? "Your challenger has chosen to share their guesses and deductions with you."
            : sharingDeductions
                ? "Your challenger has chosen to share their deductions with you."
                : "Your challenger has chosen to share their guesses with you.";
        $("acceptNoGuesses").hidden = st.a;
        show("viewAccept");
    }

    $("buttonAccept").addEventListener("click", () => {
        if (!challenge) return;
        const st = cloneState(challenge);
        // GameState.sanitize()
        st.dw = false; st.o = false; st.s = 0; st.ng = 0;
        if (hasDeductions(st) || st.w.length) st.allowSettingRecords = false;
        st.mode = "friend";
        withTutorial(() => startGame(st, false));
    });

    // ---------- Game ----------
    async function startGame(st, resumed) {
        gs = st;
        try {
            validWords = await loadWords(gs.l);
        } catch (e) {
            toast("Couldn't load the word list. Check your connection and try again.", true);
            return;
        }
        keyStates = {};
        for (let c = 65; c <= 90; c++) keyStates[String.fromCharCode(c)] = KeyState.BLANK;
        entered = "";
        $("guesses").innerHTML = "";
        buildKeyboard();
        refillInput();
        gs.w.forEach((word) => displayGuessedWord(word, false));
        // GamePresenter init: red wins over green over yellow over blue over pink
        Object.keys(keyStates).forEach((c) => {
            if (gs.n.has(c)) keyStates[c] = KeyState.NO;
            else if (gs.y.has(c)) keyStates[c] = KeyState.YES;
            else if (gs.m.has(c)) keyStates[c] = KeyState.MAYBE;
            else if (gs.b.has(c)) keyStates[c] = KeyState.MAYBE_BLUE;
            else if (gs.p.has(c)) keyStates[c] = KeyState.MAYBE_PINK;
            paintLetter(c);
        });
        setNumberOfGuesses();
        setTimer();
        setOvertime();
        show("viewGame");
        layoutKeyboard();
        scrollGuesses();
        save();
        if (resumed) {
            setPaused();
            showPause();
        } else {
            playGame();
        }
    }

    function paintLetter(letter) {
        screen.querySelectorAll('#viewGame [data-l="' + letter + '"]').forEach((el) => { el.dataset.s = keyStates[letter]; });
    }

    // GameModel.updateState
    function updateState(letter, newState) {
        const old = STATE_FIELD[keyStates[letter]];
        if (old) gs[old].delete(letter);
        const nu = STATE_FIELD[newState];
        if (nu) gs[nu].add(letter);
        keyStates[letter] = newState;
        paintLetter(letter);
        save();
    }

    function refillInput() {
        const row = $("inputRow");
        row.innerHTML = "";
        for (let i = 0; i < gs.l; i++) {
            const t = newBlankTile();
            row.appendChild(t);
            popIn(t);
        }
    }

    function shakeInput() {
        const row = $("inputRow");
        row.classList.remove("shake"); void row.offsetWidth; row.classList.add("shake");
    }

    function matchingLetters(guess) {
        return Array.from(new Set(guess.split(""))).filter((c) => gs.t.includes(c)).length;
    }

    function displayGuessedWord(guess, byPlayer) {
        const item = document.createElement("div");
        item.className = "guess-item";
        const word = document.createElement("div");
        word.className = "word";
        const count = document.createElement("span");
        count.className = "count";
        const matching = matchingLetters(guess);
        const anagram = matching === gs.l || isAnagramOfTarget(gs, guess);
        count.textContent = anagram ? "A" : String(matching);
        if (anagram) {
            count.classList.add("anagram", "press");
            count.addEventListener("click", () => toast("You have guessed an anagram of the secret word"));
        }
        if (byPlayer && settings.assistance) {
            deduceRedTiles(matching);
            deduceGreenTiles(matching);
        }
        if (!byPlayer) guess.split("").forEach((c) => word.appendChild(newBlankTile(c)));
        item.appendChild(word);
        item.appendChild(count);
        $("guesses").appendChild(item);
        scrollGuesses();
        return word;
    }

    function scrollGuesses() {
        const g = $("guesses");
        requestAnimationFrame(() => { g.scrollTop = g.scrollHeight; });
    }

    function enteredKeys() { return Array.from(new Set(entered.split(""))); }

    function deduceRedTiles(matching) {
        const green = enteredKeys().filter((c) => keyStates[c] === KeyState.YES).length;
        if (green === matching) {
            entered.split("").filter((c) => keyStates[c] === KeyState.BLANK).forEach((c) => updateState(c, KeyState.NO));
        }
    }

    function deduceGreenTiles(matching) {
        const nonRed = enteredKeys().filter((c) => keyStates[c] !== KeyState.NO).length;
        if (nonRed === matching) {
            entered.split("").filter((c) => keyStates[c] !== KeyState.NO).forEach((c) => updateState(c, KeyState.YES));
        }
    }

    function letterPressed(letter) {
        if (!gs || gs.o) return;
        tapSound();
        vibrate();
        if (entered.length < gs.l) {
            const tile = $("inputRow").children[entered.length];
            setTileLetter(tile, letter);
            entered += letter;
        }
    }

    function backspace() {
        tapSound();
        vibrate();
        if (entered.length) {
            clearInputTile(entered.length - 1);
            entered = entered.slice(0, -1);
        }
    }

    function backspaceLong() {
        penClickSound();
        for (let i = 0; i < entered.length; i++) clearInputTile(i);
        entered = "";
    }

    function clearInputTile(ix) {
        const t = $("inputRow").children[ix];
        t.textContent = "";
        delete t.dataset.l;
        t.dataset.s = KeyState.BLANK;
        t.classList.remove("press");
    }

    function submit() {
        if (!gs || gs.o || entered.length !== gs.l) return;
        const guess = entered;
        if (!validWords.has(guess)) { shakeInput(); return; }
        const anagramFoundEarlier = isInOvertime(gs);
        const allowNewGuesses = gs.a;
        // A board that blocks new guesses can only prove the letters, not which anagram is meant
        const solves = guess === gs.t || (!allowNewGuesses && isAnagramOfTarget(gs, guess));
        // Without new guesses, the counter tracks wrong attempts instead
        if (!anagramFoundEarlier && (allowNewGuesses || !solves)) gs.ng++;
        if (solves) {
            refillInput();
            entered = "";
            gs.o = true;
            pauseGame();
            exitToTitle(true);
        } else if (allowNewGuesses) {
            gs.w.push(guess);
            const word = displayGuessedWord(guess, true);
            // moveWordToView: the input tiles become the guessed word
            const tiles = Array.from($("inputRow").children);
            tiles.forEach((t) => { word.appendChild(t); popIn(t); });
            refillInput();
            entered = "";
            setNumberOfGuesses();
            setOvertime();
            scrollGuesses();
            save();
        } else {
            toast("Everything you need is already on the board");
            setNumberOfGuesses();
            shakeInput();
            save();
        }
    }

    function setNumberOfGuesses() { $("guessCount").textContent = gs.ng; }
    function setTimer() { $("timer").textContent = secondsToTimeDisplay(gs.s); }
    function setOvertime() {
        const o = $("overtime");
        o.hidden = !isInOvertime(gs);
        o.textContent = "+" + overtimeGuesses(gs);
    }

    const PAUSE_ICON = '<svg viewBox="0 0 24 24"><path d="M6,19h4L10,5L6,5v14zM14,5v14h4L18,5h-4z"/></svg>';
    const PLAY_ICON = '<svg viewBox="0 0 24 24"><path d="M8,5v14l11,-7z"/></svg>';
    function setPaused() { $("buttonPause").innerHTML = PLAY_ICON; }
    function setResumed() { $("buttonPause").innerHTML = PAUSE_ICON; }

    function playGame() {
        if (running || !gs || gs.o) return;
        setResumed();
        running = true;
        timerId = setInterval(() => {
            gs.s++;
            setTimer();
            if (gs.s % 10 === 0) save();
        }, 1000);
    }

    function pauseGame(showScreen) {
        if (!running) return;
        setPaused();
        running = false;
        clearInterval(timerId);
        save();
        if (!gs.o) {
            if (showScreen) showPause(); else showPauseOnReturn = true;
        }
    }

    $("buttonPause").addEventListener("click", () => { if (running) pauseGame(true); else playGame(); });

    document.addEventListener("visibilitychange", () => {
        if (document.hidden) {
            pauseGame(false);
        } else if (showPauseOnReturn) {
            showPauseOnReturn = false;
            showPause();
        }
    });

    // ---------- Keyboard (layoutKeyboard in activity_game.xml) ----------
    const ROW1 = "QWERTYUIOP", ROW2 = "ASDFGHJKL", ROW3 = "ZXCVBNM";
    const keyEls = {};

    function buildKeyboard() {
        const kb = $("keyboard");
        if (kb.childElementCount) {
            Object.keys(keyEls).forEach((c) => { if (c.length === 1) keyEls[c].dataset.s = KeyState.BLANK; });
            return;
        }
        (ROW1 + ROW2 + ROW3).split("").forEach((c) => {
            const k = document.createElement("div");
            k.className = "key press";
            k.textContent = c;
            k.dataset.l = c;
            k.dataset.s = KeyState.BLANK;
            bindLongPress(k, () => letterPressed(c), () => showColorPicker(c));
            kb.appendChild(k);
            keyEls[c] = k;
        });
        const bs = document.createElement("div");
        bs.className = "key press";
        bs.textContent = "<<";
        bindLongPress(bs, backspace, backspaceLong);
        kb.appendChild(bs);
        keyEls.backspace = bs;
        const go = document.createElement("div");
        go.className = "key press pen";
        go.textContent = "Go";
        go.addEventListener("click", submit);
        kb.appendChild(go);
        keyEls.submit = go;
    }

    function bindLongPress(el, onClick, onLong) {
        let timer = 0, fired = false;
        el.addEventListener("pointerdown", (e) => {
            if (e.button !== 0) return;
            fired = false;
            clearTimeout(timer);
            timer = setTimeout(() => { fired = true; el.classList.remove("pressed"); onLong(); }, 450);
        });
        const cancel = () => clearTimeout(timer);
        el.addEventListener("pointerup", cancel);
        el.addEventListener("pointerleave", cancel);
        el.addEventListener("pointercancel", cancel);
        el.addEventListener("click", () => { if (!fired) onClick(); fired = false; });
        el.addEventListener("contextmenu", (e) => { e.preventDefault(); clearTimeout(timer); if (!fired) onLong(); fired = true; });
    }

    function layoutKeyboard() {
        const kb = $("keyboard");
        const W = kb.clientWidth;
        if (!W) return;
        const H = W / 2.6;
        kb.style.height = H + "px";
        const r = H / 4, s = r - 4;
        const place = (el, x, y, size) => {
            Object.assign(el.style, { left: x + "px", top: y + "px", width: size + "px", height: size + "px" });
        };
        const row = (letters, y) => {
            const total = letters.length * s + (letters.length - 1) * 4;
            let x = (W - total) / 2;
            letters.split("").forEach((c) => { place(keyEls[c], x, y, s); x += s + 4; });
        };
        row(ROW1, 2);
        row(ROW2, r + 2);
        const y3 = 2 * r + 2;
        const vRight = 0.54 * W;
        const zLeft = vRight - 4 * s - 12;
        "ZXCV".split("").forEach((c, i) => place(keyEls[c], zLeft + i * (s + 4), y3, s));
        const bLeft = vRight + 4;
        "BNM".split("").forEach((c, i) => place(keyEls[c], bLeft + i * (s + 4), y3, s));
        const tall = 2 * r - 4;
        const bsAvail = zLeft - 4 - 4;
        const bsSize = Math.min(bsAvail, tall);
        place(keyEls.backspace, 4 + (bsAvail - bsSize) / 2, y3 + (tall - bsSize) / 2, bsSize);
        const mRight = bLeft + 3 * s + 8;
        const goAvail = W - 4 - (mRight + 4);
        const goSize = Math.min(goAvail, tall);
        place(keyEls.submit, mRight + 4 + (goAvail - goSize) / 2, y3 + (tall - goSize) / 2, goSize);
        keyEls.backspace.style.fontSize = keyEls.submit.style.fontSize = "25px";
    }
    new ResizeObserver(layoutKeyboard).observe($("keyboard"));

    // Tiles (input row and guessed words) open the colour picker for their letter
    $("viewGame").addEventListener("click", (e) => {
        const t = e.target.closest(".tile[data-l]");
        if (t) showColorPicker(t.dataset.l);
    });

    // Physical keyboard (GameActivity.dispatchKeyEvent)
    document.addEventListener("keydown", (e) => {
        if (!$("viewGame").classList.contains("active") || $("scrim").classList.contains("open")) return;
        if (e.ctrlKey || e.metaKey || e.altKey) return;
        if (e.key === "Enter") { e.preventDefault(); submit(); }
        else if (e.key === "Backspace") { e.preventDefault(); backspace(); }
        else if (/^[a-zA-Z]$/.test(e.key)) { e.preventDefault(); letterPressed(e.key.toUpperCase()); }
    });

    // ---------- Dialogs ----------
    const scrim = $("scrim");
    let onScrimDismiss = null;
    function openDialog(content, dim, onDismiss) {
        scrim.innerHTML = "";
        scrim.appendChild(content);
        scrim.classList.toggle("dim", dim);
        scrim.classList.add("open");
        onScrimDismiss = onDismiss || null;
    }
    function closeDialog() {
        scrim.classList.remove("open");
        scrim.innerHTML = "";
        onScrimDismiss = null;
    }
    scrim.addEventListener("click", (e) => {
        if (e.target !== scrim) return;
        const cb = onScrimDismiss;
        closeDialog();
        if (cb) cb();
    });

    // ColorPickerDialog: green, yellow, blue, pink, red, white
    function showColorPicker(letter) {
        if (!gs || gs.o) return;
        const box = document.createElement("div");
        box.className = "picker";
        [KeyState.YES, KeyState.MAYBE, KeyState.MAYBE_BLUE, KeyState.MAYBE_PINK, KeyState.NO, KeyState.BLANK].forEach((st) => {
            const t = document.createElement("span");
            t.className = "tile press";
            t.textContent = letter;
            t.dataset.s = st;
            t.addEventListener("click", () => {
                tapSound();
                updateState(letter, st);
                closeDialog();
            });
            box.appendChild(t);
        });
        openDialog(box, true);
    }

    function chalkButton(text, tint, onClick, href) {
        const b = document.createElement(href ? "a" : "button");
        b.className = "chalk-btn press";
        b.textContent = text;
        if (tint) b.dataset.tint = tint;
        if (href) { b.href = href; b.target = "_blank"; b.rel = "noopener"; }
        if (onClick) b.addEventListener("click", onClick);
        return b;
    }

    // ---------- Records (GameRecordDao.getFewestGuesses / getFastestTime, classic games only) ----------
    function loadRecords() { return safeJson(localStorage.getItem(RECORDS_KEY)) || {}; }
    function recordFor(d, l) { return loadRecords()[d + "-" + l] || {}; }
    function saveRecord(st, foundAnagram) {
        const all = loadRecords(), k = st.d + "-" + st.l, r = all[k] || {};
        if (foundAnagram) r.fewest = r.fewest == null ? st.ng : Math.min(r.fewest, st.ng);
        if (st.dw) r.fastest = r.fastest == null ? st.s : Math.min(r.fastest, st.s);
        all[k] = r;
        localStorage.setItem(RECORDS_KEY, JSON.stringify(all));
    }

    // GameOverDialog
    function exitToTitle(didWin) {
        gs.dw = didWin;
        gs.o = true;
        clearSave();
        const friend = gs.mode === "friend";
        // Friend challenges can be replayed, so giving up must not give the answer away
        const hideAnswer = !didWin && friend;
        const records = [];
        const foundAnagram = didWin || isInOvertime(gs);
        if (gs.allowSettingRecords) {
            const prev = recordFor(gs.d, gs.l);
            if (foundAnagram && prev.fewest != null && prev.fewest > gs.ng) {
                records.push("* You beat your previous best of " + prev.fewest + " guesses");
            }
            if (didWin && prev.fastest != null && prev.fastest > gs.s) {
                records.push("* You beat your previous best of " + secondsToTimeDisplay(prev.fastest));
            }
            if (gs.ng > 0) saveRecord(gs, foundAnagram);
        }
        const box = document.createElement("div");
        box.className = "popup";
        const luckyWin = didWin && gs.ng === 1 && !isInOvertime(gs) && gs.w.length === 0;
        const title = document.createElement("div");
        title.className = "title";
        title.textContent = luckyWin ? "Pure Luck" : didWin ? "Correct!" : hideAnswer ? "Stumped?" : "The word was:";
        const tiles = document.createElement("div");
        tiles.className = "tiles";
        gs.t.split("").forEach((c) => {
            const t = newBlankTile();
            t.textContent = hideAnswer ? "?" : c;
            tiles.appendChild(t);
        });
        const time = secondsToTimeDisplay(gs.s);
        let info;
        if (hideAnswer) {
            const attempts = gs.ng === 0 ? "Did you even try?"
                : gs.a ? "You gave up after " + gs.ng + " guesses in " + time
                    : "You gave up after " + gs.ng + " wrong guesses in " + time;
            info = attempts + "\nNo spoilers! You may see this challenge again some day.";
        } else if (didWin && !gs.a) {
            info = "Solved with " + gs.ng + " wrong guesses in " + time;
        } else if (didWin) {
            info = luckyWin
                ? "You guessed the secret word on your first try. There's only a 1 in " + (LUCKY_WIN_ODDS[gs.l] || 7861) + " chance of that happening"
                : gs.ng + " guesses in " + time;
        } else {
            info = gs.ng === 0 ? "But you probably don't care since you didn't even try"
                : "You gave up after " + gs.ng + " guesses in " + time;
        }
        if (isInOvertime(gs)) {
            info += "\nPlus " + (overtimeGuesses(gs) + (didWin ? 1 : 0)) + " guesses after finding the letters";
        }
        if (friend && didWin && challenge && challenge.dw) {
            info += "\n\nYour challenger: " + challenge.ng + " guesses in " + secondsToTimeDisplay(challenge.s);
        }
        const infoEl = document.createElement("div");
        infoEl.className = "info";
        infoEl.textContent = info;
        box.append(title, tiles, infoEl);
        records.forEach((r) => {
            const el = document.createElement("div");
            el.className = "info record";
            el.textContent = r;
            box.appendChild(el);
        });
        // Android, first finished game only: the one other time the app is mentioned
        const mentionApp = appHref && !noticeSeen("end");
        if (mentionApp) {
            markNotice("end");
            box.appendChild(para(appInstalled
                ? "You have the Chalk Jotto app. Open challenge links with it for lessons, challenges and achievements."
                : "This was the browser version. The free Chalk Jotto app also has lessons, challenges and achievements."));
        }
        const buttons = document.createElement("div");
        buttons.className = "buttons";
        const finished = gs;
        buttons.appendChild(chalkButton("Challenge a friend", null, () => { tapSound(); closeDialog(); renderShare(finished); }));
        if (mentionApp) buttons.appendChild(openAppButton(appInstalled ? "Open the app" : "Get the app"));
        buttons.appendChild(chalkButton("Continue", null, () => { tapSound(); closeDialog(); renderTitle(); }));
        box.appendChild(buttons);
        openDialog(box, false, () => { tapSound(); renderTitle(); });
        if (friend && didWin) setTimeout(maybeDm, 2500);
    }

    // ---------- A friendly DM (dm.js) ----------
    // A joke for the drawn phone only: once per device, after winning a friend challenge. The
    // status bar is hidden on a real phone and in the installed app, so neither ever loads dm.js;
    // it sits outside challenge/, so the service worker and Play Offline leave it alone too.
    function maybeDm() {
        if (localStorage.getItem("chalkjotto.dm")) return;
        if (getComputedStyle(document.querySelector(".status-bar")).display === "none") return;
        const s = document.createElement("script");
        s.src = "dm.js?v=" + BUILD;
        s.setAttribute("data-cfasync", "false");
        document.body.appendChild(s);
    }

    // ---------- Title screen (TitleFragment) ----------
    function renderTitle() {
        const logo = $("titleLogo");
        if (!logo.src) logo.src = assetUrl("logo_full.webp");
        const d = $("sliderDifficulty"), l = $("sliderLength");
        d.value = settings.difficulty;
        l.value = settings.wordLength;
        updateTitleReadouts();
        show("viewTitle");
    }

    function updateTitleReadouts() {
        const d = $("sliderDifficulty"), l = $("sliderLength");
        d.parentNode.style.setProperty("--p", (d.value / 2) * 100 + "%");
        l.parentNode.style.setProperty("--p", ((l.value - 4) / 3) * 100 + "%");
        $("titleDifficulty").textContent = DIFFICULTIES[settings.difficulty];
        $("titleLength").textContent = settings.wordLength;
        const r = recordFor(settings.difficulty, settings.wordLength);
        $("titleFewest").textContent = r.fewest != null ? r.fewest : "?";
        $("titleFastest").textContent = r.fastest != null ? secondsToTimeDisplay(r.fastest) : "?";
    }

    $("sliderDifficulty").addEventListener("input", (e) => {
        settings.difficulty = Number(e.target.value); saveSettings(); updateTitleReadouts();
    });
    $("sliderLength").addEventListener("input", (e) => {
        settings.wordLength = Number(e.target.value); saveSettings(); updateTitleReadouts();
        loadWords(settings.wordLength).catch(() => {});
    });

    // GameModel.pickTargetWord: a random isogram from the tier's list
    function pickTargetWord(d, l) {
        return fetchList(TIERS[d] + "_" + LENGTH_NAMES[l] + ".txt").then((all) => {
            const words = all.filter((w) => w.length === l && new Set(w).size === l);
            return words[Math.floor(Math.random() * words.length)];
        });
    }

    $("buttonNewGame").addEventListener("click", async () => {
        const d = settings.difficulty, l = settings.wordLength;
        let target;
        try {
            target = await pickTargetWord(d, l);
        } catch (e) {
            toast("Couldn't load the word list. Check your connection and try again.", true);
            return;
        }
        const st = {
            y: new Set(), m: new Set(), b: new Set(), p: new Set(), n: new Set(), w: [],
            t: target, d: d, l: l, s: 0, ng: 0, o: false, dw: false, a: true,
            allowSettingRecords: true, mode: "classic",
        };
        withTutorial(() => startGame(st, false));
    });

    // The app shows the tutorial before the first game
    function withTutorial(then) {
        if (settings.seenTutorial) { then(); return; }
        showTutorial(() => { settings.seenTutorial = true; saveSettings(); then(); });
    }

    // ---------- Share challenge (ShareChallengeFragment) ----------
    let shareState = null;
    const shareOpts = { guesses: false, deductions: false, allowNew: true };

    function renderShare(st) {
        shareState = st;
        Object.assign(shareOpts, { guesses: false, deductions: false, allowNew: true });
        const tiles = $("shareTiles");
        tiles.innerHTML = "";
        // In a friend challenge you may not have seen the word, so keep it hidden
        const hide = st.mode === "friend" && !st.dw;
        st.t.split("").forEach((c) => { const t = newBlankTile(); t.textContent = hide ? "?" : c; tiles.appendChild(t); });
        $("shareExplanation").textContent = st.dw
            ? "Challenge a friend to deduce this word faster or more efficiently than you could"
            : "Challenge a friend to deduce the word you couldn't";
        $("shareGuessesRow").hidden = $("shareTimeRow").hidden = !st.dw;
        $("shareGuesses").textContent = st.ng;
        $("shareTime").textContent = secondsToTimeDisplay(st.s);
        $("shareDifficulty").textContent = DIFFICULTIES[st.d] || DIFFICULTIES[0];
        $("shareLength").textContent = st.l;
        renderShareToggles();
        show("viewShare");
    }

    function renderShareToggles() {
        const wrap = $("shareToggles");
        wrap.innerHTML = "";
        const rows = [
            ["Share your guesses", "guesses", "Turn this on if you want them to see all the guesses you made"],
            ["Share your deductions", "deductions", "Turn this on if you want them to see all the deductions (letter coloring) you've made"],
        ];
        // A lost game must allow new guesses
        if (shareState.dw) rows.push(["Allow new guesses", "allowNew", "Turn this off if you want to challenge them to deduce the word using only the exact same guesses as you"]);
        rows.forEach(([label, key, help]) => {
            const row = document.createElement("div");
            row.className = "toggle" + (shareOpts[key] ? " on" : "");
            row.innerHTML = "<span></span><span class=\"switch\"></span>";
            row.firstChild.textContent = label;
            row.firstChild.addEventListener("click", (e) => { e.stopPropagation(); tapSound(); toast(help, true); });
            row.lastChild.addEventListener("click", () => {
                tapSound();
                shareOpts[key] = !shareOpts[key];
                // The same rules as the app's switches
                if (key === "guesses" && !shareOpts.guesses && !shareOpts.allowNew) shareOpts.allowNew = true;
                if (key === "deductions" && !shareOpts.deductions && !shareOpts.guesses && !shareOpts.allowNew) shareOpts.allowNew = true;
                if (key === "allowNew" && !shareOpts.allowNew && !shareOpts.guesses) shareOpts.guesses = true;
                renderShareToggles();
            });
            wrap.appendChild(row);
        });
    }

    function bytesToB64(bytes) {
        let bin = "";
        bytes.forEach((b) => { bin += String.fromCharCode(b); });
        return btoa(bin);
    }

    async function encrypt(value) {
        const enc = new TextEncoder();
        const key = await crypto.subtle.importKey("raw", enc.encode(SECRET_KEY), { name: "AES-CBC" }, false, ["encrypt"]);
        const out = await crypto.subtle.encrypt({ name: "AES-CBC", iv: enc.encode(INIT_VECTOR) }, key, enc.encode(value));
        return bytesToB64(new Uint8Array(out));
    }

    // GameState.createShareInstance + toPayload
    async function toPayload(st, o) {
        const keep = (set) => (o.deductions ? Array.from(set) : []);
        const json = {
            y: keep(st.y), m: keep(st.m), b: keep(st.b), p: keep(st.p), n: keep(st.n),
            w: o.guesses ? st.w.slice() : [],
            t: await encrypt(st.t),
            d: st.d, l: st.l, s: st.s, ng: st.ng, o: st.o, dw: st.dw, a: o.allowNew,
        };
        return bytesToB64(new TextEncoder().encode(JSON.stringify(json))).replace(/\+/g, "-").replace(/\//g, "_");
    }

    $("buttonShare").addEventListener("click", async () => {
        const url = location.origin + location.pathname + "?payload=" + (await toPayload(shareState, shareOpts));
        if (navigator.share) {
            try { await navigator.share({ title: "Can you deduce the secret word?", url: url }); return; }
            catch (e) { if (e && e.name === "AbortError") return; }
        }
        try {
            await navigator.clipboard.writeText(url);
            toast("Challenge link copied to the clipboard");
        } catch (e) {
            window.prompt("Copy this challenge link:", url);
        }
    });
    $("buttonShareDone").addEventListener("click", () => { tapSound(); renderTitle(); });

    // ---------- Pause screen (PauseActivity) ----------
    function buildToggles() {
        const wrap = $("toggles");
        wrap.innerHTML = "";
        [
            ["Sound", "sound"],
            ["High Contrast", "highContrast"],
            ["Keyboard Vibration", "vibration"],
            ["Automatic Basic Deduction", "assistance"],
        ].concat(offlineSupported() ? [["Play Offline", "offline"]] : []).forEach(([label, key]) => {
            const row = document.createElement("div");
            row.className = "toggle" + (settings[key] ? " on" : "");
            row.innerHTML = "<span></span><span class=\"switch\"></span>";
            row.firstChild.textContent = label;
            row.addEventListener("click", () => {
                if (key === "offline") { tapSound(); setOffline(!settings.offline, row); return; }
                settings[key] = !settings[key];
                row.classList.toggle("on", settings[key]);
                saveSettings();
                if (key === "highContrast") applyTheme();
                tapSound();
            });
            wrap.appendChild(row);
        });
    }

    function showPause() {
        buildToggles();
        show("viewPause");
    }

    function resumeFromPause() { show("viewGame"); layoutKeyboard(); playGame(); }

    $("buttonResume").addEventListener("click", () => { tapSound(); resumeFromPause(); });
    $("buttonReset").addEventListener("click", () => {
        tapSound();
        Object.keys(keyStates).forEach((c) => updateState(c, KeyState.BLANK));
        resumeFromPause();
    });
    $("buttonGiveUp").addEventListener("click", () => {
        show("viewGame");
        layoutKeyboard();
        exitToTitle(false);
    });
    $("buttonTutorial").addEventListener("click", () => { tapSound(); showTutorial(); });

    function showTutorial(onDone) {
        const box = document.createElement("div");
        box.className = "popup";
        box.innerHTML =
            '<div class="title">Tutorial</div>' +
            "<h3>Objective</h3><p>Guess the secret word. With every guess, you will be told how many letters your guess shares with the secret word.</p>" +
            '<h3>Example</h3><p>If the secret word is "GUEST" and you guess "SEATS" you\'ll be told that there are 3 matching letters, since both words have an E, an S, and a T. The duplicate S does not count twice.</p>' +
            "<h3>Hint</h3><p>To make it easier to keep track of which letters you think are in the secret word, you can long press on a letter (or right click it) and set its color.</p>";
        const buttons = document.createElement("div");
        buttons.className = "buttons";
        const done = () => { if (onDone) onDone(); };
        buttons.appendChild(chalkButton("Got it", null, () => { tapSound(); closeDialog(); done(); }));
        box.appendChild(buttons);
        openDialog(box, !!onDone, done);
    }

    // ---------- Offline play (challenge-sw.js) ----------
    const offlineSupported = () => "serviceWorker" in navigator && "caches" in window;
    let swReady = null;

    function registerWorker() {
        if (!offlineSupported()) return;
        swReady = navigator.serviceWorker.register("challenge-sw.js?v=" + BUILD, { scope: "challenge" })
            .then(() => navigator.serviceWorker.ready)
            .catch((e) => { console.warn("service worker", e); return null; });
        // An installed app has nowhere to fetch from on a plane, so it plays offline unless told not to
        const installed = window.matchMedia("(display-mode: standalone)").matches || navigator.standalone;
        if (settings.offline == null && installed) { settings.offline = true; saveSettings(); }
        // Again on every visit: it picks up files that a deploy changed or the browser evicted
        if (settings.offline) tellWorker({ type: "offline", on: true }).catch(() => {});
        if (navigator.storage && navigator.storage.persist && settings.offline) navigator.storage.persist().catch(() => {});
    }

    async function tellWorker(msg, onMessage) {
        const reg = swReady && (await swReady);
        if (!reg || !reg.active) throw new Error("no service worker");
        return new Promise((resolve) => {
            const ch = new MessageChannel();
            ch.port1.onmessage = (e) => {
                if (onMessage) onMessage(e.data);
                if (e.data.type !== "progress") { ch.port1.close(); resolve(e.data); }
            };
            reg.active.postMessage(msg, [ch.port2]);
        });
    }

    async function setOffline(on, row) {
        settings.offline = on;
        saveSettings();
        row.classList.toggle("on", on);
        if (on && navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
        let r;
        try {
            r = await tellWorker({ type: "offline", on: on }, (m) => {
                if (m.type === "progress" && m.done < m.total) toast("Downloading for offline play: " + Math.round((m.done / m.total) * 100) + "%");
            });
        } catch (e) {
            r = { type: "error" };
        }
        if (!on) toast("Offline play off. Files download as you need them.");
        else if (r.type === "done" && !r.failed) toast("Ready to play offline");
        else toast("Couldn't download everything. It will try again next time you're online.", true);
    }

    function openAppButton(text) {
        const b = chalkButton(text, "green", () => tapSound(), appHref);
        b.removeAttribute("target");
        b.dataset.openApp = "";
        return b;
    }

    function para(text) {
        const p = document.createElement("p");
        p.className = "app-pitch";
        p.textContent = text;
        return p;
    }

    function plainLink(text, onClick) {
        const b = document.createElement("button");
        b.className = "plain-link";
        b.textContent = text;
        b.addEventListener("click", () => { tapSound(); onClick(); });
        return b;
    }

    // Shown once, over whatever screen the page first opened on
    function showBrowserNotice() {
        const box = document.createElement("div");
        box.className = "popup";
        const title = document.createElement("div");
        title.className = "title";
        title.id = "browserNoticeTitle";
        title.textContent = appInstalled ? "Wrong app!" : "You're in a browser";
        box.appendChild(title);
        box.appendChild(para(appInstalled
            ? "Chalk Jotto is installed on this phone, but " + (payload ? "this challenge" : "this link") + " opened in a browser instead."
            : "This is a slimmed-down web version of Chalk Jotto. The app has lessons, challenges and achievements, and keeps your records."));
        if (IN_APP_BROWSER) box.appendChild(para("Opened from a messaging app? It may block the button below. If nothing happens: " + MENU_HINT));
        const buttons = document.createElement("div");
        buttons.className = "buttons";
        buttons.appendChild(openAppButton(appInstalled ? "Open in Chalk Jotto" : "Open the app"));
        if (!appInstalled) buttons.appendChild(chalkButton("Get it on Google Play", null, () => tapSound(), PLAY_STORE));
        buttons.appendChild(chalkButton("Continue in browser", null, () => { tapSound(); closeDialog(); }));
        box.appendChild(buttons);
        openDialog(box, true);
    }

    // An intent link that a messaging app swallows does nothing at all, so if the page is still
    // in front a moment later, explain what to do instead
    function watchAppOpen() {
        let left = false;
        const mark = () => { left = true; };
        document.addEventListener("visibilitychange", mark);
        window.addEventListener("pagehide", mark);
        window.addEventListener("blur", mark);
        setTimeout(() => {
            document.removeEventListener("visibilitychange", mark);
            window.removeEventListener("pagehide", mark);
            window.removeEventListener("blur", mark);
            if (!left && !document.hidden) showBlockedHelp();
        }, 1500);
    }

    function showBlockedHelp() {
        const box = document.createElement("div");
        box.className = "popup";
        const title = document.createElement("div");
        title.className = "title";
        title.textContent = "That didn't work";
        box.appendChild(title);
        box.appendChild(para(IN_APP_BROWSER
            ? "Your messaging app blocked the link. " + MENU_HINT
            : "The app didn't open. Get it from Google Play, or copy this link and open it in Chrome."));
        const buttons = document.createElement("div");
        buttons.className = "buttons";
        buttons.appendChild(chalkButton("Copy link", "green", async () => {
            tapSound();
            try {
                await navigator.clipboard.writeText(location.href);
                toast("Link copied. Paste it into Chrome.");
            } catch (e) {
                window.prompt("Copy this link and open it in Chrome:", location.href);
            }
        }));
        buttons.appendChild(chalkButton("Get it on Google Play", null, () => tapSound(), PLAY_STORE));
        buttons.appendChild(plainLink("Close", closeDialog));
        box.appendChild(buttons);
        openDialog(box, true);
    }

    // ---------- Boot ----------
    function showError(text) {
        $("acceptContent").innerHTML = '<p class="error"></p>';
        $("acceptContent").firstChild.textContent = text;
        $("buttonAccept").hidden = true;
        show("viewAccept");
    }

    // On Android it's easy to open a link in the browser when the app was meant (an in-app browser, a
    // tapped "open with" choice), so the page says once that this is the browser version, and once more
    // after the first finished game. The intent opens the app on this challenge, or the Play Store.
    let appHref = null;        // Android only: opens the app here, or the Play Store
    let appInstalled = false;  // known only in Chrome, with an app release that declares this site
    // Messenger, Facebook, Instagram and friends show links in their own browser, and many of them
    // swallow app links. "; wv)" is any Android WebView.
    const IN_APP_BROWSER = /FBAN|FBAV|FB_IAB|MESSENGER|Instagram|Line\/|Snapchat|musical_ly|Bytedance|Twitter|; wv\)/i
        .test(navigator.userAgent);
    // { start, end, link }: each is said once per device, and again for each new challenge link
    // opened in a plain browser tab (not the installed web app)
    const NOTICE_KEY = "chalkjotto.appNotice";
    function noticeSeen(which) { return !!(safeJson(localStorage.getItem(NOTICE_KEY)) || {})[which]; }
    function markNotice(which) {
        const n = safeJson(localStorage.getItem(NOTICE_KEY)) || {};
        n[which] = true;
        try { localStorage.setItem(NOTICE_KEY, JSON.stringify(n)); } catch (e) { /* ignore */ }
    }
    const MENU_HINT = "Tap ⋮ in its top corner and choose Open in Chrome (or Open in browser), then tap Open the app there.";

    function setupOpenInApp() {
        if (!/Android/i.test(navigator.userAgent)) return;
        const href = appHref = "intent://" + location.host + location.pathname + location.search +
            "#Intent;scheme=https;package=com.benedetto.chalkjotto;S.browser_fallback_url=" +
            encodeURIComponent(PLAY_STORE) + ";end";
        $("openInApp").href = href;
        if (payload) $("openInApp").classList.add("visible");
        $("buttonGetApp").href = href;
        $("buttonGetApp").textContent = "Open the app";
        ["openInApp", "buttonGetApp"].forEach((id) => { $(id).dataset.openApp = ""; });
        $("buttonGetApp").removeAttribute("target");
        document.addEventListener("click", (e) => { if (e.target.closest("[data-open-app]")) watchAppOpen(); });
        const installed = window.matchMedia("(display-mode: standalone)").matches || navigator.standalone;
        if (payload && !installed) {
            const n = safeJson(localStorage.getItem(NOTICE_KEY)) || {};
            // A reload of the same link isn't a new click
            if (n.link !== saveKey) {
                try { localStorage.setItem(NOTICE_KEY, JSON.stringify({ link: saveKey })); } catch (e) { /* ignore */ }
            }
        }
        if (!noticeSeen("start")) { markNotice("start"); showBrowserNotice(); }
        // Chrome only, and only with an app release that declares this site (asset_statements)
        if (navigator.getInstalledRelatedApps) {
            navigator.getInstalledRelatedApps().then((apps) => {
                if (!apps.some((a) => a.id === "com.benedetto.chalkjotto")) return;
                appInstalled = true;
                if ($("browserNoticeTitle")) showBrowserNotice();
            }).catch(() => {});
        }
    }

    function tickClock() {
        const d = new Date();
        $("clock").textContent = d.getHours() + ":" + String(d.getMinutes()).padStart(2, "0");
    }

    async function boot() {
        applyTheme();
        tickClock();
        setInterval(tickClock, 15000);
        setupOpenInApp();
        registerWorker();
        if (!payload) {
            $("sideTitle").textContent = "Chalk Jotto Browser Demo";
            document.title = "Chalk Jotto";
            const saved = safeJson(localStorage.getItem(CLASSIC_SAVE_KEY));
            if (saved && !saved.o && saved.t) {
                saved.mode = "classic";
                startGame(deserialize(saved), true);
            } else {
                renderTitle();
            }
            return;
        }
        try {
            challenge = await fromPayload(payload);
        } catch (e) {
            console.error(e);
            showError("Failed to load challenge. Try updating your app, or submitting the challenge URL to me in a bug report.");
            $("buttonAccept").hidden = false;
            $("buttonAccept").textContent = "New Game";
            $("buttonAccept").onclick = (e) => { e.stopImmediatePropagation(); renderTitle(); };
            return;
        }
        loadWords(challenge.l).catch(() => {});
        const saved = saveKey && safeJson(localStorage.getItem(saveKey));
        if (saved && !saved.o && saved.t === challenge.t) {
            saved.mode = "friend";
            startGame(deserialize(saved), true);
        } else {
            renderAccept();
        }
    }

    boot();
})();
