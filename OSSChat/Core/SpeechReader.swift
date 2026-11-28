import AVFoundation

/// 单条消息朗读：点击一次即读，再次点击同一条会先停掉当前朗读。
final class SpeechReader {
    static let shared = SpeechReader()

    private let synthesizer = AVSpeechSynthesizer()

    private init() {}

    func speak(_ text: String, language: InAppLanguage) {
        let clean = cleaned(text)
        guard !clean.isEmpty else { return }
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        let utterance = AVSpeechUtterance(string: clean)
        utterance.voice = AVSpeechSynthesisVoice(language: language.locale.identifier)
        utterance.rate = 0.48
        utterance.pitchMultiplier = 1.0
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .spokenAudio, options: [.duckOthers])
            try session.setActive(true)
        } catch {
            // 朗读仍可继续，系统会使用当前音频会话。
        }
        synthesizer.speak(utterance)
    }

    func stop() {
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
    }

    private func cleaned(_ text: String) -> String {
        text
            .replacingOccurrences(of: "**", with: "")
            .replacingOccurrences(of: "`", with: "")
            .replacingOccurrences(of: "___", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
