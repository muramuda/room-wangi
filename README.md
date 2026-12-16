# AllOnline Pre-Match Selector (Web PWA + Android + Firebase)

Pre-Match Target & Bot Selector + Match Tracker. Aplikasi pendamping: memilih dan mengunci
bot/lawan di bawah level Anda sebelum bermain, lalu mencatat hasil pertandingan.
Tidak terhubung ke server atau matchmaking game mana pun dan tidak memodifikasi game lain.

```
.
├── web-netlify/        PWA statis (di-host Netlify)
├── android-app/        Kotlin + Jetpack Compose
├── firestore.rules     Security Rules (uji coba)
├── firebase.json       untuk `firebase deploy --only firestore:rules`
└── .github/workflows/deploy.yml   CI: cek web + build APK
```

Kedua klien memakai database yang sama: `syncSpaces/{kode-sinkron}/{opponents|meta/profile|matches}`.
Masukkan **kode sinkron** yang sama di web dan Android, maka profil, status mode, lawan terkunci,
daftar lawan, dan riwayat pertandingan tersinkron real-time. Tanpa konfigurasi Firebase atau tanpa
kode, kedua klien tetap jalan di mode lokal/demo.

## 1. Siapkan Firebase
1. Firebase Console > buat project > **Build > Firestore Database** > Create database.
2. Tab **Rules**: tempel isi `firestore.rules` > Publish
   (atau `firebase deploy --only firestore:rules`).
3. **Project settings > Your apps**:
   - Tambah **Web app**, salin konfigurasinya ke `web-netlify/js/firebaseConfig.js`.
   - Tambah **Android app** dengan package `id.allonline.prematch`, unduh `google-services.json`,
     taruh di `android-app/app/`.

## 2. GitHub dan Netlify
1. Push seluruh folder ini ke repositori GitHub.
2. Netlify > **Add new site > Import from Git** > pilih repositori.
3. Isi **Base directory** = `web-netlify`, Build command kosong atau biarkan dari `netlify.toml`,
   **Publish directory** = `.` (sudah diatur di `netlify.toml`).
4. Setiap push ke GitHub akan otomatis dideploy. Buka situsnya di Chrome Android > menu >
   **Pasang aplikasi** (atau tombol "Pasang Aplikasi di HP").
5. Firebase Console > **Authentication > Settings > Authorized domains**: tambahkan domain Netlify
   bila nanti Anda memakai Authentication.

## 3. Android
Buka `android-app/` di Android Studio (JDK 17), sync, lalu Run. APK juga dibangun otomatis oleh
GitHub Actions (artifact `app-debug-apk`).

## Catatan keamanan
Rules saat ini untuk **pengujian**: siapa pun yang tahu kode sinkron bisa membaca/menulis ruang itu.
Gunakan kode acak yang panjang dan jangan simpan data pribadi. Untuk produksi, aktifkan Firebase
Authentication dan batasi akses dengan `request.auth.uid`.
