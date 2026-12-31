# Mantra Darshan — Gemini Audio Architecture Roadmap

Current engine priority (`v33`):
1. **Gemini API Key (User-Provided)** — highest accuracy for Sanskrit / Hindi / Punjabi / Tibetan chanting; automatically takes priority over Whisper & OS speech.
2. **Offline Whisper (Downloaded once in First-Run Experience)** — kept cached on device as free offline backup.
3. **Native Android SpeechRecognizer** — fast, low-RAM fallback inside the APK.

## Implemented Gemini Optimizations
- [x] **Structured dual-script mantra catalog:** Sends **Devanagari / Gurmukhi / Tibetan** script alongside **IAST / phonetic** transliteration for all 48 deities & 290+ prayers in `classifyClipWithGemini()`.
- [x] **Client-side VAD silence trimming:** `trimSilenceForGemini()` scans 20ms PCM frames (`16 kHz`), rejects dead silence (`0` tokens sent), and trims leading/trailing silence with `200ms` padding into compact mono WAV.

## Next Phase (When Moving Fully to Gemini API Keys)
- [ ] **Context Caching:** Move the mantra catalog behind a lightweight proxy (Cloudflare Worker / Cloud Run) and enable Gemini Context Caching so the prompt costs virtually nothing per voice turn.
- [ ] **Model upgrade check:** Evaluate newer Flash-Lite audio models once live & verified in the Gemini API.
