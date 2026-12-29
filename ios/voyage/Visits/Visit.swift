import Foundation

/// One stay in a country. Its dates are `VisitDate` texts, so they read the same
/// in every time zone; `to` equals `from` when it has no end. Android `Visit`.
struct Visit: Codable, Equatable, Identifiable {
    let id: String
    var country: String
    var from: String
    var to: String
    var title = ""
    var note = ""
    /// File names in `VisitPhotos`. Only the names sync, so a photo can be missing here.
    var photos: [String] = []
    /// Milliseconds since 1970; the newest copy wins a merge.
    var modifiedAt: Int64
    /// A deleted visit stays as an empty marker, so another device's copy can't bring it back.
    var isDeleted = false

    func deleted(at now: Int64) -> Visit {
        Visit(id: id, country: country, from: from, to: to, modifiedAt: max(now, modifiedAt + 1), isDeleted: true)
    }

    static func newestFirst(_ a: Visit, _ b: Visit) -> Bool {
        (a.from, a.to, a.id) > (b.from, b.to, b.id)
    }

    static func merge(_ a: [String: Visit], _ b: [String: Visit]) -> [String: Visit] {
        a.merging(b) { $0.modifiedAt > $1.modifiedAt ? $0 : $1 }
    }

    static func migrateRenamedCountries(in visits: [String: Visit]) -> [String: Visit] {
        visits.mapValues { visit in
            var visit = visit
            visit.country = GlobeState.renamedCountries[visit.country] ?? visit.country
            return visit
        }
    }

    static func encode(_ visits: [String: Visit]) -> Data? {
        try? JSONEncoder().encode(visits.values.sorted { $0.id < $1.id })
    }

    static func decode(_ data: Data) -> [String: Visit]? {
        guard let visits = try? JSONDecoder().decode([Visit].self, from: data) else { return nil }
        return Dictionary(visits.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
    }

    var period: String {
        VisitDate(from).map { VisitDate.period(from: $0, to: VisitDate(to)) } ?? ""
    }

    var year: String { VisitDate(from).map { String($0.year) } ?? "" }

    var periodBesideYear: String? {
        VisitDate(from).flatMap { VisitDate.periodBesideYear(from: $0, to: VisitDate(to)) }
    }

    var length: VisitLength? {
        guard let from = VisitDate(from), let to = VisitDate(to) else { return nil }
        return VisitLength(from: from, to: to)
    }
}

/// A visit being added or edited. Android `VisitDraft`.
struct VisitDraft: Equatable, Identifiable {
    static let titleLimit = 80
    static let noteLimit = 1000
    static let photoLimit = 3

    let id: String
    let country: String
    let isNew: Bool
    var dates: VisitDates
    var title = "" { didSet { title = String(title.prefix(Self.titleLimit)) } }
    var note = "" { didSet { note = String(note.prefix(Self.noteLimit)) } }
    private(set) var photos: [String] = []

    init(country: String, dates: VisitDates = VisitDates(today: .today)) {
        id = UUID().uuidString
        self.country = country
        isNew = true
        self.dates = dates
    }

    init(_ visit: Visit, today: VisitDate = .today) {
        id = visit.id
        country = visit.country
        isNew = false
        dates = VisitDates(from: VisitDate(visit.from), to: VisitDate(visit.to), today: today)
        title = visit.title
        note = visit.note
        photos = visit.photos
    }

    /// Nothing filled in yet, so closing it loses nothing.
    var isBlank: Bool { dates.isUntouched && title.isEmpty && note.isEmpty && photos.isEmpty }

    var photosLeft: Int { Self.photoLimit - photos.count }

    mutating func addPhotos(_ names: [String]) {
        photos += names.prefix(photosLeft)
    }

    mutating func removePhoto(_ name: String) {
        photos.removeAll { $0 == name }
    }

    /// The first photo is the cover.
    mutating func makeCover(_ name: String) {
        guard photos.contains(name) else { return }
        photos = [name] + photos.filter { $0 != name }
    }

    func visit(modifiedAt: Int64) -> Visit {
        let to = dates.to.flatMap { dates.from.isBefore($0) ? $0 : nil } ?? dates.from
        return Visit(
            id: id, country: country, from: dates.from.text, to: to.text,
            title: title.trimmingCharacters(in: .whitespacesAndNewlines),
            note: note.trimmingCharacters(in: .whitespacesAndNewlines),
            photos: photos, modifiedAt: modifiedAt
        )
    }
}
