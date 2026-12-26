import Foundation
import WebKit

/// The JS session handles authorization, heartbeat and retry timing.
@MainActor
final class GameNetwork: NSObject, WKScriptMessageHandlerWithReply, URLSessionWebSocketDelegate {
    private weak var webView: WKWebView?
    private var session: URLSession!
    private var socket: URLSessionWebSocketTask?
    private var socketID = ""
    private var pendingWrite: Task<Void, Error>?
    private let endpoint: URL? = {
        guard let raw = Bundle.main.object(forInfoDictionaryKey: "OnlineEndpoint") as? String,
              let target = URLComponents(string: raw),
              target.scheme == "wss" || raw == "ws://124.220.35.87:8091/ws",
              let host = target.host, !host.isEmpty, target.percentEncodedPath == "/ws",
              target.user == nil, target.password == nil, target.query == nil, target.fragment == nil
        else { return nil }
        return target.url
    }()

    init(webView: WKWebView) {
        self.webView = webView
        super.init()
        let config = URLSessionConfiguration.ephemeral
        config.urlCredentialStorage = nil
        config.httpCookieStorage = nil
        config.urlCache = nil
        session = URLSession(configuration: config, delegate: self, delegateQueue: .main)
    }

    func invalidate() {
        webView = nil
        disconnect()
        session.invalidateAndCancel()
    }

    func userContentController(_ userContentController: WKUserContentController,
                               didReceive message: WKScriptMessage) async -> (Any?, String?) {
        guard let webView, message.webView === webView, message.frameInfo.isMainFrame,
              message.frameInfo.request.url == GameResources.entry,
              let body = message.body as? [String: Any], let action = body["action"] as? String,
              let endpoint else {
            return (nil, "网络配置无效")
        }
        let id = body["id"] as? String ?? ""
        switch action {
        case "endpoint":
            return (endpoint.absoluteString, nil)
        case "diagnosticInfo":
            let info = Bundle.main.infoDictionary
            let version = info?["CFBundleShortVersionString"] as? String ?? ""
            let build = info?["CFBundleVersion"] as? String ?? ""
            return (["appVersion": "iOS \(version) (\(build))", "uploadId": UUID().uuidString.lowercased()], nil)
        case "connect":
            guard body["value"] as? String == endpoint.absoluteString else {
                return (nil, "服务器地址不匹配")
            }
            disconnect()
            let task = session.webSocketTask(with: URLRequest(url: endpoint, timeoutInterval: 15))
            socketID = id
            socket = task
            task.resume()
            return (true, nil)
        case "send":
            guard id == socketID, let socket, let text = body["value"] as? String else {
                return (nil, "在线连接已断开")
            }
            // Preserve frame order even when JS posts several messages without awaiting them.
            let previous = pendingWrite
            let write = Task {
                try await previous?.value
                try await socket.send(.string(text))
            }
            pendingWrite = write
            do {
                try await write.value
                return (true, nil)
            } catch {
                finish(socket, error: error)
                return (nil, "在线连接已断开")
            }
        case "close":
            if id == socketID, let closing = socket {
                // Exit and party_leave may be followed immediately by close.
                let lastWrite = pendingWrite
                socket = nil
                pendingWrite = nil
                try? await lastWrite?.value
                closing.cancel(with: .normalClosure, reason: nil)
            }
            return (true, nil)
        case "request":
            guard let fields = body["value"] as? [String: Any],
                  let request = accountRequest(fields, endpoint: endpoint) else {
                return (nil, "账号服务要求使用同一服务器的 HTTPS 接口")
            }
            guard let (data, response) = try? await session.data(for: request),
                  let http = response as? HTTPURLResponse,
                  let body = String(data: data, encoding: .utf8) else {
                return (nil, "账号服务连接失败")
            }
            return (["status": http.statusCode, "body": body], nil)
        default:
            return (nil, "未知网络请求")
        }
    }

    private func accountRequest(_ fields: [String: Any], endpoint: URL) -> URLRequest? {
        guard let raw = fields["url"] as? String,
              let target = URLComponents(string: raw), target.scheme == "https",
              target.user == nil, target.password == nil, target.fragment == nil,
              target.percentEncodedPath.hasPrefix("/api/v2/"),
              !target.percentEncodedPath.contains(".."), !target.percentEncodedPath.contains("%"),
              let url = target.url, let method = fields["method"] as? String,
              ["GET", "POST", "PATCH", "DELETE"].contains(method) else { return nil }
        let sameServer = endpoint.scheme == "wss"
            && target.host?.lowercased() == endpoint.host?.lowercased()
            && (target.port ?? 443) == (endpoint.port ?? 443)
        // The Android service accepts legacy guest tokens only on this HTTPS upload route.
        let legacyReport = endpoint.scheme == "ws" && method == "POST"
            && raw == "https://www.razor123.site/api/v2/diagnostics/uploads"
        guard sameServer || legacyReport else { return nil }
        var request = URLRequest(url: url, timeoutInterval: 15)
        request.httpMethod = method
        if let body = fields["body"] as? String {
            request.httpBody = Data(body.utf8)
        }
        for (field, value) in fields["headers"] as? [String: String] ?? [:] {
            guard ["content-type", "authorization", "accept"].contains(field.lowercased()),
                  value.rangeOfCharacter(from: .newlines) == nil else { return nil }
            request.setValue(value, forHTTPHeaderField: field)
        }
        return request
    }

    nonisolated func urlSession(_ session: URLSession, task: URLSessionTask,
                                willPerformHTTPRedirection response: HTTPURLResponse,
                                newRequest request: URLRequest) async -> URLRequest? {
        nil
    }

    // An explicit disconnect or replacement invalidates every callback for the previous socket.
    private func disconnect() {
        let previous = socket
        socket = nil
        previous?.cancel(with: .goingAway, reason: nil)
        pendingWrite = nil
    }

    private func finish(_ task: URLSessionWebSocketTask, error: Error? = nil, reason: Data? = nil) {
        guard socket === task else { return }
        let message = (reason ?? task.closeReason).flatMap { String(data: $0, encoding: .utf8) } ?? ""
        disconnect()
        if error != nil && message.isEmpty { emit("error", "在线连接失败") }
        emit("close", message)
    }

    private func listen(_ task: URLSessionWebSocketTask) async {
        guard socket === task else { return }
        emit("open")
        do {
            while socket === task {
                guard case .string(let text) = try await task.receive() else {
                    throw URLError(.cannotDecodeContentData)
                }
                guard socket === task else { return }
                emit("message", text)
            }
        } catch {
            finish(task, error: error)
        }
    }

    private func emit(_ type: String, _ data: String = "") {
        webView?.callAsyncJavaScript(
            "window.dispatchEvent(new CustomEvent('socket', {detail: {type, data, id}}))",
            arguments: ["type": type, "data": data, "id": socketID],
            in: nil, in: .page, completionHandler: nil)
    }

    nonisolated func urlSession(_ session: URLSession, webSocketTask task: URLSessionWebSocketTask,
                                didOpenWithProtocol _: String?) {
        Task { await listen(task) }
    }

    nonisolated func urlSession(_ session: URLSession, webSocketTask task: URLSessionWebSocketTask,
                                didCloseWith closeCode: URLSessionWebSocketTask.CloseCode, reason: Data?) {
        Task { await finish(task, reason: reason) }
    }

    nonisolated func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        if let socket = task as? URLSessionWebSocketTask {
            Task { await finish(socket, error: error) }
        }
    }
}
