# Panduan Deploy Backend Supabase — 勉強 Shiro!

Panduan lengkap untuk menjalankan **勉強 Shiro!** secara mandiri (standalone APK / rilis GitHub) menggunakan **Supabase** dan **Supabase Edge Functions** — tanpa ketergantungan AI Studio atau Firebase.

---

## Arsitektur Secret & Keamanan

| Secret / Konfigurasi | Lokasi Penyimpanan | Fungsi |
|---|---|---|
| `SUPABASE_URL` | `.env` / GitHub Secrets **atau** langsung di halaman **Account** dalam aplikasi | Endpoint project Supabase |
| `SUPABASE_ANON_KEY` (Publishable Key) | `.env` / GitHub Secrets **atau** langsung di halaman **Account** dalam aplikasi | Kunci publik klien (`anon` / `sb_publishable_...`) |
| `GOOGLE_WEB_CLIENT_ID` *(opsional)* | `.env` / GitHub Secrets **atau** halaman **Account** (untuk native Credential Manager) | Google Sign-In native di Android (jika kosong, otomatis pakai browser OAuth) |
| `GEMINI_API_KEY` | **Supabase Secrets saja** (`supabase secrets set`) | Dipakai Edge Function `gemini-live-token` (Speak) & `text-analysis` |
| `GITHUB_TOKEN` | **Supabase Secrets saja** (`supabase secrets set`) | Personal Access Token GitHub (`Contents: Read`) untuk repo privat materi Grammar |
| `GITHUB_REPO` / `GITHUB_GRAMMAR_CATALOG_URL` | **Supabase Secrets saja** (`supabase secrets set`) | Lokasi repo privat & `catalog.json` untuk materi Grammar |
| `DAILY_LIVE_LIMIT` *(opsional, default `20`)* | **Supabase Secrets** | Batas sesi Gemini Live Voice Chat per user per hari (UTC) |
| `DAILY_ANALYSIS_LIMIT` *(opsional, default `40`)* | **Supabase Secrets** | Batas permintaan Cloud Text Analysis per user per hari (UTC) |

> **Penting:** `GEMINI_API_KEY` dan `GITHUB_TOKEN` tidak pernah masuk ke dalam APK Android. Semua panggilan dikawal oleh Supabase Edge Functions, dengan validasi **user login JWT** + **kuota harian per user** di Postgres untuk fitur Gemini AI, dan cache katalog Grammar terenkripsi **Android Keystore AES-256-GCM** di perangkat pengguna.

---

## Langkah 1 — Siapkan Project Supabase & Install CLI

