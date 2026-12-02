import Foundation

enum Links {
    private static let trackers = [
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://open.stealth.si:80/announce",
        "udp://open.demonii.com:1337/announce",
        "https://tracker.moeblog.cn:443/announce",
        "udp://open.dstud.io:6969/announce",
        "udp://tracker.srv00.com:6969/announce",
        "https://tracker.zhuqiy.com:443/announce",
        "https://tracker.pmman.tech:443/announce",
    ]

    private static func encode(_ s: String) -> String {
        s.addingPercentEncoding(withAllowedCharacters: .alphanumerics.union(CharacterSet(charactersIn: "-._~"))) ?? s
    }

    static func magnet(_ movie: Movie, _ torrent: Torrent) -> String {
        let name = encode("\(movie.displayTitle) [\(torrent.quality)] [YTS]")
        let tr = trackers.map { "&tr=" + encode($0) }.joined()
        return "magnet:?xt=urn:btih:\(torrent.hash)&dn=\(name)\(tr)"
    }

    static func imdbTitle(_ code: String) -> URL? { URL(string: "https://www.imdb.com/title/\(code)/") }
    static func imdbReviews(_ code: String) -> URL? { URL(string: "https://www.imdb.com/title/\(code)/reviews/") }
    static func imdbPerson(_ code: String) -> URL? {
        URL(string: code.hasPrefix("nm") ? "https://www.imdb.com/name/\(code)/" : "https://www.imdb.com/name/nm\(code)/")
    }
    static func youtube(_ code: String) -> URL? { URL(string: "https://www.youtube.com/watch?v=\(code)") }
    static func yifySubtitles(_ imdb: String) -> URL? { URL(string: "https://yifysubtitles.ch/movie-imdb/\(imdb)") }
    static func openSubtitles(_ imdb: String) -> URL? {
        URL(string: "https://www.opensubtitles.org/en/search/imdbid-\(imdb.replacingOccurrences(of: "tt", with: ""))")
    }
    static func ytsSubs(_ imdb: String) -> URL? { URL(string: "https://yts-subs.com/movie-imdb/\(imdb)") }
    static let repo = URL(string: "https://github.com/ravi7mech/yify_app")!
}
