import Foundation

enum APIError: LocalizedError {
    case badResponse(String)
    case allMirrorsFailed

    var errorDescription: String? {
        switch self {
        case .badResponse(let message): message
        case .allMirrorsFailed: "Couldn't reach any YTS server. Check your connection and try again."
        }
    }
}

/// YTS client. Requests go to the last server that worked; on a network error or a non-JSON
/// response the next mirror is tried.
actor YtsAPI {
    static let shared = YtsAPI()

    static let mirrors = [
        "https://movies-api.accel.li/api/v2/",
        "https://yts.pw/api/v2/",
        "https://yts.gg/api/v2/",
    ]

    private var active = 0
    private let session: URLSession
    private let decoder = JSONDecoder()
    private var cache: [Int: Movie] = [:]

    var activeMirror: String { URL(string: Self.mirrors[active])?.host() ?? "" }

    init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 20
        session = URLSession(configuration: config)
    }

    func cached(_ id: Int) -> Movie? { cache[id] }

    func list(_ query: MovieQuery, page: Int = 1, limit: Int = 20) async throws -> MovieListData {
        var items = [
            URLQueryItem(name: "page", value: "\(page)"),
            URLQueryItem(name: "limit", value: "\(limit)"),
            URLQueryItem(name: "sort_by", value: query.sortBy.rawValue),
            URLQueryItem(name: "order_by", value: query.orderBy.rawValue),
            URLQueryItem(name: "with_rt_ratings", value: "true"),
        ]
        if let genre = query.genre { items.append(URLQueryItem(name: "genre", value: genre)) }
        if let quality = query.quality { items.append(URLQueryItem(name: "quality", value: quality)) }
        if query.minimumRating > 0 { items.append(URLQueryItem(name: "minimum_rating", value: "\(query.minimumRating)")) }
        let term = query.queryTerm.trimmingCharacters(in: .whitespacesAndNewlines)
        if !term.isEmpty { items.append(URLQueryItem(name: "query_term", value: term)) }

        let data: MovieListData = try await get("list_movies.json", items)
        remember(data.movies)
        return data
    }

    func details(_ id: Int) async throws -> Movie {
        let data: MovieDetailsData = try await get("movie_details.json", [
            URLQueryItem(name: "movie_id", value: "\(id)"),
            URLQueryItem(name: "with_images", value: "true"),
            URLQueryItem(name: "with_cast", value: "true"),
            URLQueryItem(name: "with_rt_ratings", value: "true"),
        ])
        guard let movie = data.movie else { throw APIError.badResponse("Movie not found") }
        cache[id] = movie
        return movie
    }

    func suggestions(_ id: Int) async throws -> [Movie] {
        let data: MovieListData = try await get("movie_suggestions.json", [URLQueryItem(name: "movie_id", value: "\(id)")])
        remember(data.movies)
        return data.movies
    }

    private func remember(_ movies: [Movie]) {
        for m in movies where cache[m.id]?.cast.isEmpty ?? true { cache[m.id] = m }
        if cache.count > 300 { cache.removeAll(keepingCapacity: true) }
    }

    private func get<T: Decodable>(_ path: String, _ items: [URLQueryItem]) async throws -> T {
        var lastError: Error = APIError.allMirrorsFailed
        let start = active
        for offset in Self.mirrors.indices {
            let index = (start + offset) % Self.mirrors.count
            guard var components = URLComponents(string: Self.mirrors[index] + path) else { continue }
            components.queryItems = items
            guard let url = components.url else { continue }
            do {
                let (body, response) = try await session.data(from: url)
                guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
                      http.value(forHTTPHeaderField: "Content-Type")?.contains("json") == true
                else { continue }
                let decoded = try decoder.decode(YtsResponse<T>.self, from: body)
                active = index
                guard decoded.status == "ok", let data = decoded.data else {
                    throw APIError.badResponse(decoded.statusMessage.isEmpty ? "Unexpected response" : decoded.statusMessage)
                }
                return data
            } catch let error as APIError {
                throw error
            } catch {
                if Task.isCancelled { throw CancellationError() }
                lastError = error
            }
        }
        throw lastError
    }
}
