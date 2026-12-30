import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    init() {
        KoinInit_iosKt.startKoinForIos()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}