import SwiftUI

struct SavedView: View {
    @Environment(SavedStore.self) private var saved

    var body: some View {
        Group {
            if saved.movies.isEmpty {
                MessageView(
                    systemImage: "bookmark",
                    title: "No saved movies",
                    message: "Tap the bookmark on any movie to keep it here, even offline."
                )
            } else {
                List {
                    ForEach(saved.movies) { movie in
                        NavigationLink(value: Route.details(movie)) {
                            HStack(spacing: 14) {
                                RemoteImage(url: movie.poster)
                                    .frame(width: 60, height: 90)
                                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(movie.title).font(.headline).lineLimit(2)
                                    Text([movie.year > 0 ? String(movie.year) : nil, movie.runtimeText]
                                        .compactMap { $0 }.joined(separator: " • "))
                                        .font(.subheadline).foregroundStyle(.secondary)
                                    if movie.rating > 0 {
                                        Label(String(format: "%.1f", movie.rating), systemImage: "star.fill")
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(Color.imdbYellow)
                                    }
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                    .onDelete { offsets in
                        offsets.map { saved.movies[$0].id }.forEach(saved.remove)
                    }
                }
                .listStyle(.plain)
            }
        }
        .navigationTitle("Saved")
    }
}

struct SettingsView: View {
    @Environment(SettingsStore.self) private var settings
    @State private var mirror = ""
    @State private var cacheCleared = false

    var body: some View {
        @Bindable var settings = settings
        Form {
            Section("Appearance") {
                Picker("Theme", selection: $settings.themeMode) {
                    ForEach(ThemeMode.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
            }
            Section("Data") {
                Button(role: .destructive) { settings.clearRecent() } label: {
                    LabeledContent("Clear search history", value: "\(settings.recentSearches.count) recent")
                }
                .disabled(settings.recentSearches.isEmpty)
                Button {
                    URLCache.shared.removeAllCachedResponses()
                    cacheCleared = true
                } label: {
                    LabeledContent("Clear image cache", value: cacheCleared ? "Cleared" : "")
                }
                LabeledContent("Movie source", value: mirror)
            }
            Section("About") {
                LabeledContent("YIFY Browser", value: "Version \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")")
                Link(destination: Links.repo) {
                    LabeledContent("Source code", value: "github.com/ravi7mech/yify_app")
                }
            }
        }
        .navigationTitle("Settings")
        .task { mirror = await YtsAPI.shared.activeMirror }
    }
}
