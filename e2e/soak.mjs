// Plays matches back to back with the crowd's window open, breaking things on purpose along the way.
// Usage: node e2e/soak.mjs <built site folder> <output folder> [matches]      (needs the "playwright" package)
import { createServer } from "node:http";
import { readFile, mkdir, writeFile } from "node:fs/promises";
import { extname, join } from "node:path";
import { createRequire } from "node:module";

const [site, out, total = "60"] = process.argv.slice(2);
const { chromium } = createRequire(process.env.PLAYWRIGHT_FROM ?? import.meta.url)("playwright");
const types = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".svg": "image/svg+xml", ".woff2": "font/woff2" };
const server = createServer(async (request, response) => {
  const path = request.url.split("?")[0];
  try {
    const body = await readFile(join(site, path === "/" ? "index.html" : path));
    response.writeHead(200, { "content-type": types[extname(path) || ".html"] ?? "application/octet-stream" }).end(body);
  } catch { response.writeHead(404).end(); }
}).listen(0, "127.0.0.1");
await new Promise((done) => server.once("listening", done));
const url = `http://127.0.0.1:${server.address().port}/`;

const problems = [];
const rows = [];
const expect = (ok, what) => { if (!ok) { problems.push(what); console.log("PROBLEM", what); } };
const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
await context.addInitScript(() => {
  const counts = (window.__probe = { timeouts: new Set(), intervals: new Set(), long: 0, frames: 0, delay: [] });
  const { setTimeout: st, clearTimeout: ct, setInterval: si, clearInterval: ci } = window;
  window.setTimeout = (f, ms, ...a) => { const id = st(() => { counts.timeouts.delete(id); f(...a); }, ms); counts.timeouts.add(id); return id; };
  window.clearTimeout = (id) => { counts.timeouts.delete(id); ct(id); };
  window.setInterval = (f, ms, ...a) => { const id = si(f, ms, ...a); counts.intervals.add(id); return id; };
  window.clearInterval = (id) => { counts.intervals.delete(id); ci(id); };
  let last = 0, pressed = 0;
  const tick = (now) => {
    if (last && now - last > 50) counts.long++;
    last = now; counts.frames++;
    if (pressed && document.querySelector(".lane.chosen")) { counts.delay.push(performance.now() - pressed); pressed = 0; }
    requestAnimationFrame(tick);
  };
  requestAnimationFrame(tick);
  addEventListener("keydown", (event) => { if ("123".includes(event.key) && document.body.dataset.phase === "decide" && !pressed) pressed = performance.now(); }, true);
});
const watch = (page, name) => {
  page.on("pageerror", (error) => expect(false, `${name}: ${error.message}`));
  page.on("console", (message) => { if (message.type() === "error" && !/ERR_INTERNET_DISCONNECTED|Failed to fetch/.test(message.text())) expect(false, `${name}: ${message.text()}`); });
  return page;
};
const openGame = async () => { const page = watch(await context.newPage(), "game"); await page.goto(url); return page; };
const openCrowd = async () => { const page = watch(await context.newPage(), "crowd"); await page.goto(`${url}?view=board`); return page; };
let crowd = await openCrowd();
let game = await openGame();
const phase = (name, timeout = 20000) => game.waitForSelector(name.split(",").map((n) => `[data-phase=${n}]`).join(","), { timeout });
const key = () => { const d = new Date(); return `six-calls/${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`; };
const stored = () => game.evaluate((k) => JSON.parse(localStorage.getItem(k) ?? "[]").map((row) => `${row.name} ${row.rating}`), key());
const credit = (name) => game.evaluate(([k, n]) => { try { return JSON.parse(localStorage.getItem(k) ?? "[]").filter((row) => row?.name === n).reduce(([a, b], row) => [a + (row.stops ?? 0), b + (row.detours ?? 0)], [0, 0]); } catch { return [-1, -1]; } }, [key(), name]);
const crowdRows = () => crowd.$$eval("#bigtop li:not(.none)", (items) => items.map((li) => `${li.children[1].textContent} ${li.children[2].textContent}`));
async function memory(page) {
  const cdp = await context.newCDPSession(page);
  await cdp.send("HeapProfiler.collectGarbage");
  const { usedSize } = await cdp.send("Runtime.getHeapUsage");
  const { nodes, jsEventListeners } = await cdp.send("Memory.getDOMCounters");
  await cdp.detach();
  const probe = await page.evaluate(() => ({ timeouts: __probe.timeouts.size, intervals: __probe.intervals.size, long: __probe.long, frames: __probe.frames }));
  return { kb: Math.round(usedSize / 1024), nodes, listeners: jsEventListeners, ...probe };
}
async function freeze(page, ms) {
  const cdp = await context.newCDPSession(page);
  await cdp.send("Page.setWebLifecycleState", { state: "frozen" });
  await new Promise((done) => setTimeout(done, ms));
  await cdp.send("Page.setWebLifecycleState", { state: "active" });
  await cdp.detach();
}
/** What each lane pays right now, read from the labels a screen reader would speak. [play] is the text that names a play in hand. */
async function board(play = "") {
  const labels = await game.$$eval(".lane", (lanes) => lanes.map((lane) => lane.getAttribute("aria-label")));
  return labels.map((label) => {
    const [, points, guards, backup, at, us, travel] = label.match(/(\d+) points\. (\d+) guards\. (?:No backup|(\d+) backup in (\d+) seconds)\. \D*(\d+) arrive in (\d+)/).map(Number);
    const waiting = /Feint/.test(play) ? Math.max(0, guards - 2) : guards;
    const arrive = /Sprint/.test(play) ? Math.max(1, travel - 2) : travel;
    return us > waiting + (backup && at <= arrive ? backup : 0) ? points : 0;
  });
}
const styles = {
  first: () => ["1"], middle: () => ["2"], last: () => ["3"],
  plays: (round) => (round < 3 ? ["qwe"[round], "123"[round]] : ["1"]),
  random: () => [["", "q", "w", "e"][Math.floor(Math.random() * 4)], "123"[Math.floor(Math.random() * 3)]].filter(Boolean),
  reader: async (round) => {
    const play = round === 5 ? await game.innerText(".play:not(:disabled)") : "";
    const worth = await board(play);
    return [play && (/Feint/.test(play) ? "w" : "q"), String(worth.indexOf(Math.max(...worth)) + 1)].filter(Boolean);
  },
};
const names = Object.keys(styles);
let expected = [];
let sync = [];
let resets = [];
let delay = [];
let posted = null;
const duels = { faced: 0, stopped: 0, detoured: 0, beaten: 0, credited: 0 };
const events = {};
const note = (name) => { events[name] = (events[name] ?? 0) + 1; };
const started = Date.now();
await mkdir(out, { recursive: true });

