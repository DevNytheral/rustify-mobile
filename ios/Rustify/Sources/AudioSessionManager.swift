import AVFoundation
import Foundation
import MediaPlayer
import UIKit

final class AudioSessionManager {
    static let shared = AudioSessionManager()

    var onPlay: (() -> Void)?
    var onPause: (() -> Void)?
    var onTogglePause: (() -> Void)?
    var onNext: (() -> Void)?
    var onPrevious: (() -> Void)?
    var onSeek: ((UInt64) -> Void)?

    private var configured = false
    private var cachedArtworkUrl: String?
    private var cachedArtwork: MPMediaItemArtwork?

    private init() {}

    func configure() {
        guard !configured else { return }
        configured = true

        activateSession()
        configureRemoteCommands()

        NotificationCenter.default.addObserver(
            self,
            selector: #selector(handleInterruption(_:)),
            name: AVAudioSession.interruptionNotification,
            object: AVAudioSession.sharedInstance()
        )
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(handleRouteChange(_:)),
            name: AVAudioSession.routeChangeNotification,
            object: AVAudioSession.sharedInstance()
        )
    }

    func activateSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            print("AVAudioSession error: \(error.localizedDescription)")
        }
    }

    private func configureRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()

        center.playCommand.isEnabled = true
        center.playCommand.addTarget { [weak self] _ in
            self?.activateSession()
            self?.onPlay?()
            return .success
        }

        center.pauseCommand.isEnabled = true
        center.pauseCommand.addTarget { [weak self] _ in
            self?.onPause?()
            return .success
        }

        center.togglePlayPauseCommand.isEnabled = true
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            self?.onTogglePause?()
            return .success
        }

        center.nextTrackCommand.isEnabled = true
        center.nextTrackCommand.addTarget { [weak self] _ in
            self?.onNext?()
            return .success
        }

        center.previousTrackCommand.isEnabled = true
        center.previousTrackCommand.addTarget { [weak self] _ in
            self?.onPrevious?()
            return .success
        }

        center.changePlaybackPositionCommand.isEnabled = true
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let posEvent = event as? MPChangePlaybackPositionCommandEvent else {
                return .commandFailed
            }
            let ms = UInt64(max(0, posEvent.positionTime * 1000.0))
            self?.onSeek?(ms)
            return .success
        }
    }

    func updateNowPlaying(state: PlayerState) {
        guard let track = state.nowPlaying else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }

        var info: [String: Any] = [
            MPMediaItemPropertyTitle: track.title,
            MPMediaItemPropertyArtist: track.artistNames,
            MPMediaItemPropertyPlaybackDuration: Double(state.durationMs) / 1000.0,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: Double(state.positionMs) / 1000.0,
            MPNowPlayingInfoPropertyPlaybackRate: (state.playing && !state.paused) ? 1.0 : 0.0
        ]

        if let albumName = track.album?.name, !albumName.isEmpty {
            info[MPMediaItemPropertyAlbumTitle] = albumName
        }

        if let artUrl = track.largeArtUrl {
            if cachedArtworkUrl == artUrl, let artwork = cachedArtwork {
                info[MPMediaItemPropertyArtwork] = artwork
            } else {
                fetchArtwork(from: artUrl, matchingTrackTitle: track.title)
            }
        }

        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    private func fetchArtwork(from urlString: String, matchingTrackTitle: String) {
        guard let url = URL(string: urlString) else { return }
        cachedArtworkUrl = urlString
        cachedArtwork = nil
        URLSession.shared.dataTask(with: url) { [weak self] data, _, _ in
            guard let self = self,
                  let data = data,
                  let image = UIImage(data: data) else { return }
            let artwork = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
            DispatchQueue.main.async {
                guard self.cachedArtworkUrl == urlString else { return }
                self.cachedArtwork = artwork
                if var current = MPNowPlayingInfoCenter.default().nowPlayingInfo,
                   (current[MPMediaItemPropertyTitle] as? String) == matchingTrackTitle {
                    current[MPMediaItemPropertyArtwork] = artwork
                    MPNowPlayingInfoCenter.default().nowPlayingInfo = current
                }
            }
        }.resume()
    }

    @objc private func handleInterruption(_ notification: Notification) {
        guard let info = notification.userInfo,
              let rawType = info[AVAudioSessionInterruptionTypeKey] as? UInt,
              let type = AVAudioSession.InterruptionType(rawValue: rawType) else { return }

        switch type {
        case .began:
            onPause?()
        case .ended:
            if let rawOpts = info[AVAudioSessionInterruptionOptionKey] as? UInt {
                let options = AVAudioSession.InterruptionOptions(rawValue: rawOpts)
                if options.contains(.shouldResume) {
                    activateSession()
                    onPlay?()
                }
            }
        @unknown default:
            break
        }
    }

    @objc private func handleRouteChange(_ notification: Notification) {
        guard let info = notification.userInfo,
              let rawReason = info[AVAudioSessionRouteChangeReasonKey] as? UInt,
              let reason = AVAudioSession.RouteChangeReason(rawValue: rawReason) else { return }

        if reason == .oldDeviceUnavailable {
            onPause?()
        }
    }
}
