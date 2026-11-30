# Arsitektur Backend Standalone — 勉強 Shiro!

Aplikasi Android (`fdroid` & GitHub Releases) kini berjalan **100% mandiri di luar AI Studio** menggunakan **Supabase + Edge Functions** tanpa ketergantungan Firebase atau AI Studio Secrets.

## Ringkasan Arsitektur
- **Auth & Backup (`SupabaseService` + `FdroidAccountScreenContent`)**:
  - Menggunakan `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` (`sb_publishable_...` / `anon`), dan opsional `GOOGLE_WEB_CLIENT_ID`.
  - Dapat disuntikkan saat build (`.env` / GitHub Actions Secrets -> `AppSecretsConfig`) **atau** diisi langsung di layar **Account** saat runtime (disimpan di `AppPreferences`).
- **Gemini Live Voice Chat (`Speak` -> `SupabaseLiveVoiceCallBridge`)**:
  - Aplikasi mengambil ephemeral token dari Edge Function `gemini-live-token` (wajib Bearer JWT user yang login + kuota harian atomik via RPC `consume_ai_quota`), lalu membuka WebSocket langsung ke Gemini Live API (`BidiGenerateContentConstrained`).
  - `GEMINI_API_KEY` disimpan **hanya** di Supabase Edge Function Secrets.
- **Text Analysis (`GeminiTextAnalysisUseCase`)**:
  - Mode *Automatic* memanggil Edge Function `text-analysis` (wajib Bearer JWT user + kuota harian via `consume_ai_quota`).
  - Mode *Gemini (Custom Key)* tetap mendukung API key milik pengguna sendiri.
- **Grammar Packs (`GrammarCatalogService` + `GrammarDashboardScreenUI`)**:
  - Katalog dan paket JSON diambil dari repository GitHub private melalui Edge Function `grammar-packs` (`GITHUB_TOKEN`, `GITHUB_GRAMMAR_CATALOG_URL`, `GITHUB_REPO` hanya disimpan di Supabase Secrets).
  - Katalog terenkripsi disimpan di perangkat via Android Keystore AES-256-GCM (`SecureStorage`).
  - Dialog menampilkan accordion per level JLPT (N5–N1), tombol Refresh di header, dan input *Empty Deck* dengan tombol Create di sebelah kanan.
- **Daily Targets (`DailyLimitManager` + Home Study Target)**:
  - Target harian mendukung Letters, Vocab, Grammar, dan Speak (menit/hari), sinkron real-time ke card statistik Home (baris penuh Speak di bawah strip Grammar–Letter–Vocab).

## Panduan Deploy
Lihat **[SUPABASE_DEPLOY.md](SUPABASE_DEPLOY.md)** untuk langkah lengkap migrasi SQL (`supabase/migrations/001_shiro_backend.sql`), deploy 3 Edge Functions (`supabase/functions/*`), pengaturan Secrets Supabase, dan GitHub Actions Release APK.
