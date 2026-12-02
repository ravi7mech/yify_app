import SwiftUI
import UIKit

struct TorrentSheet: View {
    let movie: Movie
    let onMessage: (String) -> Void
    @Environment(\.openURL) private var openURL

    private static func rank(_ quality: String) -> Int {
        switch quality {
        case "2160p": 4
        case "1080p": 3
        case "3D": 2
        case "720p": 1
        default: 0
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    ForEach(movie.torrents.sorted { Self.rank($0.quality) > Self.rank($1.quality) }, id: \.self) { torrent in
                        card(torrent)
                    }
                }
                .padding()
            }
            .navigationTitle("Choose a version")
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func card(_ torrent: Torrent) -> some View {
        let magnet = Links.magnet(movie, torrent)
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(torrent.quality).font(.title3.weight(.bold))
                        if !torrent.type.isEmpty {
                            Text(torrent.type.capitalized)
                                .font(.caption.weight(.semibold))
                                .padding(.horizontal, 6).padding(.vertical, 2)
                                .background(Color.brand.opacity(0.18), in: Capsule())
                        }
                    }
                    Text([torrent.size, torrent.videoCodec, torrent.audioChannels.isEmpty ? "" : "\(torrent.audioChannels) ch",
                          torrent.bitDepth.isEmpty ? "" : "\(torrent.bitDepth)-bit"]
                        .filter { !$0.isEmpty }.joined(separator: " • "))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                SeedHealth(seeds: torrent.seeds, peers: torrent.peers)
            }
            HStack(spacing: 8) {
                Button {
                    guard let url = URL(string: magnet) else { return }
                    openURL(url) { accepted in
                        if !accepted {
                            UIPasteboard.general.string = magnet
                            onMessage("No torrent app found — magnet link copied")
                        }
                    }
                } label: {
                    Label("Magnet", systemImage: "link").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)

                Button {
                    if let url = URL(string: torrent.url) { openURL(url) }
                } label: {
                    Label(".torrent", systemImage: "arrow.down.doc").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)

                Menu {
                    Button("Copy magnet link", systemImage: "doc.on.doc") {
                        UIPasteboard.general.string = magnet
                        onMessage("Magnet link copied")
                    }
                    ShareLink(item: "\(movie.displayTitle) • \(torrent.quality) \(torrent.type) • \(torrent.size)\n\(magnet)") {
                        Label("Share", systemImage: "square.and.arrow.up")
                    }
                } label: {
                    Image(systemName: "ellipsis").frame(width: 28, height: 20)
                }
                .buttonStyle(.bordered)
            }
            .controlSize(.regular)
        }
        .padding(16)
        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

private struct SeedHealth: View {
    let seeds: Int
    let peers: Int

    var body: some View {
        let color: Color = seeds >= 50 ? .green : seeds >= 10 ? .yellow : .red
        VStack(alignment: .trailing, spacing: 2) {
            HStack(spacing: 6) {
                Circle().fill(color).frame(width: 8, height: 8)
                Text("\(seeds) seeds").font(.caption.weight(.semibold))
            }
            Text("\(peers) peers").font(.caption2).foregroundStyle(.secondary)
        }
    }
}
