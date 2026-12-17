import AVFoundation
import Foundation
import Speech

/// 语音通话的音频层：连续识别 + 系统 TTS。
/// 识别到一句完整话后回调，播报结束后再重新开始识别。
final class SpeechCallEngine: NSObject, ObservableObject, AVSpeechSynthesizerDelegate {
    var onReady: (() -> Void)?
    var onPartial: ((String) -> Void)?
    var onFinal: ((String) -> Void)?
    var onError: ((String) -> Void)?
    var onSpeakingDone: (() -> Void)?
    var onLevel: ((Double) -> Void)?

    private let audioEngine = AVAudioEngine()
    private let synthesizer = AVSpeechSynthesizer()
    private let audioSession = AVAudioSession.sharedInstance()
    private var recognizer: SFSpeechRecognizer?
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest?
    private var recognitionTask: SFSpeechRecognitionTask?
    private var isListening = false
    private var isSpeaking = false
    private var tapInstalled = false
    private var currentUtterance: AVSpeechUtterance?
    private var started = false
    private var muted = false
    private var speakerEnabled = true
    private var finalSent = false
    private var lastLevelTick: CFAbsoluteTime = 0
    private var recognitionGeneration = 0

    override init() {
        super.init()
        synthesizer.delegate = self
    }

    deinit {
        stopAll()
    }

    func start(language: InAppLanguage) {
        guard !started else { return }
        started = true
        let locale = speechLocale(language)
        recognizer = SFSpeechRecognizer(locale: locale) ?? SFSpeechRecognizer()
        requestPermissions()
    }

    private func speechLocale(_ language: InAppLanguage) -> Locale {
        switch language.resolved {
        case .zhHans: return Locale(identifier: "zh-CN")
        case .zhHant: return Locale(identifier: "zh-TW")
        case .system: return Locale.current
        default: return Locale(identifier: language.resolved.rawValue)
        }
    }

    private func requestPermissions() {
        SFSpeechRecognizer.requestAuthorization { [weak self] status in
            DispatchQueue.main.async {
                guard let self, self.started else { return }
                guard status == .authorized else {
                    self.onError?("speech_permission")
                    return
                }
                self.audioSession.requestRecordPermission { granted in
                    DispatchQueue.main.async {
                        guard self.started else { return }
                        guard granted else {
                            self.onError?("microphone_permission")
                            return
                        }
                        self.configureSession()
                        self.onReady?()
                        self.startListening()
                    }
                }
            }
        }
    }

    private func configureSession() {
        do {
            var options: AVAudioSession.CategoryOptions = [.allowBluetooth, .duckOthers]
            if speakerEnabled { options.insert(.defaultToSpeaker) }
            // 不用 voiceChat：它的回声抑制/通话处理在部分机型上会让连续识别收不到声音。
            try audioSession.setCategory(.playAndRecord, mode: .default, options: options)
            try audioSession.setActive(true, options: [])
            try audioSession.overrideOutputAudioPort(speakerEnabled ? .speaker : .none)
        } catch {
            // 识别和播报仍会尝试使用系统当前音频会话。
        }
    }

