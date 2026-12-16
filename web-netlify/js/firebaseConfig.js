// Konfigurasi Web App Firebase (project: room-wangi-ab2b4).
// Kunci API web Firebase memang bukan rahasia; keamanan data diatur oleh firestore.rules.
export const firebaseConfig = {
  apiKey: "AIzaSyDv6eAdzjHA0NMsDAmeYifHRwZIqTDS4qQ",
  authDomain: "room-wangi-ab2b4.firebaseapp.com",
  projectId: "room-wangi-ab2b4",
  storageBucket: "room-wangi-ab2b4.firebasestorage.app",
  messagingSenderId: "531341301528",
  appId: "1:531341301528:web:dbd5d1f243dc5c2da2b06d"
};

export function isFirebaseConfigured() {
  return Object.values(firebaseConfig).every(
    (v) => typeof v === "string" && v.length > 0 && !v.includes("ISI_")
  );
}
