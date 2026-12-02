import SwiftUI

struct Shelf: Identifiable {
    let id: String
    let title: String
    let query: MovieQuery
    var movies: [Movie] = []
    var loading = true
    var error: Error?
}

@MainActor
@Observable
final class DiscoverModel {
    var hero = Shelf(id: "hero", title: "Featured", query: MovieQuery(minimumRating: 6))
    var shelves: [Shelf] = [
        Shelf(id: "latest", title: "Latest uploads", query: MovieQuery()),
        Shelf(id: "top", title: "Top rated", query: MovieQuery(sortBy: .rating)),
        Shelf(id: "uhd", title: "Fresh in 4K", query: MovieQuery(quality: "2160p")),
        Shelf(id: "downloads", title: "Most downloaded", query: MovieQuery(sortBy: .downloads)),
        Shelf(id: "action", title: "Action", query: MovieQuery(genre: "Action", minimumRating: 5)),
        Shelf(id: "comedy", title: "Comedy", query: MovieQuery(genre: "Comedy", minimumRating: 5)),
        Shelf(id: "liked", title: "Fan favourites", query: MovieQuery(sortBy: .likes)),
        Shelf(id: "scifi", title: "Sci-Fi", query: MovieQuery(genre: "Sci-Fi", minimumRating: 5)),
        Shelf(id: "horror", title: "Horror", query: MovieQuery(genre: "Horror", minimumRating: 5)),
        Shelf(id: "animation", title: "Animation", query: MovieQuery(genre: "Animation", minimumRating: 5)),
    ]
    private var loaded = false

    var allFailed: Bool { hero.error != nil && shelves.allSatisfy { $0.error != nil } }

    func loadIfNeeded() async {
        guard !loaded else { return }
        loaded = true
        await load()
    }

    func load() async {
        let current = shelves
        let heroTask = Task { await Self.fetch(hero, limit: 8) }
        await withTaskGroup(of: (Int, Shelf).self) { group in
            for (index, shelf) in current.enumerated() {
                group.addTask { (index, await Self.fetch(shelf, limit: 20)) }
            }
            hero = await heroTask.value
            for await (index, shelf) in group { shelves[index] = shelf }
        }
    }

    private nonisolated static func fetch(_ shelf: Shelf, limit: Int) async -> Shelf {
        var copy = shelf
        do {
            let movies = try await YtsAPI.shared.list(shelf.query, page: 1, limit: limit).movies
            var seen = Set<Int>()
            copy.movies = movies.filter { seen.insert($0.id).inserted }
            copy.error = nil
        } catch {
            if copy.movies.isEmpty { copy.error = error }
        }
        copy.loading = false
        return copy
    }
}

struct DiscoverView: View {
    var onSearch: () -> Void = {}
    @State private var model = DiscoverModel()
    @State private var barProgress: CGFloat = 0

    var body: some View {
        Group {
            if model.allFailed {
                MessageView(
                    systemImage: "wifi.exclamationmark",
                    title: "Can't load movies",
                    message: model.hero.error?.localizedDescription,
                    actionTitle: "Retry"
                ) {
                    Task { await model.load() }
                }
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 28) {
                        HeroCarousel(shelf: model.hero)
                            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .scrollView).minY } action: { offset in
                                updateBar(heroOffset: offset)
                            }
                        GenreChips()
                        ForEach(model.shelves) { shelf in
                            ShelfRow(shelf: shelf)
                        }
                    }
                    .padding(.bottom, 24)
                }
                .ignoresSafeArea(edges: .top)
                .refreshable { await model.load() }
            }
        }
        .overlay(alignment: .top) {
            if !model.allFailed {
                DiscoverTopBar(progress: barProgress, onSearch: onSearch, topInset: Self.statusBarInset)
                    .ignoresSafeArea(edges: .top)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .task { await model.loadIfNeeded() }
    }

    private func updateBar(heroOffset: CGFloat) {
        // Start fading in halfway down the hero; fully solid just before it leaves the screen.
        let start: CGFloat = 220, end: CGFloat = 400
        let progress = min(max((-heroOffset - start) / (end - start), 0), 1)
        if abs(progress - barProgress) > 0.01 || (progress != barProgress && (progress == 0 || progress == 1)) {
            barProgress = progress
        }
    }

    private static var statusBarInset: CGFloat {
        UIApplication.shared.connectedScenes
            .compactMap { ($0 as? UIWindowScene)?.keyWindow }
            .first?.safeAreaInsets.top ?? 47
    }
}

/// Matches the Android Discover top bar: transparent over the hero, solid once scrolled past it.
private struct DiscoverTopBar: View {
    let progress: CGFloat
    let onSearch: () -> Void
    let topInset: CGFloat

    private var opaque: Bool { progress > 0.5 }

