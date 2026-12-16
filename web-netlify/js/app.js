import {
  ALL_GAMES, GENRES, TIERS, COMPARE_LABEL, compare, tierForSkill, filterOpponents, pickBest
} from "./models.js";
import { createStore, normalizeCode, isValidCode, DEFAULT_PROFILE } from "./store.js";
import { DEFAULT_SYNC_CODE } from "./firebaseConfig.js";

const $ = (id) => document.getElementById(id);
const esc = (s) =>
  String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const SYNC_KEY = "allonline-sync-code";

const state = {
  opponents: [],
  matches: [],
  profile: { ...DEFAULT_PROFILE },
  f: { game: ALL_GAMES, onlyBots: false, skillBelow: false, levelBelow: false, newOnly: false, maxLevel: 100, tiers: new Set() },
  store: null,
  unsubs: []
};

const me = () => ({ level: state.profile.playerLevel, skill: state.profile.playerSkillScore });
const lockedOpp = () => state.opponents.find((x) => x.id === state.profile.lockedId) || null;
const gameTitles = () => [...new Set(state.opponents.map((x) => x.gameTitle))].sort();

function toast(msg) {
  const t = $("toast");
  t.textContent = msg;
  t.classList.add("show");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => t.classList.remove("show"), 3200);
}

async function run(promise) {
  try { await promise; } catch (e) { toast("Gagal menyimpan: " + (e.message || e)); }
}

/* ---------- render ---------- */
function setValue(el, v) { if (document.activeElement !== el) el.value = v; }

function renderControls() {
  const p = state.profile, f = state.f;
  $("activeSwitch").checked = !!p.preMatchActive;
  setValue($("levelRange"), p.playerLevel);
  setValue($("skillRange"), p.playerSkillScore);
  $("levelOut").textContent = p.playerLevel;
  $("skillOut").textContent = `${p.playerSkillScore} (tier ${tierForSkill(p.playerSkillScore)})`;
  $("fBots").checked = f.onlyBots;
  $("fSkill").checked = f.skillBelow;
  $("fLevel").checked = f.levelBelow;
  $("fNew").checked = f.newOnly;
  setValue($("maxLevel"), f.maxLevel);
  $("maxOut").textContent = f.maxLevel;
}

function renderStatus() {
  const p = state.profile, lk = lockedOpp();
  $("statusBody").innerHTML =
    `<p>Mode: <strong>${p.preMatchActive ? "AKTIF" : "Nonaktif"}</strong></p>` +
    `<p>Profil: level ${p.playerLevel}, skill ${p.playerSkillScore}, tier ${tierForSkill(p.playerSkillScore)}</p>` +
    (lk
      ? `<p>Lawan terkunci: <strong>${esc(lk.name)}</strong> (${esc(lk.gameTitle)}), ${lk.isBot ? "Bot" : "Pemain"}, level ${lk.level}, skill ${lk.skillScore}, tier ${esc(lk.tier)}</p>`
      : "<p>Lawan terkunci: belum ada</p>");
  $("lockedActions").hidden = !lk;
}

function renderChips() {
  $("gameChips").innerHTML = [ALL_GAMES, ...gameTitles()]
    .map((g) => `<button type="button" class="chip" data-game="${esc(g)}" aria-pressed="${state.f.game === g}">${esc(g)}</button>`)
    .join("");
  $("tierChips").innerHTML = TIERS
    .map((t) => `<button type="button" class="chip" data-tier="${esc(t)}" aria-pressed="${state.f.tiers.has(t)}">${esc(t)}</button>`)
    .join("");
  $("gameList").innerHTML = gameTitles().map((g) => `<option value="${esc(g)}">`).join("");
}

function oppCard(x) {
  const p = state.profile;
  const sc = compare(x.skillScore, p.playerSkillScore);
  const lc = compare(x.level, p.playerLevel);
  const isLocked = x.id === p.lockedId;
  return `<article class="opp${isLocked ? " locked" : ""}">
    <div class="opp-head"><h3>${esc(x.name)}</h3>
      ${x.isBot ? '<span class="tag bot">Bot</span>' : ""}
      ${x.isNewPlayer ? '<span class="tag new">Baru main</span>' : ""}</div>
    <p class="muted">${esc(x.gameTitle)} - ${esc(x.onlineGenre)}</p>
    <p>Tier ${esc(x.tier)}</p>
    <p class="cmp ${lc}">Level ${x.level}: ${COMPARE_LABEL[lc]}</p>
    <p class="cmp ${sc}">Skill ${x.skillScore}: ${COMPARE_LABEL[sc]}</p>
    ${x.notes ? `<p class="muted">Catatan: ${esc(x.notes)}</p>` : ""}
    <button type="button" class="${isLocked ? "ghost" : "primary"}" data-${isLocked ? "unlock" : "lock"}="${esc(x.id)}">
      ${isLocked ? "Terkunci - Lepas" : "Kunci Lawan Ini"}</button></article>`;
}

