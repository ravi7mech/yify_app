import SafariServices
import SwiftUI

@MainActor
@Observable
final class DetailsModel {
    var movie: Movie
    var loading = true
    var error: Error?
    var suggestions: [Movie] = []

    init(preview: Movie) { movie = preview }

    func load(saved: SavedStore) async {
        if let cached = await YtsAPI.shared.cached(movie.id), !cached.cast.isEmpty { movie = cached }
        else if let stored = saved.movie(movie.id) { movie = stored }
        loading = true
        error = nil
        let id = movie.id
        async let similar = try? YtsAPI.shared.suggestions(id)
        do {
            let full = try await YtsAPI.shared.details(id)
            movie = full
            saved.refreshIfSaved(full)
        } catch {
            if !(error is CancellationError) { self.error = error }
        }
        loading = false
        suggestions = (await similar ?? []).filter { $0.id != id }
    }
}

struct DetailsView: View {
    @Environment(SavedStore.self) private var saved
    @Environment(\.openURL) private var openURL
    @State private var model: DetailsModel
    @State private var showTorrents = false
    @State private var showSubtitles = false
    @State private var safariURL: URL?
    @State private var viewerIndex: Int?
    @State private var toast: String?
    @State private var barSolid = false

    init(preview: Movie) {
        _model = State(initialValue: DetailsModel(preview: preview))
    }

