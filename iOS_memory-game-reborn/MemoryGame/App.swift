import UIKit
import WebKit

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    private var game: GameViewController? {
        window?.rootViewController as? GameViewController
    }

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession,
               options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: windowScene)
        window.rootViewController = GameViewController()
        self.window = window
        window.makeKeyAndVisible()
    }

    func sceneWillResignActive(_ scene: UIScene) {
        game?.setActive(false)
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        game?.setActive(true)
    }

    func sceneDidDisconnect(_ scene: UIScene) {
        game?.disconnect()
    }
}

private final class GameViewController: UIViewController, WKNavigationDelegate {
    private var webView: WKWebView!
    private var network: GameNetwork?

    override var preferredStatusBarStyle: UIStatusBarStyle { .darkContent }

    override func loadView() {
        let configuration = WKWebViewConfiguration()
        configuration.setURLSchemeHandler(GameResources(), forURLScheme: GameResources.scheme)
        configuration.websiteDataStore = .nonPersistent()
        configuration.dataDetectorTypes = []

        webView = WKWebView(frame: .zero, configuration: configuration)
        webView.navigationDelegate = self
        webView.scrollView.contentInsetAdjustmentBehavior = .never
        webView.scrollView.bounces = false
        webView.isOpaque = false
        webView.backgroundColor = UIColor(named: "LaunchBackground")
        view = webView

        let messages = webView.configuration.userContentController
        messages.addScriptMessageHandler(GameBridge(presenter: self), contentWorld: .page, name: "native")
        startClient()
    }

    private func startClient() {
        disconnect()
        let client = GameNetwork(webView: webView)
        network = client
        webView.configuration.userContentController.addScriptMessageHandler(
            client, contentWorld: .page, name: "network"
        )
        webView.load(URLRequest(url: GameResources.entry))
    }

    func setActive(_ active: Bool) {
        guard isViewLoaded else { return }
        let event = active ? "nativeresume" : "nativepause"
        webView.evaluateJavaScript("window.dispatchEvent(new Event('\(event)'))", completionHandler: nil)
    }

    func disconnect() {
        guard let network else { return }
        network.invalidate()
        webView.configuration.userContentController.removeScriptMessageHandler(
            forName: "network", contentWorld: .page
        )
        self.network = nil
    }

    func webView(_ webView: WKWebView,
                 decidePolicyFor navigationAction: WKNavigationAction) async -> WKNavigationActionPolicy {
        // Only the bundled top-level document may access the native bridges.
        guard navigationAction.targetFrame?.isMainFrame == true,
              navigationAction.request.url == GameResources.entry else { return .cancel }
        return .allow
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        if network != nil { startClient() }
    }
}
