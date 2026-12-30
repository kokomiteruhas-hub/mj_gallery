# Changes in this fork

Fork of [mudlej/mj_gallery](https://github.com/mudlej/mj_gallery) (GPL-3.0-or-later), based on commit `f10b0d0`.

## 2026-12-29

- Thumbnail (preview) disk cache limit lowered from 250 MB to 70 MB. The limit covers this cache only, not other temporary files.

## 2026-12-30 — My Album, khusus gambar

- Nama aplikasi: My Album. Folder salinan hasil edit: `Pictures/My Album/`.
- Dihapus: pemutar video, editor video, ekspor/pembersih metadata video, pengaturan video,
  library Media3 dan coil-video, izin `READ_MEDIA_VIDEO`, teks layar yang menyebut video, tes video.
- Dipertahankan: GIF/WebP animasi beserta editornya (termasuk trim), Memories, skema database
  (tanpa migrasi; kolom video dibiarkan agar data lama aman).
- Video tidak dipindai karena aksesnya selalu dianggap ditolak; file video di HP tidak disentuh.
- `build-apk.sh`: APK arm64 saja.
