import AVFoundation
import Security
import UIKit
import WebKit

@MainActor
final class GameBridge: NSObject, WKScriptMessageHandlerWithReply {
    private weak var presenter: UIViewController?
    private var players: [String: AVAudioPlayer] = [:]
    private let storage = GameStorage()

    init(presenter: UIViewController) {
        self.presenter = presenter
        super.init()
        try? AVAudioSession.sharedInstance().setCategory(.ambient)
    }

    func userContentController(_ userContentController: WKUserContentController,
                               didReceive message: WKScriptMessage) async -> (Any?, String?) {
        guard message.frameInfo.isMainFrame, message.frameInfo.request.url == GameResources.entry,
              let body = message.body as? [String: Any],
              let action = body["action"] as? String else {
            return (nil, "Invalid game message")
        }
        let value = body["value"] as? String
        do {
            switch action {
            case "load":
                if let progress = try await storage.load() { return (progress, nil) }
                return (NSNull(), nil)
            case "save":
                guard let value else { return (nil, "Missing progress") }
                try await storage.save(value)
            case "secret":
                if body["value"] == nil {
                    if let identity = try await storage.identity() { return (identity, nil) }
                    return (NSNull(), nil)
                }
                guard value != nil || body["value"] is NSNull else { return (nil, "Invalid identity") }
                try await storage.updateIdentity(value)
            case "sound":
                guard let value, ["win", "wrong", "error", "tap"].contains(value) else {
                    return (nil, "Unknown sound")
                }
                try play(value)
            case "share":
                guard let value, let presenter, presenter.presentedViewController == nil else {
                    return (nil, "Share sheet unavailable")
                }
                let sheet = UIActivityViewController(activityItems: [value], applicationActivities: nil)
                sheet.popoverPresentationController?.sourceView = presenter.view
                sheet.popoverPresentationController?.sourceRect = presenter.view.bounds
                presenter.present(sheet, animated: true)
            default:
                return (nil, "Unknown game message")
            }
            return (true, nil)
        } catch {
            return (nil, error.localizedDescription)
        }
    }

    private func play(_ name: String) throws {
        if players[name] == nil {
            guard let file = Bundle.main.url(forResource: name, withExtension: "mp3",
                                             subdirectory: "Web/media") else {
                throw URLError(.fileDoesNotExist)
            }
            players[name] = try AVAudioPlayer(contentsOf: file)
        }
        players[name]?.currentTime = 0
        players[name]?.play()
    }
}

// Serialize saves away from the main actor. Never put login credentials in the progress file.
private actor GameStorage {
    private func progressURL() throws -> URL {
        let directory = try FileManager.default.url(for: .applicationSupportDirectory,
                                                    in: .userDomainMask, appropriateFor: nil, create: true)
        return directory.appendingPathComponent("progress.json")
    }

    func load() throws -> String? {
        do {
            return try String(contentsOf: progressURL(), encoding: .utf8)
        } catch CocoaError.fileReadNoSuchFile {
            return nil
        }
    }

    func save(_ json: String) throws {
        let data = Data(json.utf8)
        _ = try JSONSerialization.jsonObject(with: data)
        try data.write(to: progressURL(), options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    private var identityQuery: [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: Bundle.main.bundleIdentifier ?? "MemoryGame",
            kSecAttrAccount as String: "online"
        ]
    }

    func identity() throws -> String? {
        var query = identityQuery
        query[kSecReturnData as String] = true
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        try check(status)
        guard let data = item as? Data, let json = String(data: data, encoding: .utf8) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        return json
    }

    func updateIdentity(_ value: String?) throws {
        let query = identityQuery
        guard let value else {
            let status = SecItemDelete(query as CFDictionary)
            if status != errSecItemNotFound { try check(status) }
            return
        }
        let attributes: [String: Any] = [
            kSecValueData as String: Data(value.utf8),
            kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        ]
        let status = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
        if status == errSecItemNotFound {
            let item = query.merging(attributes) { _, new in new }
            try check(SecItemAdd(item as CFDictionary, nil))
        } else {
            try check(status)
        }
    }

    private func check(_ status: OSStatus) throws {
        guard status == errSecSuccess else {
            throw NSError(domain: NSOSStatusErrorDomain, code: Int(status))
        }
    }
}
