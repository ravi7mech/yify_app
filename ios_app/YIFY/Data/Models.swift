import Foundation

struct YtsResponse<T: Decodable>: Decodable {
    let status: String
    let statusMessage: String
    let data: T?

    enum CodingKeys: String, CodingKey {
        case status, data
        case statusMessage = "status_message"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? ""
        statusMessage = try c.decodeIfPresent(String.self, forKey: .statusMessage) ?? ""
        data = try? c.decodeIfPresent(T.self, forKey: .data)
    }
}

struct MovieListData: Decodable {
    let movieCount: Int
    let limit: Int
    let pageNumber: Int
    let movies: [Movie]

    enum CodingKeys: String, CodingKey {
        case limit, movies
        case movieCount = "movie_count"
        case pageNumber = "page_number"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        movieCount = try c.decodeIfPresent(Int.self, forKey: .movieCount) ?? 0
        limit = try c.decodeIfPresent(Int.self, forKey: .limit) ?? 0
        pageNumber = try c.decodeIfPresent(Int.self, forKey: .pageNumber) ?? 1
        movies = try c.decodeIfPresent([Movie].self, forKey: .movies) ?? []
    }
}

struct MovieDetailsData: Decodable {
    let movie: Movie?
}

struct Movie: Codable, Identifiable, Hashable {
    var id: Int
    var url = ""
    var imdbCode = ""
    var title = ""
    var titleLong = ""
    var year = 0
    var rating = 0.0
    var rtRating: Double?
    var rtCriticsRating: Double?
    var runtime = 0
    var genres: [String] = []
    var summary = ""
    var descriptionFull = ""
    var descriptionIntro = ""
    var synopsis = ""
    var ytTrailerCode = ""
    var language = ""
    var mpaRating = ""
    var likeCount = 0
    var downloadCount = 0
    var backgroundImage = ""
    var backgroundImageOriginal = ""
    var smallCoverImage = ""
    var mediumCoverImage = ""
    var largeCoverImage = ""
    var mediumScreenshot1 = ""
    var mediumScreenshot2 = ""
    var mediumScreenshot3 = ""
    var largeScreenshot1 = ""
    var largeScreenshot2 = ""
    var largeScreenshot3 = ""
    var dateUploadedUnix: Int64 = 0
    var cast: [Cast] = []
    var torrents: [Torrent] = []

    enum CodingKeys: String, CodingKey {
        case id, url, title, year, rating, runtime, genres, summary, synopsis, language, cast, torrents
        case imdbCode = "imdb_code"
        case titleLong = "title_long"
        case rtRating = "rt_rating"
        case rtCriticsRating = "rt_critics_rating"
        case descriptionFull = "description_full"
        case descriptionIntro = "description_intro"
        case ytTrailerCode = "yt_trailer_code"
        case mpaRating = "mpa_rating"
        case likeCount = "like_count"
        case downloadCount = "download_count"
        case backgroundImage = "background_image"
        case backgroundImageOriginal = "background_image_original"
        case smallCoverImage = "small_cover_image"
        case mediumCoverImage = "medium_cover_image"
        case largeCoverImage = "large_cover_image"
        case mediumScreenshot1 = "medium_screenshot_image1"
        case mediumScreenshot2 = "medium_screenshot_image2"
        case mediumScreenshot3 = "medium_screenshot_image3"
        case largeScreenshot1 = "large_screenshot_image1"
        case largeScreenshot2 = "large_screenshot_image2"
        case largeScreenshot3 = "large_screenshot_image3"
        case dateUploadedUnix = "date_uploaded_unix"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        func s(_ k: CodingKeys) -> String { (try? c.decodeIfPresent(String.self, forKey: k)) ?? "" }
        func i(_ k: CodingKeys) -> Int { (try? c.decodeIfPresent(Int.self, forKey: k)) ?? 0 }
        id = try c.decode(Int.self, forKey: .id)
        url = s(.url); imdbCode = s(.imdbCode); title = s(.title); titleLong = s(.titleLong)
        year = i(.year)
        rating = (try? c.decodeIfPresent(Double.self, forKey: .rating)) ?? 0
        rtRating = try? c.decodeIfPresent(Double.self, forKey: .rtRating)
        rtCriticsRating = try? c.decodeIfPresent(Double.self, forKey: .rtCriticsRating)
        runtime = i(.runtime)
        genres = (try? c.decodeIfPresent([String].self, forKey: .genres)) ?? []
        summary = s(.summary); descriptionFull = s(.descriptionFull); descriptionIntro = s(.descriptionIntro)
        synopsis = s(.synopsis); ytTrailerCode = s(.ytTrailerCode); language = s(.language); mpaRating = s(.mpaRating)
        likeCount = i(.likeCount); downloadCount = i(.downloadCount)
        backgroundImage = s(.backgroundImage); backgroundImageOriginal = s(.backgroundImageOriginal)
        smallCoverImage = s(.smallCoverImage); mediumCoverImage = s(.mediumCoverImage); largeCoverImage = s(.largeCoverImage)
        mediumScreenshot1 = s(.mediumScreenshot1); mediumScreenshot2 = s(.mediumScreenshot2); mediumScreenshot3 = s(.mediumScreenshot3)
        largeScreenshot1 = s(.largeScreenshot1); largeScreenshot2 = s(.largeScreenshot2); largeScreenshot3 = s(.largeScreenshot3)
        dateUploadedUnix = (try? c.decodeIfPresent(Int64.self, forKey: .dateUploadedUnix)) ?? 0
        cast = (try? c.decodeIfPresent([Cast].self, forKey: .cast)) ?? []
        torrents = (try? c.decodeIfPresent([Torrent].self, forKey: .torrents)) ?? []
    }

