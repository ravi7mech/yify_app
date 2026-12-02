import SwiftUI

struct RemoteImage: View {
    let url: String
    var contentMode: ContentMode = .fill

    var body: some View {
        AsyncImage(url: URL(string: url), transaction: Transaction(animation: .easeOut(duration: 0.25))) { phase in
            switch phase {
            case .success(let image):
                image.resizable().aspectRatio(contentMode: contentMode)
            case .failure:
                ZStack {
                    Color(.secondarySystemBackground)
                    Image(systemName: "film").font(.title2).foregroundStyle(.tertiary)
                }
            default:
                ShimmerView()
            }
        }
    }
}

struct ShimmerView: View {
    @State private var phase: CGFloat = -1

    var body: some View {
        Color(.secondarySystemBackground)
            .overlay {
                GeometryReader { geo in
                    LinearGradient(colors: [.clear, .white.opacity(0.18), .clear], startPoint: .leading, endPoint: .trailing)
                        .frame(width: geo.size.width * 0.6)
                        .offset(x: phase * geo.size.width * 1.6)
                }
            }
            .clipped()
            .onAppear {
                withAnimation(.linear(duration: 1.2).repeatForever(autoreverses: false)) { phase = 1 }
            }
    }
}

struct RatingBadge: View {
    let rating: Double

    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: "star.fill").font(.system(size: 9, weight: .bold)).foregroundStyle(Color.imdbYellow)
            Text(String(format: "%.1f", rating)).font(.caption2.weight(.bold)).foregroundStyle(.white)
        }
        .padding(.horizontal, 6)
        .padding(.vertical, 3)
        .background(.black.opacity(0.65), in: Capsule())
    }
}

struct PosterCard: View {
    let movie: Movie
    var width: CGFloat? = 128

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Color.clear
                .aspectRatio(2 / 3, contentMode: .fit)
                .overlay { RemoteImage(url: movie.poster) }
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(alignment: .topLeading) {
                    if movie.rating > 0 { RatingBadge(rating: movie.rating).padding(6) }
                }
                .shadow(color: .black.opacity(0.18), radius: 6, y: 3)
            Text(movie.title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(1)
            Text(verbatim: movie.year > 0 ? String(movie.year) : " ")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .frame(width: width)
        .contentShape(Rectangle())
    }
}

struct MovieGrid<Footer: View>: View {
    let movies: [Movie]
    var onAppear: (Movie) -> Void = { _ in }
    @ViewBuilder var footer: () -> Footer

    private let columns = [GridItem(.adaptive(minimum: 104, maximum: 180), spacing: 14)]

    var body: some View {
        LazyVGrid(columns: columns, spacing: 18) {
            ForEach(movies) { movie in
                NavigationLink(value: Route.details(movie)) {
                    PosterCard(movie: movie, width: nil)
                }
                .buttonStyle(.plain)
                .onAppear { onAppear(movie) }
            }
        }
        .padding(.horizontal)
        footer()
    }
}

struct PagerFooter: View {
    let pager: MoviePager

    var body: some View {
        Group {
            if pager.isLoading {
                ProgressView().padding(24)
            } else if let error = pager.error {
                VStack(spacing: 8) {
                    Text(error.localizedDescription).font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    Button("Retry") { pager.loadMore() }.buttonStyle(.bordered)
                }
                .padding(24)
            }
        }
        .frame(maxWidth: .infinity)
    }
}

struct MessageView: View {
    let systemImage: String
    let title: String
    var message: String?
    var actionTitle: String?
    var action: (() -> Void)?

    var body: some View {
        ContentUnavailableView {
            Label(title, systemImage: systemImage)
        } description: {
            if let message { Text(message) }
        } actions: {
            if let actionTitle, let action {
                Button(actionTitle, action: action).buttonStyle(.borderedProminent)
            }
        }
    }
}

struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0, maxX: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > width, x > 0 { x = 0; y += rowHeight + spacing; rowHeight = 0 }
            x += size.width + spacing
            maxX = max(maxX, x - spacing)
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: maxX, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x + size.width > bounds.maxX, x > bounds.minX { x = bounds.minX; y += rowHeight + spacing; rowHeight = 0 }
            view.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}
