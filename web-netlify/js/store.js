import { firebaseConfig, isFirebaseConfigured } from "./firebaseConfig.js";
import { SAMPLE_OPPONENTS } from "./models.js";

const FB = "https://www.gstatic.com/firebasejs/10.12.2";
export const DEFAULT_PROFILE = { playerLevel: 40, playerSkillScore: 55, preMatchActive: false, lockedId: null };

export const normalizeCode = (c) => (c || "").trim().toLowerCase().replace(/[^a-z0-9_-]/g, "").slice(0, 40);
export const isValidCode = (c) => /^[a-z0-9_-]{6,40}$/.test(c);

/** Mengembalikan store cloud (Firestore) bila siap, selain itu store lokal (demo). */
export async function createStore(code, onError = () => {}) {
  if (!code) return createLocalStore("Mode lokal: isi kode sinkron untuk memakai cloud.");
  if (!isFirebaseConfigured()) {
    return createLocalStore("Mode demo: firebaseConfig.js belum diisi, data tersimpan di browser ini.");
  }
  try {
    return await Promise.race([
      createCloudStore(code, onError),
      new Promise((_, rej) => setTimeout(() => rej(new Error("waktu habis")), 12000))
    ]);
  } catch (e) {
    return createLocalStore("Gagal terhubung ke Firebase (" + (e.message || e) + "). Memakai mode lokal.");
  }
}

function createLocalStore(note) {
  const KEY = "allonline-prematch-local";
  const load = () => {
    try {
      const d = JSON.parse(localStorage.getItem(KEY));
      if (d && d.opponents) return d;
    } catch { /* abaikan */ }
    return { opponents: SAMPLE_OPPONENTS, profile: { ...DEFAULT_PROFILE }, matches: [] };
  };
  let data = load();
  const subs = { opponents: new Set(), profile: new Set(), matches: new Set() };
  const emit = (k) => subs[k].forEach((cb) => cb(data[k]));
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(data)); } catch { /* abaikan */ } };
  const sub = (k) => (cb) => { subs[k].add(cb); cb(data[k]); return () => subs[k].delete(cb); };
  window.addEventListener("storage", (e) => {
    if (e.key === KEY) { data = load(); Object.keys(subs).forEach(emit); }
  });
  return {
    mode: "local",
    note,
    onOpponents: sub("opponents"),
    onProfile: sub("profile"),
    onMatches: sub("matches"),
    async addOpponent(o) {
      data.opponents = [...data.opponents, { ...o, id: o.id || "l" + Date.now().toString(36) }];
      save(); emit("opponents");
    },
    async saveProfile(p) {
      data.profile = { ...data.profile, ...p };
      save(); emit("profile");
    },
    async addMatch(m) {
      data.matches = [{ ...m, id: "m" + Date.now().toString(36) }, ...data.matches].slice(0, 30);
      save(); emit("matches");
    }
  };
}

async function createCloudStore(code, onError) {
  const [{ initializeApp, getApps, getApp }, fs] = await Promise.all([
    import(`${FB}/firebase-app.js`),
    import(`${FB}/firebase-firestore.js`)
  ]);
  const app = getApps().length ? getApp() : initializeApp(firebaseConfig);
  const db = fs.getFirestore(app);
  const col = (name) => fs.collection(db, "syncSpaces", code, name);
  const profileRef = fs.doc(db, "syncSpaces", code, "meta", "profile");
  const fail = (e) => onError(e);

  // Isi data contoh sekali saja (id tetap, jadi aman bila dua klien membuka bersamaan).
  const first = await fs.getDocs(fs.query(col("opponents"), fs.limit(1)));
  if (first.empty) {
    const batch = fs.writeBatch(db);
    SAMPLE_OPPONENTS.forEach((o) => batch.set(fs.doc(col("opponents"), o.id), o));
    await batch.commit();
  }

  return {
    mode: "cloud",
    note: `Tersinkron ke Firebase dengan kode "${code}". Pakai kode yang sama di aplikasi Android.`,
    onOpponents: (cb) =>
      fs.onSnapshot(col("opponents"), (s) => cb(s.docs.map((d) => ({ ...d.data(), id: d.id }))), fail),
    onProfile: (cb) =>
      fs.onSnapshot(profileRef, (s) => cb({ ...DEFAULT_PROFILE, ...(s.exists() ? s.data() : {}) }), fail),
    onMatches: (cb) =>
      fs.onSnapshot(
        fs.query(col("matches"), fs.orderBy("createdAt", "desc"), fs.limit(30)),
        (s) => cb(s.docs.map((d) => ({ ...d.data(), id: d.id }))),
        fail
      ),
    async addOpponent(o) {
      const ref = fs.doc(col("opponents"));
      await fs.setDoc(ref, { ...o, id: ref.id });
    },
    async saveProfile(p) {
      await fs.setDoc(profileRef, { ...p, updatedAt: Date.now() }, { merge: true });
    },
    async addMatch(m) {
      const { id, ...rest } = m;
      await fs.addDoc(col("matches"), rest);
    }
  };
}
