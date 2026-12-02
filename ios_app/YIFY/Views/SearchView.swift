import SwiftUI

struct SearchView: View {
    @Environment(SettingsStore.self) private var settings
    @State private var text = ""
    @State private var filters: MovieQuery
    @State private var pager: MoviePager
    @State private var effective: MovieQuery
    private let isGenreBrowse: Bool

    init(initialGenre: String? = nil) {
        let query = MovieQuery(genre: initialGenre)
        _filters = State(initialValue: query)
        _effective = State(initialValue: query)
        _pager = State(initialValue: MoviePager(query: query))
        isGenreBrowse = initialGenre != nil
    }

    private var isIdle: Bool { effective.queryTerm.isEmpty && !effective.hasFilters }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                FilterBar(filters: $filters)
                if isIdle {
                    IdleContent(text: $text, onSubmit: submit)
                } else if pager.movies.isEmpty, let error = pager.error {
                    MessageView(systemImage: "wifi.exclamationmark", title: "Search failed",
                                message: error.localizedDescription, actionTitle: "Retry") { pager.loadMore() }
                } else if pager.movies.isEmpty && pager.endReached {
                    MessageView(systemImage: "magnifyingglass", title: "No results",
                                message: "Try a different title or loosen the filters.")
                } else {
                    if pager.totalCount > 0 {
                        Text("\(pager.totalCount) movies")
                            .font(.footnote.weight(.medium))
                            .foregroundStyle(.secondary)
                            .padding(.horizontal)
                    }
                    MovieGrid(movies: pager.movies, onAppear: pager.loadMoreIfNeeded) { PagerFooter(pager: pager) }
                }
            }
            .padding(.top, 8)
        }
        .scrollDismissesKeyboard(.immediately)
        .navigationTitle(isGenreBrowse ? (filters.genre ?? "Search") : "Search")
        .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search movies, e.g. Inception")
        .onSubmit(of: .search) { submit(text) }
        .task(id: text) {
            try? await Task.sleep(for: .milliseconds(400))
            guard !Task.isCancelled else { return }
            apply()
        }
        .onChange(of: filters) { apply() }
        .onAppear { if !isIdle && pager.movies.isEmpty { pager.reset(effective) } }
    }

    private func submit(_ term: String) {
        text = term
        settings.addRecent(term)
        apply()
    }

    private func apply() {
        var query = filters
        query.queryTerm = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard query != effective else { return }
        effective = query
        if !isIdle { pager.reset(query) }
    }
}

private struct FilterBar: View {
    @Binding var filters: MovieQuery

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if filters.hasFilters {
                    Button { filters = MovieQuery() } label: {
                        Label("Reset", systemImage: "xmark").font(.subheadline.weight(.medium))
                    }
                    .buttonStyle(.bordered)
                    .clipShape(Capsule())
                }
                chip(filters.quality.map(Catalog.qualityLabel) ?? "Quality", selected: filters.quality != nil) {
                    Button("Any") { filters.quality = nil }
                    ForEach(Catalog.qualities, id: \.self) { q in
                        Button { filters.quality = q } label: { check(Catalog.qualityLabel(q), filters.quality == q) }
                    }
                }
                chip(filters.genre ?? "Genre", selected: filters.genre != nil) {
                    Button("Any") { filters.genre = nil }
                    ForEach(Catalog.genres, id: \.self) { g in
                        Button { filters.genre = g } label: { check(g, filters.genre == g) }
                    }
                }
                chip(filters.minimumRating > 0 ? "\(filters.minimumRating)+ ★" : "Rating", selected: filters.minimumRating > 0) {
                    Button("Any") { filters.minimumRating = 0 }
                    ForEach(Catalog.ratings, id: \.self) { r in
                        Button { filters.minimumRating = r } label: { check("\(r)+", filters.minimumRating == r) }
                    }
                }
                chip(filters.sortBy.label, selected: filters.sortBy != .dateAdded) {
                    ForEach(SortBy.allCases) { s in
                        Button { filters.sortBy = s } label: { check(s.label, filters.sortBy == s) }
                    }
                }
                chip(filters.orderBy.label, selected: filters.orderBy != .desc) {
                    ForEach(OrderBy.allCases) { o in
                        Button { filters.orderBy = o } label: { check(o.label, filters.orderBy == o) }
                    }
                }
            }
            .padding(.horizontal)
        }
    }

    @ViewBuilder
    private func check(_ title: String, _ on: Bool) -> some View {
        if on { Label(title, systemImage: "checkmark") } else { Text(title) }
    }

    private func chip<Content: View>(_ title: String, selected: Bool, @ViewBuilder content: () -> Content) -> some View {
        Menu(content: content) {
            HStack(spacing: 4) {
                Text(title)
                Image(systemName: "chevron.down").font(.caption2.weight(.bold))
            }
            .font(.subheadline.weight(.medium))
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .foregroundStyle(selected ? Color.white : Color.primary)
            .background(selected ? AnyShapeStyle(Color.brand) : AnyShapeStyle(Color(.secondarySystemBackground)), in: Capsule())
        }
    }
}

private struct IdleContent: View {
    @Environment(SettingsStore.self) private var settings
    @Binding var text: String
    let onSubmit: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            if !settings.recentSearches.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text("Recent searches").font(.headline)
                        Spacer()
                        Button("Clear") { settings.clearRecent() }.font(.subheadline)
                    }
                    ForEach(settings.recentSearches, id: \.self) { term in
                        HStack {
                            Button { onSubmit(term) } label: {
                                Label(term, systemImage: "clock.arrow.circlepath")
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            Button { settings.removeRecent(term) } label: {
                                Image(systemName: "xmark").font(.caption).foregroundStyle(.secondary)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.vertical, 8)
                    }
                }
            }
            VStack(alignment: .leading, spacing: 12) {
                Text("Browse by genre").font(.headline)
                FlowLayout(spacing: 8) {
                    ForEach(Catalog.genres, id: \.self) { genre in
                        NavigationLink(value: Route.search(genre: genre)) {
                            Text(genre)
                                .font(.subheadline.weight(.medium))
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(Color(.secondarySystemBackground), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.horizontal)
    }
}
