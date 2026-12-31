# Mantra Darshan — Android App (APK)

Native Android wrapper for **Mantra Darshan** (48 deities across Hindu, Bhairav, Navagraha incl. Guru, Buddhist/Tibetan, and Sikh/Gurbani traditions; 290+ mantras, chalisas, aartis, Sundarkand & shabads).

## Speech Recognition Priority (Privacy-First, Manual Trigger Only)
1. **Gemini 2.5 Flash Audio** *(Best accuracy for Sanskrit / Hindi / Punjabi / Sikh chants)* — paste your own key in **Settings → Gemini API Key** (stored only on your phone, never bundled in the APK).
2. **Native Android SpeechRecognizer** *(Free, instant, low RAM)* — uses `hi-IN` / `en-IN` with `EXTRA_PREFER_OFFLINE`.
3. **Offline In-App Whisper** *(Optional fallback)* — cached once on device.

## Download APK
Every push to `main` builds a fresh **`mantra-darshan.apk`** via GitHub Actions and attaches it to:
- **Releases → `latest-apk`** (direct phone download!)
- **Actions → Build Android APK → Artifacts**
