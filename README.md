KameraKu — README

Fitur:
- Preview live (PreviewView via AndroidView)
- Ambil Foto -> simpan ke MediaStore (DCIM/Camera)
- Toggle Torch (torch/flash)
- Switch kamera depan/belakang
- Thumbnail hasil terakhir

Alur izin:
1. App meminta CAMERA permission saat pertama kali dijalankan (runtime permission).
2. UI menonaktifkan fungsi kamera sampai permission diberikan.
3. Jika user menolak, tampilkan rationale / arahkan ke Settings.

MediaStore & Penyimpanan:
- Foto disimpan via MediaStore (RELATIVE_PATH = "DCIM/Camera"), sehingga tidak perlu WRITE_EXTERNAL_STORAGE.
- Setelah `takePicture()` berhasil, callback `onImageSaved` mengembalikan URI hasil simpan.

Rotasi & EXIF:
- Pastikan set `imageCapture.targetRotation = previewView.display?.rotation` sebelum ambil foto bila kamu ingin EXIF orientation yang benar.
- Uji berbagai orientasi perangkat (0°, 90°, 180°, 270°) untuk memastikan foto tampil benar di gallery.

Catatan troubleshooting:
- Jika `contentResolver.insert()` mengembalikan null, coba ganti RELATIVE_PATH atau tambahkan trailing slash.
- Jika preview hitam pada emulator, gunakan perangkat fisik.
- Lihat logcat pada tag "CameraKu" untuk error saving image.

Referensi:
- Modul praktikum CameraX: /mnt/data/cdfd9294-eca2-4c08-9223-296c04a00b5f.pdf