    var body: some View {
        HStack {
            (Text("YIFY").font(.title2.weight(.black)).foregroundColor(.brand)
                + Text(" Browser").font(.title2.weight(.light)).foregroundColor(opaque ? .primary : .white))
            Spacer()
            Button(action: onSearch) {
                Image(systemName: "magnifyingglass")
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(opaque ? Color.primary : Color.white)
                    .frame(width: 44, height: 44)
            }
            .accessibilityLabel("Search")
        }
        .padding(.horizontal, 16)
        .frame(height: 52)
        .frame(maxWidth: .infinity)
        .padding(.top, topInset)
        .background {
            Rectangle().fill(Color(.systemBackground)).opacity(progress)
                .overlay(alignment: .bottom) { Divider().opacity(progress) }
                .ignoresSafeArea(edges: .top)
        }
        .animation(.easeInOut(duration: 0.2), value: opaque)
    }
}

private struct HeroCarousel: View {
    let shelf: Shelf
    @State private var selection = 0

    var body: some View {
        ZStack(alignment: .bottom) {
            if shelf.movies.isEmpty {
                ShimmerView()
            } else {
                TabView(selection: $selection) {
                    ForEach(Array(shelf.movies.enumerated()), id: \.element.id) { index, movie in
                        HeroPage(movie: movie).tag(index)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                HStack(spacing: 6) {
                    ForEach(shelf.movies.indices, id: \.self) { i in
                        Capsule()
                            .fill(i == selection ? Color.primary : Color.secondary.opacity(0.4))
                            .frame(width: i == selection ? 18 : 6, height: 6)
                    }
                }
                .animation(.spring(duration: 0.3), value: selection)
                .padding(.bottom, 4)
            }
        }
        .frame(height: 520)
        .task(id: shelf.movies.count) {
            guard shelf.movies.count > 1 else { return }
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(6))
                if Task.isCancelled { break }
                withAnimation(.easeInOut) { selection = (selection + 1) % shelf.movies.count }
            }
        }
    }
}

private struct HeroPage: View {
    let movie: Movie

    var body: some View {
        NavigationLink(value: Route.details(movie)) {
            ZStack(alignment: .bottomLeading) {
                Color.clear.overlay { RemoteImage(url: movie.backdrop) }.clipped()
                HeaderGradient(fadeStart: 0.55)
                HStack(alignment: .bottom, spacing: 16) {
                    RemoteImage(url: movie.poster)
                        .frame(width: 110, height: 165)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .shadow(color: .black.opacity(0.35), radius: 10, y: 6)
                    VStack(alignment: .leading, spacing: 6) {
                        Text(movie.title)
                            .font(.title2.weight(.heavy))
                            .lineLimit(2)
                        HStack(spacing: 8) {
                            if movie.year > 0 { Text(String(movie.year)) }
                            if let runtime = movie.runtimeText { Text("• \(runtime)") }
                            if movie.rating > 0 {
                                Label(String(format: "%.1f", movie.rating), systemImage: "star.fill")
                                    .labelStyle(.titleAndIcon)
                                    .foregroundStyle(Color.imdbYellow)
                            }
                        }
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.secondary)
                        Text(movie.genres.prefix(3).joined(separator: " · "))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }
                .foregroundStyle(.primary)
                .padding(.horizontal, 20)
                .padding(.bottom, 28)
            }
        }
        .buttonStyle(.plain)
    }
}

private struct GenreChips: View {
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Catalog.genres, id: \.self) { genre in
                    NavigationLink(value: Route.browse(title: genre, query: MovieQuery(genre: genre))) {
                        Text(genre)
                            .font(.subheadline.weight(.medium))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .overlay(Capsule().strokeBorder(Color.secondary.opacity(0.5)))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal)
        }
        .padding(.top, -8)
    }
}

private struct ShelfRow: View {
    let shelf: Shelf

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(shelf.title).font(.title3.weight(.bold))
                Spacer()
                NavigationLink(value: Route.browse(title: shelf.title, query: shelf.query)) {
                    HStack(spacing: 2) {
                        Text("See all")
                        Image(systemName: "chevron.right")
                    }
                    .font(.subheadline.weight(.semibold))
                }
            }
            .padding(.horizontal)

            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(alignment: .top, spacing: 14) {
                    if shelf.loading && shelf.movies.isEmpty {
                        ForEach(0..<5, id: \.self) { _ in
                            ShimmerView()
                                .frame(width: 128, height: 192)
                                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                    } else if let error = shelf.error {
                        Text(error.localizedDescription)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .frame(height: 80)
                    } else {
                        ForEach(shelf.movies) { movie in
                            NavigationLink(value: Route.details(movie)) { PosterCard(movie: movie) }
                                .buttonStyle(.plain)
                        }
                    }
                }
                .padding(.horizontal)
            }
        }
    }
}
