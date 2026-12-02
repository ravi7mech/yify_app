import Foundation

enum SortBy: String, CaseIterable, Identifiable, Hashable {
    case dateAdded = "date_added"
    case rating
    case downloads = "download_count"
    case likes = "like_count"
    case year
    case title
    case seeds
    case peers

    var id: String { rawValue }

    var label: String {
        switch self {
        case .dateAdded: "Recently added"
        case .rating: "IMDb rating"
        case .downloads: "Most downloaded"
        case .likes: "Most liked"
        case .year: "Release year"
        case .title: "Title"
        case .seeds: "Seeds"
        case .peers: "Peers"
        }
    }
}

enum OrderBy: String, CaseIterable, Identifiable, Hashable {
    case desc, asc
    var id: String { rawValue }
    var label: String { self == .desc ? "Descending" : "Ascending" }
}

struct MovieQuery: Hashable {
    var queryTerm = ""
    var genre: String?
    var quality: String?
    var minimumRating = 0
    var sortBy: SortBy = .dateAdded
    var orderBy: OrderBy = .desc

    var hasFilters: Bool {
        genre != nil || quality != nil || minimumRating > 0 || sortBy != .dateAdded || orderBy != .desc
    }
}

enum Catalog {
    static let genres = [
        "Action", "Adventure", "Animation", "Biography", "Comedy", "Crime", "Documentary",
        "Drama", "Family", "Fantasy", "Film-Noir", "History", "Horror", "Music", "Musical",
        "Mystery", "Romance", "Sci-Fi", "Sport", "Thriller", "War", "Western",
    ]
    static let qualities = ["480p", "720p", "1080p", "1080p.x265", "2160p", "3D"]
    static func qualityLabel(_ api: String) -> String { api.replacingOccurrences(of: ".", with: " ") }
    static let ratings = Array(1...9)
}
