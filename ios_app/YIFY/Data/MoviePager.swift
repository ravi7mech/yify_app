import Foundation
import Observation

/// Infinite-scroll loader for a movie query.
@MainActor
@Observable
final class MoviePager {
    static let pageSize = 24

    private(set) var movies: [Movie] = []
    private(set) var isLoading = false
    private(set) var endReached = false
    private(set) var error: Error?
    private(set) var totalCount = 0

    private(set) var query: MovieQuery
    private var page = 0
    private var seen = Set<Int>()
    private var task: Task<Void, Never>?

    init(query: MovieQuery) { self.query = query }

    func reset(_ query: MovieQuery) {
        task?.cancel()
        self.query = query
        movies = []; seen = []; page = 0; endReached = false; error = nil; isLoading = false; totalCount = 0
        loadMore()
    }

    func loadMoreIfNeeded(current movie: Movie) {
        guard let index = movies.firstIndex(of: movie), index >= movies.count - 8 else { return }
        loadMore()
    }

    func loadMore() {
        guard !isLoading, !endReached else { return }
        isLoading = true
        error = nil
        let next = page + 1
        let query = query
        task = Task {
            do {
                let data = try await YtsAPI.shared.list(query, page: next, limit: Self.pageSize)
                guard !Task.isCancelled else { return }
                // Lists sorted by upload date can shift between pages; drop duplicates.
                movies += data.movies.filter { seen.insert($0.id).inserted }
                page = next
                totalCount = data.movieCount
                endReached = data.movies.isEmpty || next * Self.pageSize >= data.movieCount
            } catch {
                guard !Task.isCancelled else { return }
                self.error = error
            }
            isLoading = false
        }
    }

    func refresh() async {
        reset(query)
        await task?.value
    }
}