    static func == (a: Movie, b: Movie) -> Bool { a.id == b.id }
    func hash(into hasher: inout Hasher) { hasher.combine(id) }

    var movieDescription: String {
        [descriptionFull, synopsis, summary, descriptionIntro]
            .first { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty } ?? ""
    }

    var poster: String { [mediumCoverImage, largeCoverImage, smallCoverImage].first { !$0.isEmpty } ?? "" }
    var backdrop: String { [backgroundImageOriginal, backgroundImage, largeCoverImage].first { !$0.isEmpty } ?? "" }

    var screenshots: [(thumb: String, full: String)] {
        [(mediumScreenshot1, largeScreenshot1), (mediumScreenshot2, largeScreenshot2), (mediumScreenshot3, largeScreenshot3)]
            .filter { !$0.0.isEmpty }
            .map { ($0.0, $0.1.isEmpty ? $0.0 : $0.1) }
    }

    var displayTitle: String {
        if !titleLong.isEmpty { return titleLong }
        return year > 0 ? "\(title) (\(year))" : title
    }

    var runtimeText: String? {
        guard runtime > 0 else { return nil }
        let h = runtime / 60, m = runtime % 60
        return h > 0 ? "\(h)h \(m)m" : "\(m)m"
    }
}

struct Cast: Codable, Hashable {
    var name = ""
    var characterName = ""
    var imageUrl: String?
    var imdbCode = ""

    enum CodingKeys: String, CodingKey {
        case name
        case characterName = "character_name"
        case imageUrl = "url_small_image"
        case imdbCode = "imdb_code"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        name = (try? c.decodeIfPresent(String.self, forKey: .name)) ?? ""
        characterName = (try? c.decodeIfPresent(String.self, forKey: .characterName)) ?? ""
        imageUrl = try? c.decodeIfPresent(String.self, forKey: .imageUrl)
        imdbCode = (try? c.decodeIfPresent(String.self, forKey: .imdbCode)) ?? ""
    }
}

struct Torrent: Codable, Hashable {
    var url = ""
    var hash = ""
    var quality = ""
    var type = ""
    var videoCodec = ""
    var audioChannels = ""
    var bitDepth = ""
    var seeds = 0
    var peers = 0
    var size = ""
    var sizeBytes: Int64 = 0

    enum CodingKeys: String, CodingKey {
        case url, hash, quality, type, seeds, peers, size
        case videoCodec = "video_codec"
        case audioChannels = "audio_channels"
        case bitDepth = "bit_depth"
        case sizeBytes = "size_bytes"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        func s(_ k: CodingKeys) -> String { (try? c.decodeIfPresent(String.self, forKey: k)) ?? "" }
        url = s(.url); hash = s(.hash); quality = s(.quality); type = s(.type)
        videoCodec = s(.videoCodec); audioChannels = s(.audioChannels); bitDepth = s(.bitDepth); size = s(.size)
        seeds = (try? c.decodeIfPresent(Int.self, forKey: .seeds)) ?? 0
        peers = (try? c.decodeIfPresent(Int.self, forKey: .peers)) ?? 0
        sizeBytes = (try? c.decodeIfPresent(Int64.self, forKey: .sizeBytes)) ?? 0
    }
}