1. Buat project baru di [Supabase Dashboard](https://supabase.com/dashboard).
2. Install Supabase CLI & login:
   ```bash
   npm install -g supabase
   supabase login
   supabase link --project-ref <PROJECT_REF_ANDA>
   ```
   *(Anda bisa melihat `<PROJECT_REF_ANDA>` pada URL Dashboard Supabase: `https://supabase.com/dashboard/project/<PROJECT_REF_ANDA>`.)*

---

## Langkah 2 — Jalankan Migrasi Database & Storage

File migrasi berada di `supabase/migrations/001_shiro_backend.sql`, berisi:
- Tabel `public.user_profiles` + RLS & trigger otomatis saat user daftar
- Tabel `public.user_study_snapshots` + RLS (siap untuk ekspansi cloud sync berbasis DB)
- Tabel `public.user_ai_usage` + RLS & fungsi RPC atomik `public.consume_ai_quota(...)`
- Bucket Storage privat `user-backups` + RLS agar setiap user hanya bisa membaca/menulis foldernya sendiri (`<user_id>/backup.zip`)

Jalankan migrasi via CLI:
```bash
supabase db push
```
*(Atau salin isi `supabase/migrations/001_shiro_backend.sql` dan jalankan di **Supabase Dashboard -> SQL Editor**.)*

---

## Langkah 3 — Aktifkan Google Sign-In di Supabase Auth

1. Buka **Supabase Dashboard -> Authentication -> Providers -> Google**, lalu aktifkan (**Enable**).
2. Masukkan **Client ID** & **Client Secret** dari Google Cloud Console (OAuth 2.0 Web Application).
3. Pada **Google Cloud Console -> Authorized redirect URIs**, tambahkan:
   ```text
   https://<PROJECT_REF_ANDA>.supabase.co/auth/v1/callback
   ```
4. Pada **Supabase Dashboard -> Authentication -> URL Configuration -> Redirect URLs**, tambahkan deep link Android aplikasi:
   ```text
   kanji-dojo://supabase-auth
   ```
5. *(Opsional untuk login native satu ketukan di Android)*:
   Tambahkan OAuth 2.0 Android Client ID di Google Cloud dengan package name `ua.syt0r.kanji.fdroid` (atau `ua.syt0r.kanji`) + SHA-1 keystore Anda, dan gunakan **Web Client ID** sebagai `GOOGLE_WEB_CLIENT_ID`. Jika tidak diisi, tombol **Continue with Google** akan otomatis memakai alur OAuth browser yang kembali ke `kanji-dojo://supabase-auth`.

---

## Langkah 4 — Set Supabase Secrets

Set secret di server Supabase (ganti nilai placeholder sesuai konfigurasi Anda):

```bash
supabase secrets set \
  GEMINI_API_KEY="AIzaSy..." \
  GITHUB_TOKEN="github_pat_..." \
  GITHUB_REPO="username-atau-org/nama-repo-privat-grammar" \
  DAILY_LIVE_LIMIT="20" \
  DAILY_ANALYSIS_LIMIT="40"
```

Atau jika file katalog berada di subfolder/branch khusus, gunakan `GITHUB_GRAMMAR_CATALOG_URL`:
```bash
supabase secrets set \
  GITHUB_GRAMMAR_CATALOG_URL="https://raw.githubusercontent.com/username/repo-privat/main/catalog.json"
```

---

## Langkah 5 — Deploy Edge Functions

File `supabase/config.toml` sudah menonaktifkan pemeriksaan JWT bawaan gateway (`verify_jwt = false`) agar **Publishable Key (`sb_publishable_...`)** dapat memanggil fungsi tanpa ditolak di level gateway, sementara validasi autentikasi user tetap ditegakkan secara eksplisit di dalam `gemini-live-token` dan `text-analysis` melalui `supabase.auth.getUser(jwt)`.

Deploy ketiga Edge Functions:
```bash
supabase functions deploy gemini-live-token --use-api
supabase functions deploy text-analysis --use-api
supabase functions deploy grammar-packs --use-api
```

Verifikasi bahwa seluruh function sudah berstatus **ACTIVE** di **Supabase Dashboard -> Edge Functions**.

---

## Langkah 6 — Menghubungkan APK Android ke Supabase

Anda dapat menghubungkan APK dengan **dua cara**:

### Cara A: Di dalam Aplikasi (Tanpa Rebuild APK)
1. Buka aplikasi -> **Settings -> Account** (atau menu **Account**).
2. Di kartu **Cloud Account (Supabase)**, isi:
   - **Supabase URL** (contoh: `https://abcdefghijkl.supabase.co`)
   - **Publishable Key** (`sb_publishable_...` atau legacy `anon` key dari **Project Settings -> API**)
   - **Google Web Client ID** *(opsional, boleh dikosongkan)*
3. Tekan **Save Connection**, lalu tekan **Continue with Google**.

### Cara B: Bawaan saat Build APK (`.env` / GitHub Actions Secrets)
Untuk build lokal, salin `.env.example` menjadi `.env` dan isi:
```env
SUPABASE_URL=https://abcdefghijkl.supabase.co
SUPABASE_ANON_KEY=sb_publishable_...
GOOGLE_WEB_CLIENT_ID=123456-abc.apps.googleusercontent.com
```
Untuk **GitHub Actions** (`.github/workflows/build-release.yml`), tambahkan di **Repository Settings -> Secrets and variables -> Actions**:
- `SUPABASE_URL`
- `SUPABASE_ANON_KEY`
- `GOOGLE_WEB_CLIENT_ID` *(opsional)*

Jika user tetap ingin mengganti server Supabase saat runtime, input di halaman **Account** akan memprioritaskan pengaturan user.

---

## Struktur Repo Privat Grammar (`catalog.json`)

Di dalam repo GitHub privat Anda (`GITHUB_REPO`), susun file seperti contoh di `grammar-packs-sample/`:
- `catalog.json`:
  ```json
  {
    "packs": [
      {
        "id": "jlpt-n5-grammar",
        "title": "JLPT N5 Grammar Essentials",
        "level": "N5",
        "description": "Dasar tata bahasa JLPT N5",
        "version": 1,
        "url": "packs/n5.json",
        "pointCount": 25
      }
    ]
  }
  ```
- Aplikasi hanya mengambil daftar katalog satu kali ke perangkat (disimpan terenkripsi dengan **Android Keystore AES-256-GCM**). Tekan tombol **Refresh** di kanan atas dialog **Grammar Packs** untuk menarik pembaruan terbaru dari server Supabase.
