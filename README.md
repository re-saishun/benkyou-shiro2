<div align="center">

  # 勉強 Shiro!
  ![Version Badge](https://img.shields.io/badge/version-v2.2.1-blue?style=for-the-badge&labelColor=ffffff&color=ff5555)

</div>

## Table of Contents
- [About this app](#about-this-app)
- [Features](#features)
- [Downloads and Installation](#downloads-and-installation)
- [Technical Details](#technical-details)
- [Credits](#credits)

## About this app
勉強 Shiro! is a feature-rich, cross-platform Japanese learning application designed to help learners master Kanji, Vocabulary, and Grammar through Spaced Repetition (SRS), AI-powered voice conversations, handwriting stroke practice, and localized Indonesian support.

### Features
- **Spaced Repetition System (SRS)**: Optimize your review schedule for Kanji, Vocabulary, and Grammar retention.
- **AI Live Voice Conversation (Speak)**: Practice speaking Japanese in real-time via authenticated Gemini Live sessions provisioned through Supabase Edge Functions.
- **Kanji & Kana Writing Practice**: Master stroke orders, radicals, and writing forms.
- **Grammar Packs**: Browse JLPT-grouped grammar packs served from a private repository via Supabase Edge Function with encrypted local caching.
- **Text Analysis**: Parse Japanese sentences with furigana breakdown and translation (via Supabase Edge Function or custom Gemini API key).
- **Daily Targets & Streak Sync**: Configure daily limits for Letters, Vocabulary, Grammar, and Speak with unified progress tracking on Home.
- **Cloud Backup & Sync**: Sign in with Google via Supabase to back up and restore your progress across standalone APK builds.
- **Localized Support**: Available in English, Indonesian, and Japanese.

## Downloads & Self-Hosting
### Android
- Built for standalone Android distribution (`fdroid` & `googlePlay` variants) with GitHub Actions release builds.
- See [SUPABASE_DEPLOY.md](SUPABASE_DEPLOY.md) for setting up your Supabase database, Edge Functions, and GitHub Actions Secrets.

### Windows desktop
- The Windows desktop app uses the same shared Compose screens and core database as Android, including the Grammar, Letters, Vocabulary, Test, Settings, study-pack, and deck-import flows.
- Build and run from Windows with `gradlew.bat :desktopApp:run`; create an MSI with `gradlew.bat :desktopApp:packageMsi`.
- Google sign-in uses the system browser and registers the `kanji-dojo://` callback for the current Windows user. Supabase must allow that redirect URL.
- Live Speak calls and the animated VRM viewer still require Android-specific audio/rendering integrations and are not available in the desktop app yet.

## Technical Details
- **Framework**: Jetpack Compose / Compose Multiplatform
- **Architecture**: MVVM & Clean Architecture (Koin DI)
- **State Management**: Kotlin Coroutines & StateFlow
- **Local Persistence**: SQLDelight & Multiplatform Settings + Android Keystore AES-256-GCM encrypted cache
- **Cloud Backend & AI**: Supabase Auth, PostgreSQL + RLS, Storage, and Edge Functions (`gemini-live-token`, `text-analysis`, `grammar-packs`)

## Credits
* **KanjiVG** — Writing strokes and radicals information
* **Kanji Dic** — Character meanings, readings, and classifications
* **Tanos / JLPT Resources** — JLPT classification
* **JMDict** — Japanese-Multilingual dictionary
* **JmdictFurigana** — Open-source furigana resource

## License
(c) 2026 勉強 Shiro! Team. Distributed under the GNU General Public License v3.0.