for (let match = 1; match <= Number(total); match++) {
  const style = names[match % names.length];
  if (match === 30) { await context.setOffline(true); note("network switched off from here to the end"); }
  await phase("attract,result");
  if ((await game.getAttribute("body", "data-phase")) === "attract") await game.keyboard.press("Enter"); else await game.click("#again");
  await phase("count");
  let interrupted = false;
  for (let round = 0; round < 6; round++) {
    await phase("decide");
    if (match % 10 === 3 && round === 2) { await game.reload(); note("game window reloaded mid-match"); interrupted = true; posted = null; }
    if (match === 50 && round === 1) { await game.close(); game = await openGame(); note("game window closed and reopened mid-match"); interrupted = true; posted = null; }
    if (interrupted) {
      await phase("attract");
      await crowd.waitForFunction(() => document.querySelector("#board").classList.contains("unattended"), null, { timeout: 6000 }).catch(() => expect(false, `match ${match}: crowd kept a dead match`));
      break;
    }
    if (match % 10 === 5 && round === 3) {
      await crowd.close(); crowd = await openCrowd(); note("crowd window closed and reopened mid-match");
      const since = Date.now();
      await crowd.waitForFunction(() => !document.querySelector("#board").classList.contains("unattended") && document.querySelector("#board").dataset.show === "lanes", null, { timeout: 3000 }).catch(() => expect(false, `match ${match}: crowd did not rejoin`));
      (events.rejoinMs ??= []).push(Date.now() - since);
    }
    if (match % 10 === 7 && round === 1) { await Promise.all([freeze(game, 6000), freeze(crowd, 6000)]); note("both windows frozen for 6 s, as when the computer sleeps"); }
    if (match % 10 === 1 && round === 1) {
      await crowd.evaluate(() => { document.querySelector("#board").style.display = "none"; });
      await crowd.waitForTimeout(500);
      await crowd.evaluate(() => { document.querySelector("#board").style.display = ""; });
      note("crowd window shrunk to nothing and restored mid-match");
    }
    if (round === 5) {
      const hint = await game.innerText("#message");
      if (posted) duels.faced++;
      expect(posted ? /^Last call, with (Sprint|Feint)\. /.test(hint) && hint.endsWith(` ${posted.by} posted 2 guards in lane ${posted.lane}.`) : !/posted/.test(hint), `match ${match}: guards should be ${JSON.stringify(posted)}, game says "${hint}"`);
    }
    let stubborn = false;
    const before = await game.innerText("#score");
    const guard = round === 5 && posted && expected?.some((entry) => entry.row.startsWith(`${posted.by} `)) ? posted.by : null;
    const credited = guard && await credit(guard);
    if (match % 20 === 11 && round === 4) note("clock allowed to run out"); else {
      // Every fourth match walks into the guards with the play of the last call, so stops are exercised too.
      stubborn = round === 5 && posted && match % 4 === 0;
      const keys = stubborn ? [/Feint/.test(await game.innerText(".play:not(:disabled)")) ? "w" : "q", String(posted.lane)] : await styles[style](round);
      for (const pressed of keys) await game.keyboard.press(pressed);
      await game.keyboard.press("2"); await game.keyboard.press("3");
    }
    await phase("resolve", 20000);
    await game.waitForFunction(() => !/go!$/.test(document.querySelector("#message").textContent), null, { timeout: 6000 });
    const said = await game.innerText("#message");
    const heard = Date.now();
    const held = /guards held!/.test(said);
    const detour = /Without .* 2 guards, lane \d paid \d+ more/.test(said);
    if (stubborn) expect(held, `match ${match}: walked into the guards, but the game says "${said}"`);
    if (held) duels.stopped++;
    if (detour) duels.detoured++;
    if (guard) {
      duels.credited += held || detour ? 1 : 0;
      const now = await credit(guard);
      expect(now[0] === credited[0] + (held ? 1 : 0) && now[1] === credited[1] + (detour ? 1 : 0), `match ${match}: ${guard} went from ${credited} to ${now} (stops, detours) after "${said}"`);
    }
    if (/^Beat .* guards!/.test(said)) duels.beaten++;
    await crowd.waitForFunction((line) => { const cue = document.querySelector("#cue").textContent.replace(/ \+\d+$/, ""); return cue && line.startsWith(cue); }, said, { timeout: 1500 })
      .then(() => sync.push(Date.now() - heard)).catch(async () => expect(false, `match ${match} call ${round + 1}: game says "${said}", crowd says "${await crowd.innerText("#cue")}"`));
    const pips = await game.locator("#pips li.won, #pips li.lost").count();
    expect(pips === round + 1, `match ${match} call ${round + 1}: ${pips} calls counted, score ${before}`);
  }
  if (!interrupted) {
    await phase("trap");
    if (match % 8 === 0) { note("nobody posted guards before the clock ran out"); posted = null; } else {
      const pays = await board(await game.innerText("#theirs"));
      const lane = match % 2 ? pays.indexOf(Math.max(...pays)) + 1 : (match % 3) + 1;
      await game.waitForTimeout(400);
      await game.keyboard.press(String(lane)); await game.keyboard.press(String((lane % 3) + 1));
      posted = { lane, by: "The last player" };
      const verdict = await game.innerText("#message");
      if (match % 2) expect(/^Good read/.test(verdict), `match ${match}: guarding their best lane was called "${verdict}"`);
      await crowd.waitForFunction((n) => document.querySelector("#cue").textContent === `Lane ${n} is guarded!`, lane, { timeout: 1500 }).catch(() => expect(false, `match ${match}: crowd missed the guards`));
    }
    await phase("result");
    const rating = Number(await game.innerText("#rating"));
    if (match === 25) { await game.evaluate((k) => localStorage.setItem(k, "{broken"), key()); expected = null; note("saved scores overwritten with garbage"); }
    if (match === 40) { await game.evaluate((k) => { const rows = JSON.parse(localStorage.getItem(k)); rows.push({ name: 5, rating: "x" }, null); localStorage.setItem(k, JSON.stringify(rows)); }, key()); note("two damaged rows added to saved scores"); }
    if (await game.locator("#entry.open").count()) {
      const name = String.fromCharCode(65 + (match % 26)) + "Q" + String.fromCharCode(65 + ((match * 7) % 26));
      await game.keyboard.type(name); await game.keyboard.press("Enter");
      await game.waitForFunction(() => document.querySelector("#saved").textContent !== "");
      if (posted) posted.by = name;
      if (expected === null) expected = (await stored()).filter((row) => row !== `${name} ${rating}`).map((row) => ({ row, rating: Number(row.split(" ")[1]) }));
      expected = [...expected, { row: `${name} ${rating}`, rating }].sort((a, b) => b.rating - a.rating).slice(0, 10);
    }
    if (expected) {
      const want = expected.map((entry) => entry.row).join();
      await game.waitForTimeout(150);
      const shown = (await crowdRows()).join();
      expect(shown === want, `match ${match}: crowd shows ${shown}, expected ${want}`);
      if (match !== 40) expect((await stored()).join() === want, `match ${match}: stored scores differ`);
    }
    if (match % 6 === 0) {
      const since = await game.evaluate(() => performance.now());
      await phase("attract", 15000);
      resets.push(Math.round((await game.evaluate(() => performance.now())) - since));
    }
  }
  delay.push(...await game.evaluate(() => __probe.delay.splice(0)));
  const row = { match, minutes: +((Date.now() - started) / 60000).toFixed(1), style, interrupted, game: await memory(game), crowd: await memory(crowd) };
  rows.push(row);
  console.log(JSON.stringify(row));
  if (match % 20 === 0) { await game.screenshot({ path: join(out, `game-${match}.png`) }); await crowd.screenshot({ path: join(out, `crowd-${match}.png`) }); }
}
delay.sort((a, b) => a - b);
sync.sort((a, b) => a - b);
const summary = {
  matches: rows.length, minutes: rows.at(-1).minutes, problems, events, duels, autoResetMs: resets,
  tapToResponseMs: { calls: delay.length, middle: Math.round(delay[delay.length >> 1]), worst: Math.round(delay.at(-1)) },
  crowdAgreesMs: { calls: sync.length, middle: sync[sync.length >> 1], worst: sync.at(-1) },
};
console.log(JSON.stringify(summary, null, 1));
await writeFile(join(out, "soak.json"), JSON.stringify({ summary, rows }, null, 1));
await browser.close();
server.close();
process.exit(problems.length ? 1 : 0);
