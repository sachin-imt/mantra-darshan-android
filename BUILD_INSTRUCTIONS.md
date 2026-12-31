# Stage 2 & Stage 3 Build Guide (Native iOS & Android)

All web assets live in `../mantra-darshan/dist/` (48 deities, 290+ mantras/prayers, 42 optimized paintings).

## Prerequisites (not yet installed on this Mac)
- **For iOS:** Install **Xcode** from the Mac App Store (free), then run:
  ```bash
  sudo xcode-select -s /Applications/Xcode.app/Contents/Developer
  ```
- **For Android:** Install **Android Studio** (free) with Android SDK 34+.

## Stage 2 — Instant Zero-Crash OS Speech (iOS `SFSpeechRecognizer` + Android `SpeechRecognizer`)
```bash
cd /Users/sachinsharma/.gemini/antigravity/scratch/mantra-darshan-native
npm install
npm run ios:add    # creates ios/ project synced with ../mantra-darshan/dist
npm run android:add
```
1. **iOS:** Copy `ios-plugin/MantraSpeechPlugin.swift` into Xcode target `App`, register it in `CAPBridgeViewController`, and add to `Info.plist`:
   - `NSMicrophoneUsageDescription`: *"Mantra Darshan listens briefly when you tap Begin/Next Chant to identify your deity."*
   - `NSSpeechRecognitionUsageDescription`: *"Used on-device to recognize mantras and prayers privately."*
2. **Android:** Copy `android-plugin/MantraSpeechPlugin.kt` into `android/app/src/main/java/com/mantradarshan/app/`, register in `MainActivity.kt` (`registerPlugin(MantraSpeechPlugin::class.java)`), and ensure `<uses-permission android:name="android.permission.RECORD_AUDIO" />` is in `AndroidManifest.xml`.
3. Plug in your iPhone/Android (or use Simulator) and hit **Run**.

## Stage 3 — 100% Offline High-Accuracy `whisper.cpp` / IndicWhisper (CoreML & Metal)
Once Stage 2 is running, upgrade the `listenOnce` implementation inside `MantraSpeechPlugin.swift` / `.kt` to route `engine == "whisper_cpp"` to native `whisper.cpp`:
1. Add [`whisper.cpp`](https://github.com/ggerganov/whisper.cpp) as a Swift Package (iOS) or CMake/NDK target (Android).
2. Bundle or one-time-download a **multilingual Indian-strong model**:
   - **iOS (Metal + CoreML ANE):** `ggml-small-q5_1.bin` (~190 MB, ~0.8s on iPhone) or **AI4Bharat IndicWhisper** converted to GGML (trained specifically on Hindi/Sanskrit/Punjabi/Marathi).
   - **Android (ARM NEON):** `ggml-small-q5_1.bin` or **sherpa-onnx IndicConformer**.
3. Pass the exact same `MANTRA_INITIAL_PROMPT` into `whisper_full_params.initial_prompt`, keep `AVAudioSession` in `.measurement` mode (raw chanting audio, zero noise/echo suppression), and run inference completely offline with zero browser RAM limits.
