import Foundation
import Capacitor
import Speech
import AVFoundation

/**
 * Stage 2 Native iOS Speech Plugin for Mantra Darshan
 *
 * Advantages over Chrome/Safari on iOS:
 *  1. Zero WebKit WASM OOM crashes (uses native Apple Speech engine, ~10 MB RAM)
 *  2. Uses AVAudioSession mode `.measurement` => NO echo cancellation or noise
 *     suppression flattening resonant "Om" chanting!
 *  3. Injects `contextualStrings` directly from our 290+ mantra/prayer catalog
 *  4. Strictly privacy-first: starts ONLY on button tap, stops audioEngine &
 *     releases mic session immediately after 5–10s window or manual stop.
 *
 * Required Info.plist keys:
 *  - NSMicrophoneUsageDescription
 *  - NSSpeechRecognitionUsageDescription
 */
@objc(MantraSpeechPlugin)
public class MantraSpeechPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "MantraSpeechPlugin"
    public let jsName = "MantraSpeech"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "listenOnce", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "stop", returnType: CAPPluginReturnPromise)
    ]

    private let audioEngine = AVAudioEngine()
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest?
    private var recognitionTask: SFSpeechRecognitionTask?
    private var stopWorkItem: DispatchWorkItem?
    private var activeCall: CAPPluginCall?
    private var latestTranscript: String = ""

    @objc func listenOnce(_ call: CAPPluginCall) {
        let durationSec = call.getDouble("durationSec") ?? 7.0
        let localeId = call.getString("locale") ?? "hi-IN"
        let phrases = call.getArray("contextualPhrases", String.self) ?? []
        let preferOffline = call.getBool("preferOffline") ?? true

        SFSpeechRecognizer.requestAuthorization { [weak self] authStatus in
            guard let self = self else { return }
            guard authStatus == .authorized else {
                call.reject("Speech recognition permission denied (\(authStatus.rawValue))")
                return
            }

            AVAudioSession.sharedInstance().requestRecordPermission { granted in
                guard granted else {
                    call.reject("Microphone permission denied")
                    return
                }
                DispatchQueue.main.async {
                    self.startCapture(
                        call: call,
                        durationSec: durationSec,
                        localeId: localeId,
                        phrases: phrases,
                        preferOffline: preferOffline
                    )
                }
            }
        }
    }

    @objc func stop(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            self.finishCapture(errorMessage: nil)
            call.resolve()
        }
    }

    private func startCapture(
        call: CAPPluginCall,
        durationSec: Double,
        localeId: String,
        phrases: [String],
        preferOffline: Bool
    ) {
        teardownAudio()
        activeCall = call
        latestTranscript = ""

        guard let recognizer = SFSpeechRecognizer(locale: Locale(identifier: localeId))
                ?? SFSpeechRecognizer(locale: Locale(identifier: "en-IN")) else {
            call.reject("Speech recognizer unavailable for \(localeId)")
            return
        }

        do {
            // Raw .measurement mode prevents iOS from suppressing sustained chanting
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
        } catch {
            call.reject("Audio session setup failed: \(error.localizedDescription)")
            return
        }

        let request = SFSpeechAudioBufferRecognitionRequest()
        request.shouldReportPartialResults = true
        request.contextualStrings = Array(phrases.prefix(100))
        if #available(iOS 13.0, *), preferOffline, recognizer.supportsOnDeviceRecognition {
            request.requiresOnDeviceRecognition = true
        }
        recognitionRequest = request

        let inputNode = audioEngine.inputNode
        let format = inputNode.outputFormat(forBus: 0)
        inputNode.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak self] buffer, _ in
            self?.recognitionRequest?.append(buffer)
        }

        do {
            audioEngine.prepare()
            try audioEngine.start()
        } catch {
            teardownAudio()
            call.reject("Audio engine start failed: \(error.localizedDescription)")
            return
        }

        recognitionTask = recognizer.recognitionTask(with: request) { [weak self] result, error in
            guard let self = self else { return }
            if let result = result {
                self.latestTranscript = result.bestTranscription.formattedString
                if result.isFinal {
                    self.finishCapture(errorMessage: nil)
                }
            } else if let error = error, self.activeCall != nil {
                // Only error if nothing was heard yet
                self.finishCapture(errorMessage: self.latestTranscript.isEmpty ? error.localizedDescription : nil)
            }
        }

        let work = DispatchWorkItem { [weak self] in
            self?.finishCapture(errorMessage: nil)
        }
        stopWorkItem = work
        DispatchQueue.main.asyncAfter(deadline: .now() + durationSec, execute: work)
    }

    private func finishCapture(errorMessage: String?) {
        guard let call = activeCall else { return }
        let transcript = latestTranscript.trimmingCharacters(in: .whitespacesAndNewlines)
        activeCall = nil
        teardownAudio()

        if let err = errorMessage, transcript.isEmpty {
            call.reject(err)
        } else {
            call.resolve([
                "transcript": transcript,
                "engine": "ios_sf_speech"
            ])
        }
    }

    private func teardownAudio() {
        stopWorkItem?.cancel()
        stopWorkItem = nil
        if audioEngine.isRunning {
            audioEngine.stop()
            audioEngine.inputNode.removeTap(onBus: 0)
        }
        recognitionRequest?.endAudio()
        recognitionRequest = nil
        recognitionTask?.cancel()
        recognitionTask = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}
