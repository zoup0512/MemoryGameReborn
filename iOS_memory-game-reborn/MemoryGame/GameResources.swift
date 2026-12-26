import WebKit

/// Keep the app's ES modules on one origin without enabling unrestricted file access.
final class GameResources: NSObject, WKURLSchemeHandler {
    static let scheme = "memory"
    static let entry = URL(string: "memory://game/index.html")!
    private let root = Bundle.main.resourceURL?.appendingPathComponent("Web", isDirectory: true)
    private let types = [
        "html": "text/html; charset=utf-8",
        "css": "text/css; charset=utf-8",
        "js": "text/javascript; charset=utf-8",
        "json": "application/json; charset=utf-8",
        "webp": "image/webp",
        "png": "image/png",
        "jpg": "image/jpeg",
        "svg": "image/svg+xml",
        "mp3": "audio/mpeg",
        "woff2": "font/woff2",
        "ttf": "font/ttf"
    ]

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, url.host == Self.entry.host,
              let root, let type = types[url.pathExtension.lowercased()] else {
            task.didFailWithError(URLError(.unsupportedURL))
            return
        }
        let file = root.appendingPathComponent(String(url.path.dropFirst())).standardizedFileURL
        guard file.pathComponents.starts(with: root.standardizedFileURL.pathComponents) else {
            task.didFailWithError(URLError(.noPermissionsToReadFile))
            return
        }
        do {
            let data = try Data(contentsOf: file, options: .mappedIfSafe)
            let headers = [
                "Content-Type": type,
                "Content-Length": String(data.count),
                "Access-Control-Allow-Origin": "*",
                "Content-Security-Policy": "default-src memory:; style-src memory: 'unsafe-inline'; "
                    + "img-src memory: data: blob:; frame-src 'none'; object-src 'none'; "
                    + "form-action 'none'; base-uri 'none'"
            ]
            guard let response = HTTPURLResponse(url: url, statusCode: 200,
                                                 httpVersion: "HTTP/1.1", headerFields: headers) else {
                throw URLError(.badServerResponse)
            }
            task.didReceive(response)
            task.didReceive(data)
            task.didFinish()
        } catch {
            task.didFailWithError(error)
        }
    }

    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) {
        // Bundled files are served synchronously, so no work remains in flight.
    }
}
