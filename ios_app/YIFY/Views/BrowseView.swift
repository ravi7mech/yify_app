import SwiftUI

struct BrowseView: View {
    let title: String
    @State private var pager: MoviePager

    init(title: String, query: MovieQuery) {
        self.title = title
        _pager = State(initialValue: MoviePager(query: query))
    }

    var body: some View {
        ScrollView {
            if pager.movies.isEmpty, let error = pager.error {
                MessageView(systemImage: "wifi.exclamationmark", title: "Can't load movies",
                            message: error.localizedDescription, actionTitle: "Retry") { pager.loadMore() }
                    .padding(.top, 80)
            } else if pager.movies.isEmpty && pager.endReached {
                MessageView(systemImage: "film.stack", title: "No movies found").padding(.top, 80)
            } else {
                MovieGrid(movies: pager.movies, onAppear: pager.loadMoreIfNeeded) { PagerFooter(pager: pager) }
                    .padding(.top, 8)
            }
        }
        .refreshable { await pager.refresh() }
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.large)
        .task { if pager.movies.isEmpty && !pager.isLoading { pager.loadMore() } }
    }
}
