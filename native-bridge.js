/**
 * Capacitor Native Bridge for Mantra Darshan (Stage 2 -> Stage 3)
 *
 * When running inside the native iOS/Android app:
 *  - Stage 2: Uses Apple SFSpeechRecognizer (hi-IN / en-IN + contextualStrings
 *    biased with all 290+ mantras/prayers) or Android SpeechRecognizer
 *    (EXTRA_PREFER_OFFLINE, hi-IN / en-IN). Instant (<0.5s), zero WASM RAM crash!
 *  - Stage 3: Toggle `engine: 'whisper_cpp'` once whisper.cpp CoreML/Metal
 *    model is bundled inside the native project.
 */

export function isNativeApp() {
  return Boolean(window.Capacitor?.isNativePlatform?.() && window.Capacitor?.Plugins?.MantraSpeech);
}

export async function listenWithNativeSpeech({
  durationSec = 7,
  locale = 'hi-IN',
  contextualPhrases = [],
  preferOffline = true,
  engine = 'os_speech'
} = {}) {
  const plugin = window.Capacitor?.Plugins?.MantraSpeech;
  if (!plugin) throw new Error('Native MantraSpeech plugin unavailable');

  return await plugin.listenOnce({
    durationSec,
    locale,
    contextualPhrases: contextualPhrases.slice(0, 100), // iOS cap recommendation
    preferOffline,
    engine
  });
}

export async function stopNativeSpeech() {
  const plugin = window.Capacitor?.Plugins?.MantraSpeech;
  if (!plugin) return;
  try {
    await plugin.stop();
  } catch {
    // ignore
  }
}