function renderList() {
  const list = filterOpponents(state.opponents, state.f, me());
  $("listTitle").textContent = `Kandidat lawan / bot (${list.length})`;
  $("list").innerHTML = list.length
    ? list.map(oppCard).join("")
    : '<p class="muted">Tidak ada kandidat. Longgarkan filter atau tambah lawan/bot baru.</p>';
}

function renderHistory() {
  $("history").innerHTML = state.matches.length
    ? state.matches.slice(0, 10).map((m) =>
        `<div class="log"><strong class="${m.result === "Menang" ? "win" : "lose"}">${esc(m.result)}</strong>
         vs ${esc(m.opponentName)} (${esc(m.gameTitle)})
         <span class="muted">${new Date(m.createdAt).toLocaleString("id-ID")}</span>
         ${m.notes ? `<br><span class="muted">${esc(m.notes)}</span>` : ""}</div>`).join("")
    : '<p class="muted">Belum ada catatan. Kunci lawan, main, lalu catat hasilnya.</p>';
}

function render() { renderControls(); renderStatus(); renderChips(); renderList(); }

/* ---------- aksi ---------- */
async function connect(raw) {
  const code = normalizeCode(raw) || DEFAULT_SYNC_CODE;
  if (code && !isValidCode(code)) { toast("Kode sinkron 6-40 karakter: huruf kecil, angka, - atau _"); return; }
  state.unsubs.forEach((u) => u());
  state.unsubs = [];
  state.opponents = []; state.matches = []; render(); renderHistory();
  $("syncInfo").textContent = "Menghubungkan...";
  state.store = await createStore(code, (e) => toast("Firestore: " + e.message));
  try { localStorage.setItem(SYNC_KEY, code); } catch { /* abaikan */ }
  $("syncCode").value = code;
  state.unsubs = [
    state.store.onOpponents((o) => { state.opponents = o; render(); }),
    state.store.onProfile((p) => { state.profile = { ...DEFAULT_PROFILE, ...p }; render(); }),
    state.store.onMatches((m) => { state.matches = m; renderHistory(); })
  ];
  const cloud = state.store.mode === "cloud";
  $("modeBadge").textContent = cloud ? "Cloud tersinkron" : "Gagal terhubung";
  $("modeBadge").className = "badge " + (cloud ? "cloud" : "local");
  $("syncInfo").textContent = state.store.note;
}

const saveProfile = (patch) => run(state.store.saveProfile(patch));

function lock(id) {
  if (!state.profile.preMatchActive) { toast("Aktifkan mode sebelum main online terlebih dahulu"); return; }
  state.profile.lockedId = id; render();
  saveProfile({ lockedId: id });
  toast("Lawan dikunci untuk sesi berikutnya");
}

function unlock() {
  state.profile.lockedId = null; render();
  saveProfile({ lockedId: null });
}

function autoPick() {
  if (!state.profile.preMatchActive) { toast("Aktifkan mode sebelum main online terlebih dahulu"); return; }
  const best = pickBest(state.opponents, state.f, me());
  if (!best) { toast("Tidak ada kandidat di bawah profil Anda untuk pilihan ini"); return; }
  lock(best.id);
  toast("Terpilih otomatis: " + best.name);
}

function logMatch(result) {
  const lk = lockedOpp();
  if (!lk) return;
  run(state.store.addMatch({
    opponentId: lk.id, opponentName: lk.name, gameTitle: lk.gameTitle,
    result, notes: $("matchNotes").value.trim().slice(0, 200), createdAt: Date.now()
  }));
  $("matchNotes").value = "";
  toast("Pertandingan dicatat: " + result);
}

