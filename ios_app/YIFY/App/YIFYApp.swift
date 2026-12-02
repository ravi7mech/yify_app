import SwiftUI

@main
struct YIFYApp: App {
    @State private var saved = SavedStore()
    @State private var settings = SettingsStore()

    init() {
        // AsyncImage loads through URLSession.shared, so a larger shared cache keeps posters around.
        URLCache.shared = URLCache(memoryCapacity: 64 * 1024 * 1024, diskCapacity: 256 * 1024 * 1024)
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(saved)
                .environment(settings)
                .preferredColorScheme(settings.themeMode.colorScheme)
                .tint(.brand)
        }
    }
}

enum Route: Hashable {
    case details(Movie)
    case browse(title: String, query: MovieQuery)
    case search(genre: String)
}

struct RootView: View {
    enum Tab: Hashable { case discover, search, saved, settings }

    @State private var tab: Tab = .discover

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack { DiscoverView(onSearch: { tab = .search }).withRoutes() }
                .tabItem { Label("Discover", systemImage: "safari") }
                .tag(Tab.discover)
            NavigationStack { SearchView().withRoutes() }
                .tabItem { Label("Search", systemImage: "magnifyingglass") }
                .tag(Tab.search)
            NavigationStack { SavedView().withRoutes() }
                .tabItem { Label("Saved", systemImage: "bookmark") }
                .tag(Tab.saved)
            NavigationStack { SettingsView() }
                .tabItem { Label("Settings", systemImage: "gearshape") }
                .tag(Tab.settings)
        }
    }
}

extension View {
    func withRoutes() -> some View {
        navigationDestination(for: Route.self) { route in
            switch route {
            case .details(let movie): DetailsView(preview: movie)
            case .browse(let title, let query): BrowseView(title: title, query: query)
            case .search(let genre): SearchView(initialGenre: genre)
            }
        }
    }
}
