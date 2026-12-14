// A joke for the drawn phone on the desktop page, loaded by game.js (maybeDm) once per device after
// winning a friend challenge: a Reddit DM notification that opens a "YouTube app". Never loaded on a
// real phone or in the installed app, and outside challenge/, so it isn't cached for offline play.
(function () {
    "use strict";
    const screen = document.getElementById("screen");
    if (!screen || document.querySelector(".heads-up")) return;
    try { localStorage.setItem("chalkjotto.dm", "1"); } catch (e) { return; }

    const VIDEO = "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?autoplay=1&playsinline=1&rel=0";
    const icon = (d, cls) => '<svg class="' + (cls || "") + '" viewBox="0 0 24 24"><path d="' + d + '"/></svg>';
    const I = {
        up: "M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z",
        share: "M14 9V5l7 7-7 7v-4.1c-5 0-8.5 1.6-11 5.1 1-5 4-10 11-11z",
        download: "M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z",
        save: "M14 10H2v2h12v-2zm0-4H2v2h12V6zm4 8v-4h-2v4h-4v2h4v4h2v-4h4v-2h-4zM2 16h8v-2H2v2z",
        remix: "M10 4H4v6h2V7.4l8.3 8.3 1.4-1.4L7.4 6H10V4zm4 0v2h2.6l-3.3 3.3 1.4 1.4L18 7.4V10h2V4h-6zm4 12.6l-2.3-2.3-1.4 1.4 2.3 2.3H14v2h6v-6h-2v2.6z",
        chevron: "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6 1.41-1.41z",        sort: "M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z",
        reply: "M21.99 4c0-1.1-.89-2-1.99-2H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h14l4 4-.01-18zM18 14H6v-2h12v2zm0-3H6V9h12v2zm0-3H6V6h12v2z",
    };
    const REDDIT = '<svg viewBox="0 0 20 20"><circle cx="10" cy="10" r="10" fill="#ff4500"/>' +
        '<ellipse cx="10" cy="11.6" rx="5.6" ry="3.8" fill="#fff"/><circle cx="14.6" cy="8.4" r="1.2" fill="#fff"/>' +
        '<circle cx="5.4" cy="8.4" r="1.2" fill="#fff"/><circle cx="13.3" cy="4.2" r="1" fill="#fff"/>' +
        '<path d="M10 7.8l.9-3.6 2.4.1" stroke="#fff" stroke-width=".7" fill="none"/>' +
        '<circle cx="8" cy="11" r=".9" fill="#ff4500"/><circle cx="12" cy="11" r=".9" fill="#ff4500"/>' +
        '<path d="M7.9 13.2q2.1 1.3 4.2 0" stroke="#ff4500" stroke-width=".6" fill="none"/></svg>';

    // [handle, avatar colour, age, likes, text]
    const COMMENTS = [
        ["_AgeOfStarlight_", "#7e57c2", "2 minutes ago", "1", "Congrats on solving the Jotto puzzle! Hope you like your prize 🎉"],
        ["ProfessionalLinkClicker", "#00897b", "1 year ago", "48K", "I have been sent here eleven times this year and I click every single time"],
        ["chalkdust_jen", "#f4511e", "3 years ago", "12K", "Deduced a seven letter word in six guesses and this is my reward. Fair."],
        ["grandma.online", "#c0ca33", "2 years ago", "31K", "My grandson sent me this. What a polite young man, he says he will never let me down"],
        ["notarickroll_honest", "#d81b60", "4 years ago", "96K", "It's CURRENT_YEAR and this song still slaps. No regrets."],
        ["the.real.dwayne", "#43a047", "5 years ago", "7.4K", "Got rickrolled so I'm reading the comments to find out who else fell for it"],
        ["midnight_puzzler", "#6d4c41", "6 months ago", "880", "Should have known. Nobody DMs me to say congrats."],
        ["_AgeOfStarlight_", "#6d4c41", "6 months ago", "880", "And no, you can't post comments here for other people."],
    ];

    const style = document.createElement("style");
    style.textContent = `
.heads-up {
    position: absolute; z-index: 70;
    top: calc(var(--status-h) + 4px); left: 10px; right: 10px;
    padding: 12px 16px 14px; border-radius: 22px;
    background: #2b2d31; box-shadow: 0 6px 20px rgba(0,0,0,.5);
    font: 13px/1.35 Roboto, system-ui, sans-serif; color: #e8e8ea; cursor: pointer;
    transform: translateY(-140%); transition: transform .35s cubic-bezier(.2,.9,.3,1.1);
}
.heads-up.show { transform: none; }
.heads-up .hu-app { display: flex; align-items: center; gap: 6px; font-size: 11.5px; color: #b8b9bd; }
.heads-up .hu-app svg { width: 16px; height: 16px; }
.heads-up .hu-title { margin-top: 6px; font-weight: 600; color: #fff; }
.heads-up .hu-text { margin-top: 1px; }

.yt { position: absolute; z-index: 80; inset: 0; display: flex; flex-direction: column;
    padding-top: var(--status-h); background: #0f0f0f; color: #f1f1f1;
    font: 14px/1.35 Roboto, system-ui, sans-serif; user-select: none; -webkit-user-select: none;
    animation: yt-in .3s cubic-bezier(.2,.8,.2,1); }
@keyframes yt-in { from { transform: translateY(100%); } to { transform: none; } }
.yt.out { transform: translateY(100%); transition: transform .25s ease-in; }
.yt svg { width: 20px; height: 20px; fill: currentColor; flex: none; }
.yt button { font: inherit; color: inherit; background: none; border: none; padding: 0; cursor: pointer; }
.yt-player { position: relative; flex: none; aspect-ratio: 16 / 9; background: #000; }
.yt-player iframe { width: 100%; height: 100%; border: 0; display: block; }
.yt-min { position: absolute; top: 6px; left: 6px; width: 34px; height: 34px; border-radius: 50%;
    display: flex; align-items: center; justify-content: center; background: rgba(0,0,0,.35); }
.yt-min svg { width: 26px; height: 26px; }
.yt-body { position: relative; flex: 1; min-height: 0; }
.yt-scroll { position: absolute; inset: 0; overflow-y: auto; padding: 12px 0 calc(var(--nav-h) + 12px); scrollbar-width: none; }
.yt-scroll::-webkit-scrollbar { display: none; }
.yt-title { padding: 0 12px; font-size: 18px; line-height: 1.3; font-weight: 600; }
.yt-meta { padding: 4px 12px 0; font-size: 12px; color: #aaa; }
.yt-meta b { color: #f1f1f1; font-weight: 500; }
.yt-channel { display: flex; align-items: center; gap: 10px; padding: 14px 12px 0; }
.yt-channel .name { font-weight: 500; }
.yt-channel .subs { color: #aaa; font-size: 12px; }
.yt-sub { margin-left: auto; padding: 8px 14px !important; border-radius: 18px; background: #f1f1f1 !important; color: #0f0f0f !important; font-weight: 500 !important; font-size: 13px !important; }
.yt-sub.on { background: #272727 !important; color: #f1f1f1 !important; }
.yt-av { flex: none; width: 34px; height: 34px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
    color: #fff; font-weight: 500; font-size: 15px; text-transform: uppercase; }
.yt-actions { display: flex; gap: 8px; padding: 12px 12px 0; overflow-x: auto; scrollbar-width: none; }
.yt-actions::-webkit-scrollbar { display: none; }
.yt-chip { flex: none; display: flex; align-items: center; gap: 6px; height: 34px; padding: 0 14px !important;
    border-radius: 17px; background: #272727 !important; font-size: 13px !important; font-weight: 500 !important; }
.yt-chip svg { width: 18px; height: 18px; }
.yt-chip .sep { width: 1px; height: 20px; background: #555; margin: 0 4px; }
.yt-chip .down { transform: rotate(180deg); }
.yt-chip.liked .up { fill: #3ea6ff; }
.yt-comments { margin-top: 18px; border-top: 1px solid #272727; }
.yt-comments .bar { display: flex; align-items: center; gap: 8px; padding: 12px 12px 10px; }
.yt-comments .bar .t { font-size: 16px; font-weight: 600; }
.yt-comments .bar .n { color: #aaa; }
.yt-comments .bar svg { margin-left: auto; width: 22px; height: 22px; }
.yt-comments .chips { display: flex; gap: 8px; padding: 0 12px 4px; }
.yt-comments .chips span { padding: 6px 12px; border-radius: 8px; background: #272727; font-size: 13px; font-weight: 500; cursor: pointer; }
.yt-comments .chips span.on { background: #f1f1f1; color: #0f0f0f; }
.yt-c { display: flex; gap: 12px; padding: 12px 12px 4px; }
.yt-c .yt-av { width: 26px; height: 26px; font-size: 12px; }
.yt-c .who { font-size: 12px; color: #aaa; }
.yt-c .txt { margin-top: 2px; font-size: 14px; }
.yt-c .acts { display: flex; align-items: center; gap: 18px; margin-top: 6px; color: #f1f1f1; font-size: 12px; }
.yt-c .acts > span { display: flex; align-items: center; gap: 6px; }
.yt-c .acts svg { width: 16px; height: 16px; }
.yt-c .acts .down { transform: rotate(180deg); }
.yt-c .replies { margin-top: 8px; color: #3ea6ff; font-size: 13px; font-weight: 500; }
`;
    document.head.appendChild(style);

    const el = (tag, cls, html) => {
        const e = document.createElement(tag);
        if (cls) e.className = cls;
        if (html != null) e.innerHTML = html;
        return e;
    };
    const esc = (s) => s.replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
    const avatar = (name, colour) => '<span class="yt-av" style="background:' + colour + '">' + esc(name.replace(/[^a-z]/i, "")[0] || "?") + "</span>";

    // The heads-up notification
    const n = el("div", "heads-up",
        '<div class="hu-app">' + REDDIT + '<span>Reddit</span><span style="opacity:.6">•</span><span>now</span></div>' +
        '<div class="hu-title">u/_AgeOfStarlight_</div>' +
        '<div class="hu-text">Congrats on solving the puzzle! Made you a little something, check it out 👀</div>');
    n.setAttribute("role", "button");
    screen.appendChild(n);
    requestAnimationFrame(() => requestAnimationFrame(() => n.classList.add("show")));
    const hide = () => { n.classList.remove("show"); setTimeout(() => n.remove(), 400); };
    const timer = setTimeout(hide, 9000);
    n.addEventListener("click", () => { clearTimeout(timer); hide(); openYouTube(); });

    function commentHtml(c) {
        const [who, colour, age, likes, text] = c;
        return '<div class="yt-c">' + avatar(who, colour) + '<div style="flex:1;min-width:0">' +
            '<div class="who">@' + esc(who) + " · " + age + "</div>" +
            '<div class="txt">' + esc(text.replace("CURRENT_YEAR", new Date().getFullYear())) + "</div>" +
            '<div class="acts"><span>' + icon(I.up) + likes + "</span><span>" + icon(I.up, "down") + "</span><span>" + icon(I.reply) + "</span></div>" +
            (who === "_AgeOfStarlight_" ? "" : '<div class="replies">' + (Math.floor(likes.length * 37 % 90) + 3) + " replies</div>") +
            "</div></div>";
    }

    function openYouTube() {
        const yt = el("div", "yt");
        const player = el("div", "yt-player");
        const f = document.createElement("iframe");
        f.src = VIDEO;
        f.allow = "autoplay; encrypted-media; picture-in-picture";
        f.allowFullscreen = true;
        f.title = "YouTube video";
        const min = el("button", "yt-min", icon(I.chevron));
        min.setAttribute("aria-label", "Close");
        player.append(f, min);

        const body = el("div", "yt-body");
        const scroll = el("div", "yt-scroll",
            '<div class="yt-title">Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)</div>' +
            '<div class="yt-meta"><b>1.8B views</b>&nbsp; 17y ago &nbsp;#RickAstley #NeverGonnaGiveYouUp &nbsp;<b>...more</b></div>' +
            '<div class="yt-channel">' + avatar("Rick", "#b71c1c") +
            '<span class="name">Rick Astley</span><span class="subs">4.5M</span>' +
            '<button class="yt-sub">Subscribe</button></div>' +
            '<div class="yt-actions">' +
            '<button class="yt-chip like">' + icon(I.up, "up") + '<span class="cnt">18M</span><span class="sep"></span>' + icon(I.up, "down") + "</button>" +
            '<button class="yt-chip">' + icon(I.share) + "Share</button>" +
            '<button class="yt-chip">' + icon(I.remix) + "Remix</button>" +
            '<button class="yt-chip">' + icon(I.download) + "Download</button>" +
            '<button class="yt-chip">' + icon(I.save) + "Save</button></div>" +
            '<div class="yt-comments"><div class="bar"><span class="t">Comments</span><span class="n">2.4M</span>' + icon(I.sort) + "</div>" +
            '<div class="chips"><span class="on">Top</span><span>Newest</span></div>' +
            COMMENTS.map((c) => commentHtml(c)).join("") + "</div>");
        body.append(scroll);
        yt.append(player, body);
        screen.appendChild(yt);

        const chips = scroll.querySelectorAll(".chips span");
        chips.forEach((c) => c.addEventListener("click", () => chips.forEach((o) => o.classList.toggle("on", o === c))));
        const sub = scroll.querySelector(".yt-sub");
        sub.addEventListener("click", () => {
            const on = sub.classList.toggle("on");
            sub.textContent = on ? "Subscribed" : "Subscribe";
        });
        const like = scroll.querySelector(".like");
        like.addEventListener("click", () => like.classList.toggle("liked"));

        const close = () => {
            document.removeEventListener("keydown", onKey);
            yt.classList.add("out");
            setTimeout(() => yt.remove(), 260);
        };
        const onKey = (e) => {
            if (e.key === "Escape") close();
        };
        document.addEventListener("keydown", onKey);
        min.addEventListener("click", close);
    }
})();
