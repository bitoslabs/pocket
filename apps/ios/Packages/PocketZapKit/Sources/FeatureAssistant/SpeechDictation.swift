import Foundation
import Speech
import AVFoundation
import Combine
import DesignSystem

@MainActor
final class SpeechDictation: ObservableObject {
    @Published private(set) var isListening = false
    @Published private(set) var transcript = ""
    @Published private(set) var errorMessage: String?

    private let audioEngine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var onTranscript: ((String) -> Void)?

    private func activeRecognizer() -> SFSpeechRecognizer? {
        let saved = UserDefaults.standard.string(forKey: "app_lang")
        let lang = PocketZapLanguage.fromCode(saved) ?? PocketZapLanguage.deviceDefault
        return SFSpeechRecognizer(locale: Locale(identifier: lang.bcp47))
            ?? SFSpeechRecognizer(locale: Locale.current)
    }

    func start(onTranscript: @escaping (String) -> Void) {
        guard !isListening else { return }
        self.onTranscript = onTranscript
        transcript = ""
        errorMessage = nil

        SFSpeechRecognizer.requestAuthorization { [weak self] status in
            guard status == .authorized else {
                Task { @MainActor in self?.errorMessage = "Speech recognition permission was denied." }
                return
            }
            requestMicrophoneAccess { granted in
                guard granted else {
                    Task { @MainActor in self?.errorMessage = "Microphone permission was denied." }
                    return
                }
                Task { @MainActor in
                    self?.begin()
                }
            }
        }
    }

    func stop() {
        guard isListening || request != nil else { return }
        audioEngine.stop()
        audioEngine.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        task?.cancel()
        request = nil
        task = nil
        isListening = false
        #if os(iOS)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        #endif
    }

    private func begin() {
        guard let recognizer = activeRecognizer(), recognizer.isAvailable else {
            errorMessage = "Speech recognition is not available right now."
            return
        }
        do {
            #if os(iOS)
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
            #endif

            let request = SFSpeechAudioBufferRecognitionRequest()
            request.shouldReportPartialResults = true
            if recognizer.supportsOnDeviceRecognition {
                request.requiresOnDeviceRecognition = true
            }
            self.request = request

            let input = audioEngine.inputNode
            let format = input.outputFormat(forBus: 0)
            input.installTap(onBus: 0, bufferSize: 1024, format: format) { buffer, _ in
                request.append(buffer)
            }
            audioEngine.prepare()
            try audioEngine.start()

            task = recognizer.recognitionTask(with: request) { [weak self] result, error in
                Task { @MainActor in
                    guard let self else { return }
                    if let result {
                        let text = result.bestTranscription.formattedString
                        self.transcript = text
                        self.onTranscript?(text)
                        if result.isFinal { self.stop() }
                    }
                    if error != nil, self.isListening {
                        self.stop()
                    }
                }
            }
            isListening = true
        } catch {
            errorMessage = error.localizedDescription
            stop()
        }
    }
}

private func requestMicrophoneAccess(_ completion: @escaping @Sendable (Bool) -> Void) {
    #if os(iOS)
    AVAudioApplication.requestRecordPermission(completionHandler: completion)
    #elseif os(macOS)
    AVCaptureDevice.requestAccess(for: .audio, completionHandler: completion)
    #endif
}
