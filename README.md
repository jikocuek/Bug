# BBHunter (Android)

Asisten bug bounty non-intrusif: header, cookie, CORS, TLS, file terekspos, metode HTTP, recon subdomain pasif.
Hanya memindai target yang ada di scope. Gunakan hanya pada aset yang kamu punya izin tertulis.

## Build via GitHub
1. Buat repo baru di GitHub, upload semua isi folder ini (termasuk `.github`).
2. Buka tab **Actions** -> workflow **Build APK** jalan otomatis (atau **Run workflow**).
3. Selesai (±5 menit) -> buka run -> **Artifacts** -> unduh `BBHunter-APK` -> ekstrak -> `BBHunter.apk`.
4. Rilis otomatis: `git tag v1.0 && git push --tags` -> APK muncul di halaman Releases.

Build lokal (opsional): Gradle 8.9 + JDK 17 + Android SDK 34 -> `gradle assembleDebug`.