    private var movie: Movie { model.movie }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                Header(movie: movie)
                    .onGeometryChange(for: Bool.self) { $0.frame(in: .scrollView).maxY < 160 } action: { solid in
                        withAnimation(.easeInOut(duration: 0.2)) { barSolid = solid }
                    }
                actions
                if model.loading && movie.torrents.isEmpty {
                    ProgressView().frame(maxWidth: .infinity)
                } else if let error = model.error, movie.torrents.isEmpty {
                    MessageView(systemImage: "wifi.exclamationmark", title: "Couldn't load details",
                                message: error.localizedDescription, actionTitle: "Retry") {
                        Task { await model.load(saved: saved) }
                    }
                }
                StatsCard(movie: movie)
                if !movie.movieDescription.isEmpty { Storyline(text: movie.movieDescription) }
                if !movie.screenshots.isEmpty { screenshots }
                if !movie.cast.isEmpty { castRow }
                if !movie.imdbCode.isEmpty { linksCard }
                if !model.suggestions.isEmpty { similar }
            }
            .padding(.bottom, 32)
        }
        .ignoresSafeArea(edges: .top)
        .navigationBarTitleDisplayMode(.inline)
        // Solid bar once the header scrolls away so content doesn't show through under the status bar.
        .toolbarBackground(barSolid ? .visible : .hidden, for: .navigationBar)
        .navigationTitle(barSolid ? movie.title : "")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                if let url = URL(string: movie.url), !movie.url.isEmpty {
                    ShareLink(item: url, subject: Text(movie.displayTitle)) {
                        Image(systemName: "square.and.arrow.up")
                    }
                }
            }
        }
        .task { await model.load(saved: saved) }
        .sheet(isPresented: $showTorrents) {
            TorrentSheet(movie: movie) { message in
                showTorrents = false
                flash(message)
            }
        }
        .sheet(isPresented: $showSubtitles) { subtitlesSheet }
        .sheet(item: $safariURL) { SafariView(url: $0).ignoresSafeArea() }
        .fullScreenCover(item: Binding(
            get: { viewerIndex.map { IdentifiedInt(id: $0) } },
            set: { viewerIndex = $0?.id }
        )) { start in
            ScreenshotViewer(urls: movie.screenshots.map(\.full), start: start.id)
        }
        .overlay(alignment: .bottom) {
            if let toast {
                Text(toast)
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 18).padding(.vertical, 12)
                    .background(.ultraThinMaterial, in: Capsule())
                    .padding(.bottom, 24)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
    }

    private func flash(_ message: String) {
        withAnimation { toast = message }
        Task {
            try? await Task.sleep(for: .seconds(2.5))
            withAnimation { toast = nil }
        }
    }

    private var actions: some View {
        HStack(spacing: 12) {
            Button { showTorrents = true } label: {
                Label("Download", systemImage: "arrow.down.circle.fill").frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .disabled(movie.torrents.isEmpty)

            if !movie.ytTrailerCode.isEmpty {
                Button { if let url = Links.youtube(movie.ytTrailerCode) { openURL(url) } } label: {
                    Label("Trailer", systemImage: "play.fill").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }

            Button { saved.toggle(movie) } label: {
                Image(systemName: saved.isSaved(movie.id) ? "bookmark.fill" : "bookmark")
                    .contentTransition(.symbolEffect(.replace))
            }
            .buttonStyle(.bordered)
            .sensoryFeedback(.selection, trigger: saved.isSaved(movie.id))
        }
        .controlSize(.large)
        .padding(.horizontal, 20)
    }

    private var screenshots: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Screenshots")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 12) {
                    ForEach(Array(movie.screenshots.enumerated()), id: \.offset) { index, shot in
                        Button { viewerIndex = index } label: {
                            RemoteImage(url: shot.thumb)
                                .frame(width: 260, height: 146)
                                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20)
            }
        }
    }

    private var castRow: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Cast")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 16) {
                    ForEach(movie.cast, id: \.self) { person in
                        Button {
                            if !person.imdbCode.isEmpty { safariURL = Links.imdbPerson(person.imdbCode) }
                        } label: {
                            VStack(spacing: 6) {
                                Group {
                                    if let image = person.imageUrl, !image.isEmpty {
                                        RemoteImage(url: image)
                                    } else {
                                        ZStack {
                                            Color(.secondarySystemBackground)
                                            Image(systemName: "person.fill").foregroundStyle(.secondary)
                                        }
                                    }
                                }
                                .frame(width: 72, height: 72)
                                .clipShape(Circle())
                                Text(person.name).font(.caption.weight(.semibold)).lineLimit(2)
                                Text(person.characterName).font(.caption2).foregroundStyle(.secondary).lineLimit(2)
                            }
                            .multilineTextAlignment(.center)
                            .frame(width: 88)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20)
            }
        }
    }

    private var linksCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("More")
            VStack(spacing: 0) {
                LinkRow(icon: "captions.bubble", title: "Subtitles", subtitle: "Find subtitles for this movie") { showSubtitles = true }
                Divider().padding(.leading, 56)
                LinkRow(icon: "film", title: "IMDb", subtitle: "Full credits, trivia and more") { safariURL = Links.imdbTitle(movie.imdbCode) }
                Divider().padding(.leading, 56)
                LinkRow(icon: "text.bubble", title: "Reviews", subtitle: "Read user reviews on IMDb") { safariURL = Links.imdbReviews(movie.imdbCode) }
                if let url = URL(string: movie.url), !movie.url.isEmpty {
                    Divider().padding(.leading, 56)
                    LinkRow(icon: "globe", title: "YTS page", subtitle: "Open this movie on the website") { safariURL = url }
                }
            }
            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
            .padding(.horizontal, 20)
        }
    }

    private var similar: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("You may also like")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 12) {
                    ForEach(model.suggestions) { m in
                        NavigationLink(value: Route.details(m)) { PosterCard(movie: m, width: 120) }
                            .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20)
            }
        }
    }

    private var subtitlesSheet: some View {
        NavigationStack {
            List {
                subtitleRow("YIFY Subtitles", "Subtitles matched to YTS releases", Links.yifySubtitles(movie.imdbCode))
                subtitleRow("YTS Subs", "Alternate YIFY subtitle mirror", Links.ytsSubs(movie.imdbCode))
                subtitleRow("OpenSubtitles", "Largest multilingual subtitle library", Links.openSubtitles(movie.imdbCode))
            }
            .navigationTitle("Subtitles")
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium])
    }

    private func subtitleRow(_ title: String, _ subtitle: String, _ url: URL?) -> some View {
        Button {
            showSubtitles = false
            Task {
                try? await Task.sleep(for: .milliseconds(350))
                safariURL = url
            }
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).foregroundStyle(.primary)
                Text(subtitle).font(.caption).foregroundStyle(.secondary)
            }
        }
    }
}

private struct Header: View {
    let movie: Movie

