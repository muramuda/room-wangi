import { firebaseConfig, isFirebaseConfigured } from "./firebaseConfig.js";
import { SAMPLE_OPPONENTS } from "./models.js";

const FB = "https://www.gstatic.com/firebasejs/10.12.2";
export const DEFAULT_PROFILE = { playerLevel: 40, playerSkillScore: 55, preMatchActive: false, lockedId: null };

export const normalizeCode = (c) => (c || "").trim().toLowerCase().replace(/[^a-z0-9_-]/g, "").slice(0, 40);
export const isValidCode = (c) => /^[a-z0-9_-]{6,40}$/.test(c);

/** Selalu cloud (Firestore). Bila gagal, mengembalikan store "error" dengan pesan yang jelas. */
export async function createStore(code, onError = () => {}) {
  if (!isFirebaseConfigured()) {
    return createErrorStore("firebaseConfig.js belum diisi dengan konfigurasi Firebase.");
  }
  try {
    return await Promise.race([
      createCloudStore(code, onError),
      new Promise((_, rej) => setTimeout(() => rej(new Error("waktu habis")), 12000))
    ]);
  } catch (e) {
    return createErrorStore(
      "Gagal terhubung ke Firebase (" + (e.message || e) + "). Pastikan Firestore sudah dibuat " +
      "dan rules sudah di-Publish, lalu klik Hubungkan lagi."
    );
  }
}

function createErrorStore(note) {
  const none = () => () => {};
  const fail = async () => { throw new Error(note); };
  return {
    mode: "error", note,
    onOpponents: none, onProfile: none, onMatches: none,
    addOpponent: fail, saveProfile: fail, addMatch: fail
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

  // Isi daftar bot/lawan awal sekali saja (id tetap, aman bila dua klien membuka bersamaan).
  const first = await fs.getDocs(fs.query(col("opponents"), fs.limit(1)));
  if (first.empty) {
    const batch = fs.writeBatch(db);
    SAMPLE_OPPONENTS.forEach((o) => batch.set(fs.doc(col("opponents"), o.id), o));
    await batch.commit();
  }

  return {
    mode: "cloud",
    note: `Tersinkron ke Firebase dengan kode "${code}". Android memakai kode yang sama.`,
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