/* ---------- event ---------- */
function bind() {
  $("activeSwitch").addEventListener("change", (e) => {
    const on = e.target.checked;
    state.profile.preMatchActive = on;
    if (!on) state.profile.lockedId = null;
    render();
    saveProfile({ preMatchActive: on, lockedId: on ? state.profile.lockedId : null });
    toast(on ? "Mode sebelum main online aktif" : "Mode nonaktif, kunci lawan dilepas");
  });

  $("levelRange").addEventListener("input", (e) => { state.profile.playerLevel = +e.target.value; render(); });
  $("levelRange").addEventListener("change", () => saveProfile({ playerLevel: state.profile.playerLevel }));
  $("skillRange").addEventListener("input", (e) => { state.profile.playerSkillScore = +e.target.value; render(); });
  $("skillRange").addEventListener("change", () => saveProfile({ playerSkillScore: state.profile.playerSkillScore }));

  $("fBots").addEventListener("change", (e) => { state.f.onlyBots = e.target.checked; renderList(); });
  $("fSkill").addEventListener("change", (e) => { state.f.skillBelow = e.target.checked; renderList(); });
  $("fLevel").addEventListener("change", (e) => { state.f.levelBelow = e.target.checked; renderList(); });
  $("fNew").addEventListener("change", (e) => { state.f.newOnly = e.target.checked; renderList(); });
  $("maxLevel").addEventListener("input", (e) => { state.f.maxLevel = +e.target.value; $("maxOut").textContent = e.target.value; renderList(); });
  $("resetFilters").addEventListener("click", () => {
    Object.assign(state.f, { onlyBots: false, skillBelow: false, levelBelow: false, newOnly: false, maxLevel: 100 });
    state.f.tiers.clear(); render();
  });

  $("gameChips").addEventListener("click", (e) => {
    const b = e.target.closest("[data-game]");
    if (b) { state.f.game = b.dataset.game; renderChips(); renderList(); }
  });
  $("tierChips").addEventListener("click", (e) => {
    const b = e.target.closest("[data-tier]");
    if (!b) return;
    const t = b.dataset.tier;
    state.f.tiers.has(t) ? state.f.tiers.delete(t) : state.f.tiers.add(t);
    renderChips(); renderList();
  });
  $("list").addEventListener("click", (e) => {
    const l = e.target.closest("[data-lock]"), u = e.target.closest("[data-unlock]");
    if (l) lock(l.dataset.lock);
    if (u) unlock();
  });

  $("autoPick").addEventListener("click", autoPick);
  $("unlockBtn").addEventListener("click", unlock);
  $("winBtn").addEventListener("click", () => logMatch("Menang"));
  $("loseBtn").addEventListener("click", () => logMatch("Kalah"));

  $("syncForm").addEventListener("submit", (e) => { e.preventDefault(); connect($("syncCode").value); });
  $("genCode").addEventListener("click", () => {
    const bytes = crypto.getRandomValues(new Uint8Array(8));
    $("syncCode").value = "pm-" + [...bytes].map((b) => b.toString(36).padStart(2, "0")).join("").slice(0, 12);
  });

  $("fGenre").innerHTML = GENRES.map((g) => `<option>${esc(g)}</option>`).join("");
  $("fGame").addEventListener("change", (e) => {
    const hit = state.opponents.find((x) => x.gameTitle.toLowerCase() === e.target.value.trim().toLowerCase());
    if (hit) $("fGenre").value = hit.onlineGenre;
  });
  const formOut = () => {
    $("lvlOut").textContent = $("fLevel2").value;
    $("skOut").textContent = `${$("fSkill2").value} (tier otomatis ${tierForSkill(+$("fSkill2").value)})`;
  };
  $("fLevel2").addEventListener("input", formOut);
  $("fSkill2").addEventListener("input", formOut);
  formOut();

  $("addForm").addEventListener("submit", (e) => {
    e.preventDefault();
    const name = $("fName").value.trim(), game = $("fGame").value.trim();
    if (!name || !game) { toast("Nama dan game online wajib diisi"); return; }
    const skill = +$("fSkill2").value;
    const known = state.opponents.find((x) => x.gameTitle.toLowerCase() === game.toLowerCase());
    run(state.store.addOpponent({
      id: "", name, gameTitle: game, onlineGenre: known ? known.onlineGenre : $("fGenre").value,
      isBot: $("fBot").checked, level: +$("fLevel2").value, skillScore: skill,
      isNewPlayer: $("fNewP").checked, tier: tierForSkill(skill),
      notes: $("fNotes").value.trim().slice(0, 200), createdAt: Date.now()
    }));
    toast(`${name} ditambahkan ke ${game}`);
    $("fName").value = ""; $("fNotes").value = "";
    $("fBot").checked = false; $("fNewP").checked = false;
  });

  let deferred = null;
  window.addEventListener("beforeinstallprompt", (e) => { e.preventDefault(); deferred = e; $("installBtn").hidden = false; });
  $("installBtn").addEventListener("click", async () => {
    if (!deferred) return;
    deferred.prompt(); await deferred.userChoice; deferred = null; $("installBtn").hidden = true;
  });
}

bind();
renderHistory();
let saved = "";
try { saved = localStorage.getItem(SYNC_KEY) || ""; } catch { /* abaikan */ }
connect(saved);
if ("serviceWorker" in navigator) navigator.serviceWorker.register("sw.js").catch(() => {});