    var body: some View {
        ZStack(alignment: .bottomLeading) {
            Color.clear
                .frame(height: 340)
                .overlay { RemoteImage(url: movie.backdrop) }
                .clipped()
                .overlay { HeaderGradient(fadeStart: 0.7) }
            HStack(alignment: .bottom, spacing: 16) {
                RemoteImage(url: movie.poster)
                    .frame(width: 120, height: 180)
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .shadow(color: .black.opacity(0.35), radius: 12, y: 6)
                VStack(alignment: .leading, spacing: 8) {
                    Text(movie.title).font(.title2.weight(.heavy)).lineLimit(3)
                    Text([movie.year > 0 ? String(movie.year) : nil, movie.runtimeText,
                          movie.mpaRating.isEmpty ? nil : movie.mpaRating].compactMap { $0 }.joined(separator: " • "))
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    if !movie.genres.isEmpty {
                        Text(movie.genres.joined(separator: " · "))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)
                    }
                    if movie.rating > 0 {
                        ScoreRow(icon: "star.fill", tint: .imdbYellow, value: String(format: "%.1f", movie.rating),
                                 suffix: "/10", badge: "IMDb", badgeText: .black)
                    }
                    if let rt = movie.rtRating, rt > 0 {
                        // RT score is assumed to be on a 0–10 scale, like the IMDb rating.
                        ScoreRow(icon: "text.bubble.fill", tint: .rtRed, value: "\(Int((rt * 10).rounded()))",
                                 suffix: "%", badge: "RT", badgeText: .white)
                    }
                }
            }
            .padding(.horizontal, 20)
            .offset(y: 60)
        }
        .padding(.bottom, 60)
    }
}

private struct ScoreRow: View {
    let icon: String
    let tint: Color
    let value: String
    let suffix: String
    let badge: String
    let badgeText: Color

    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: icon).foregroundStyle(tint)
            HStack(alignment: .firstTextBaseline, spacing: 1) {
                Text(value).font(.headline)
                Text(suffix).font(.caption).foregroundStyle(.secondary)
            }
            Text(badge)
                .font(.caption2.weight(.black))
                .foregroundStyle(badgeText)
                .padding(.horizontal, 5).padding(.vertical, 1)
                .background(tint, in: RoundedRectangle(cornerRadius: 4))
        }
    }
}

private struct StatsCard: View {
    let movie: Movie

    var body: some View {
        let items: [(String, String, String)] = [
            movie.likeCount > 0 ? ("heart.fill", movie.likeCount.formatted(), "Likes") : nil,
            movie.downloadCount > 0 ? ("arrow.down.circle.fill", movie.downloadCount.formatted(), "Downloads") : nil,
            movie.language.isEmpty ? nil : ("globe", Locale.current.localizedString(forLanguageCode: movie.language) ?? movie.language.uppercased(), "Language"),
        ].compactMap { $0 }
        if !items.isEmpty {
            HStack {
                ForEach(items, id: \.2) { icon, value, label in
                    VStack(spacing: 4) {
                        Image(systemName: icon).foregroundStyle(Color.brand)
                        Text(value).font(.headline)
                        Text(label).font(.caption2).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.vertical, 14)
            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
            .padding(.horizontal, 20)
        }
    }
}

private struct SectionTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.title3.weight(.bold)).padding(.horizontal, 20)
    }
}

private struct Storyline: View {
    let text: String
    @State private var expanded = false

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionTitle("Storyline")
            Text(text)
                .font(.body)
                .foregroundStyle(.secondary)
                .lineLimit(expanded ? nil : 4)
                .padding(.horizontal, 20)
                .animation(.easeInOut, value: expanded)
            Button(expanded ? "Show less" : "Read more") { expanded.toggle() }
                .font(.subheadline.weight(.semibold))
                .padding(.horizontal, 20)
        }
    }
}

private struct LinkRow: View {
    let icon: String
    let title: String
    let subtitle: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 16) {
                Image(systemName: icon).foregroundStyle(Color.brand).frame(width: 24)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).foregroundStyle(.primary)
                    Text(subtitle).font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                Image(systemName: "arrow.up.right").font(.caption).foregroundStyle(.tertiary)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct IdentifiedInt: Identifiable { let id: Int }

extension URL: @retroactive Identifiable {
    public var id: String { absoluteString }
}

struct SafariView: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> SFSafariViewController { SFSafariViewController(url: url) }
    func updateUIViewController(_ controller: SFSafariViewController, context: Context) {}
}

private struct ScreenshotViewer: View {
    let urls: [String]
    @State var start: Int
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black.ignoresSafeArea()
            TabView(selection: $start) {
                ForEach(Array(urls.enumerated()), id: \.offset) { index, url in
                    RemoteImage(url: url, contentMode: .fit).tag(index)
                }
            }
            .tabViewStyle(.page)
            Button { dismiss() } label: {
                Image(systemName: "xmark.circle.fill").font(.title).symbolRenderingMode(.hierarchical).foregroundStyle(.white)
            }
            .padding()
        }
    }
}