    func startListening() {
        guard started, !muted, !isListening, !isSpeaking else { return }
        guard let recognizer, recognizer.isAvailable else {
            onError?("recognizer_unavailable")
            return
        }
        stopListening()
        let generation = recognitionGeneration
        finalSent = false
        configureSession()

        let request = SFSpeechAudioBufferRecognitionRequest()
        request.shouldReportPartialResults = true
        if recognizer.supportsOnDeviceRecognition {
            request.requiresOnDeviceRecognition = false
        }
        recognitionRequest = request

        let input = audioEngine.inputNode
        let format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0 else {
            recognitionRequest = nil
            onError?("audio_input_unavailable")
            return
        }
        if tapInstalled {
            input.removeTap(onBus: 0)
            tapInstalled = false
        }
        input.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak self] buffer, _ in
            self?.recognitionRequest?.append(buffer)
            self?.meter(buffer)
        }
        tapInstalled = true

        do {
            audioEngine.prepare()
            try audioEngine.start()
        } catch {
            stopListening()
            onError?("audio_engine_failed")
            return
        }

        isListening = true
        recognitionTask = recognizer.recognitionTask(with: request) { [weak self] result, error in
            guard let self else { return }
            if let result {
                let text = result.bestTranscription.formattedString
                DispatchQueue.main.async {
                    guard self.isListening, generation == self.recognitionGeneration else { return }
                    self.onPartial?(text)
                    if result.isFinal && !self.finalSent {
                        self.finalSent = true
                        let finalText = text.trimmingCharacters(in: .whitespacesAndNewlines)
                        self.stopListening()
                        if !finalText.isEmpty {
                            self.onFinal?(finalText)
                        } else {
                            self.onError?("empty_result")
                        }
                    }
                }
            }
            if let error {
                DispatchQueue.main.async {
                    guard self.isListening, generation == self.recognitionGeneration else { return }
                    self.stopListening()
                    self.onError?(error.localizedDescription)
                }
            }
        }
    }

    func stopListening() {
        recognitionGeneration += 1
        isListening = false
        if audioEngine.isRunning {
            audioEngine.stop()
        }
        if tapInstalled {
            audioEngine.inputNode.removeTap(onBus: 0)
            tapInstalled = false
        }
        audioEngine.reset()
        recognitionRequest?.endAudio()
        recognitionRequest = nil
        recognitionTask?.cancel()
        recognitionTask = nil
        onLevel?(0)
    }

    func setMuted(_ value: Bool) {
        muted = value
        if muted {
            stopListening()
        } else if !isSpeaking {
            startListening()
        }
    }

    func setSpeaker(_ enabled: Bool) {
        speakerEnabled = enabled
        if isListening {
            stopListening()
            configureSession()
            startListening()
        } else {
            configureSession()
        }
    }

    func speak(_ text: String, language: InAppLanguage) {
        let clean = cleaned(text)
        guard !clean.isEmpty else {
            onSpeakingDone?()
            return
        }
        stopListening()
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        configureSession()
        let utterance = AVSpeechUtterance(string: clean)
        utterance.voice = AVSpeechSynthesisVoice(language: ttsLanguage(language))
        utterance.rate = 0.48
        utterance.pitchMultiplier = 1.0
        currentUtterance = utterance
        isSpeaking = true
        synthesizer.speak(utterance)
    }

    var isSpeakingNow: Bool { synthesizer.isSpeaking }

    func interruptSpeaking() {
        currentUtterance = nil
        isSpeaking = false
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
    }

    func stopAll() {
        guard started else { return }
        started = false
        stopListening()
        currentUtterance = nil
        isSpeaking = false
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        try? audioSession.setActive(false, options: .notifyOthersOnDeactivation)
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        DispatchQueue.main.async { [weak self] in
            guard let self, self.currentUtterance === utterance else { return }
            self.currentUtterance = nil
            self.isSpeaking = false
            // 释放 TTS 的音频会话，下一轮重新激活后再开麦。
            try? self.audioSession.setActive(false, options: .notifyOthersOnDeactivation)
            self.onSpeakingDone?()
        }
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        DispatchQueue.main.async { [weak self] in
            guard let self, self.currentUtterance === utterance else { return }
            if !self.synthesizer.isSpeaking {
                self.currentUtterance = nil
                self.isSpeaking = false
            }
        }
    }

    private func ttsLanguage(_ language: InAppLanguage) -> String {
        switch language.resolved {
        case .zhHans: return "zh-CN"
        case .zhHant: return "zh-TW"
        case .system: return Locale.current.languageCode ?? "en-US"
        default: return language.resolved.rawValue
        }
    }

    private func meter(_ buffer: AVAudioPCMBuffer) {
        guard let data = buffer.floatChannelData?[0], buffer.frameLength > 0 else { return }
        let count = Int(buffer.frameLength)
        var sum: Float = 0
        for i in 0..<count { sum += data[i] * data[i] }
        let rms = sqrt(sum / Float(count))
        let db = 20 * log10(max(rms, 0.0001))
        let level = min(1, max(0, (Double(db) + 52) / 52))
        let now = CFAbsoluteTimeGetCurrent()
        guard now - lastLevelTick > 0.08 else { return }
        lastLevelTick = now
        DispatchQueue.main.async { [weak self] in
            self?.onLevel?(level)
        }
    }

    private func cleaned(_ text: String) -> String {
        var s = text
        s = s.replacingOccurrences(of: "```", with: "")
        s = s.replacingOccurrences(of: "**", with: "")
        s = s.replacingOccurrences(of: "__", with: "")
        s = s.replacingOccurrences(of: "`", with: "")
        s = s.replacingOccurrences(of: "#", with: "")
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
