import SwiftUI

extension Color {
    static let brand = Color(red: 0x6A / 255, green: 0xC0 / 255, blue: 0x45 / 255)
    static let imdbYellow = Color(red: 0xF5 / 255, green: 0xC5 / 255, blue: 0x18 / 255)
    static let rtRed = Color(red: 0xF7 / 255, green: 0x38 / 255, blue: 0x15 / 255)
    static let gradientViolet = Color(red: 0x6A / 255, green: 0x11 / 255, blue: 0xCB / 255)
    static let gradientMagenta = Color(red: 0xD6 / 255, green: 0x2F / 255, blue: 0x8C / 255)
    static let gradientOrange = Color(red: 0xFF / 255, green: 0x8A / 255, blue: 0x00 / 255)
}

/// Colourful scrim for image headers, matching the Android app: a diagonal violet → magenta → orange
/// tint, a dark band at the top for status-bar legibility, and a fade into the background at the bottom.
struct HeaderGradient: View {
    var fadeStart: CGFloat = 0.6

    var body: some View {
        ZStack {
            LinearGradient(
                stops: [
                    .init(color: .gradientViolet.opacity(0.75), location: 0),
                    .init(color: .gradientMagenta.opacity(0.35), location: 0.5),
                    .init(color: .gradientOrange.opacity(0.6), location: 1),
                ],
                startPoint: .topLeading,
                endPoint: UnitPoint(x: 1, y: 0.75)
            )
            LinearGradient(
                stops: [
                    .init(color: .black.opacity(0.45), location: 0),
                    .init(color: .clear, location: 0.25),
                    .init(color: Color(.systemBackground).opacity(0.5), location: fadeStart),
                    .init(color: Color(.systemBackground), location: 1),
                ],
                startPoint: .top,
                endPoint: .bottom
            )
        }
        .allowsHitTesting(false)
    }
}
