import Foundation
import Observation
import SwiftUI

/// Bookmarked movies, persisted as JSON in Application Support so they work offline.
@MainActor
@Observable
final class SavedStore {
    private(set) var movies: [Movie] = []

    private let fileURL: URL = {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("saved_movies.json")
    }()

    init() {
        if let data = try? Data(contentsOf: fileURL),
           let list = try? JSONDecoder().decode([Movie].self, from: data) {
            movies = list
        }
    }

    func isSaved(_ id: Int) -> Bool { movies.contains { $0.id == id } }

    func movie(_ id: Int) -> Movie? { movies.first { $0.id == id } }

    func toggle(_ movie: Movie) {
        if isSaved(movie.id) { remove(movie.id) } else { movies.insert(movie, at: 0); persist() }
    }

    /// Refreshes a bookmarked movie with newer details (seeds/peers, cast).
    func refreshIfSaved(_ movie: Movie) {
        guard let index = movies.firstIndex(where: { $0.id == movie.id }) else { return }
        movies[index] = movie
        persist()
    }

    func remove(_ id: Int) {
        movies.removeAll { $0.id == id }
        persist()
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(movies) { try? data.write(to: fileURL, options: .atomic) }
    }
}

enum ThemeMode: String, CaseIterable, Identifiable {
    case system, light, dark
    var id: String { rawValue }
    var label: String { rawValue.capitalized }
    var colorScheme: ColorScheme? {
        switch self {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }
}

@MainActor
@Observable
final class SettingsStore {
    private let defaults = UserDefaults.standard

    var themeMode: ThemeMode {
        didSet { defaults.set(themeMode.rawValue, forKey: "theme_mode") }
    }

    private(set) var recentSearches: [String] {
        didSet { defaults.set(recentSearches, forKey: "recent_searches") }
    }

    init() {
        themeMode = ThemeMode(rawValue: defaults.string(forKey: "theme_mode") ?? "") ?? .system
        recentSearches = defaults.stringArray(forKey: "recent_searches") ?? []
    }

    func addRecent(_ term: String) {
        let clean = term.trimmingCharacters(in: .whitespacesAndNewlines)
        guard clean.count >= 2 else { return }
        recentSearches = Array(([clean] + recentSearches.filter { $0.caseInsensitiveCompare(clean) != .orderedSame }).prefix(10))
    }

    func removeRecent(_ term: String) { recentSearches.removeAll { $0 == term } }
    func clearRecent() { recentSearches = [] }
}
