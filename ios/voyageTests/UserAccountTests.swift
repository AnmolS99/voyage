import Auth
import SwiftUI
import XCTest
@testable import voyage

@MainActor
final class UserAccountTests: XCTestCase {
    private var store: InMemoryCredentialStore!
    private var backend: FakeBackend!
    private var defaults: UserDefaults!

    override func setUp() {
        store = InMemoryCredentialStore()
        backend = FakeBackend()
        defaults = UserDefaults(suiteName: UUID().uuidString)
    }

    private func makeAccount() -> UserAccount {
        UserAccount(store: store, backend: backend, defaults: defaults)
    }

    func testCredentialIsADeviceAddressAndA64HexPassword() {
        let credential = DeviceCredential.generate()
        XCTAssertNotNil(credential.email.range(
            of: #"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}@device\.voyage\.invalid$"#,
            options: .regularExpression
        ))
        XCTAssertNotNil(credential.password.range(of: "^[0-9a-f]{64}$", options: .regularExpression))
        XCTAssertNotEqual(credential, DeviceCredential.generate())
    }

    func testThereIsNoAccountUntilThePlayerMakesOne() async throws {
        let account = makeAccount()
        XCTAssertFalse(account.hasAccount)

        try await account.create(displayName: "Anna")

        XCTAssertTrue(account.hasAccount)
        XCTAssertEqual(backend.signUps.map(\.name), ["Anna"])
        XCTAssertEqual(backend.signUps.first?.email, store.credential?.email)
        XCTAssertEqual(account.displayName, "Anna")
    }

    func testAFailedSignUpLeavesNoCredential() async {
        let account = makeAccount()
        backend.nextError = .refused("display_name not_allowed")

        await XCTAssertThrowsErrorAsync(try await account.create(displayName: "Anna"))

        XCTAssertNil(store.credential)
        XCTAssertFalse(account.hasAccount)
    }

    func testEnsureSignedInUsesTheStoredCredential() async throws {
        let credential = DeviceCredential.generate()
        store.credential = credential
        backend.users[credential.email] = "Anna"
        let account = makeAccount()

        try await account.ensureSignedIn()
        try await account.ensureSignedIn()

        XCTAssertEqual(backend.signIns, 1, "a device with a session doesn't sign in again")
        XCTAssertEqual(account.displayName, "Anna", "the name set on another device is fetched")
    }

    func testEnsureSignedInNeverMakesAnAccount() async {
        let account = makeAccount()

        await XCTAssertThrowsErrorAsync(try await account.ensureSignedIn())

        XCTAssertTrue(backend.signUps.isEmpty)
        XCTAssertNil(store.credential)
    }

    func testConcurrentSignInsShareOneRequest() async throws {
        let credential = DeviceCredential.generate()
        store.credential = credential
        backend.users[credential.email] = "Anna"
        backend.signInDelay = .milliseconds(50)
        let account = makeAccount()

        async let first: Void = account.ensureSignedIn()
        async let second: Void = account.ensureSignedIn()
        _ = try await (first, second)

        XCTAssertEqual(backend.signIns, 1)
    }

    func testACredentialTheServerNoLongerKnowsIsForgotten() async {
        store.credential = DeviceCredential.generate()
        let account = makeAccount()
        var cleared = false
        account.addLocalDataClearer { cleared = true }

        await XCTAssertThrowsErrorAsync(try await account.ensureSignedIn())

        XCTAssertFalse(account.hasAccount)
        XCTAssertNil(store.credential)
        XCTAssertTrue(cleared)
    }

    func testRenameStoresTheServersName() async throws {
        let account = makeAccount()
        try await account.create(displayName: "Anna")

        try await account.rename(to: " Ånne ")

        XCTAssertEqual(account.displayName, "Ånne")
        XCTAssertEqual(defaults.string(forKey: UserAccount.displayNameKey), "Ånne")
    }

    func testDeletingRemovesTheUserThenEverythingLocal() async throws {
        let account = makeAccount()
        try await account.create(displayName: "Anna")
        var cleared = false
        account.addLocalDataClearer { cleared = true }

        try await account.deleteOnlineData()

        XCTAssertEqual(backend.deletedUsers, 1)
        XCTAssertEqual(backend.localSignOuts, 1)
        XCTAssertNil(store.credential)
        XCTAssertFalse(account.hasAccount)
        XCTAssertNil(account.displayName)
        XCTAssertTrue(cleared)
    }

    func testAFailedDeleteKeepsEverything() async throws {
        let account = makeAccount()
        try await account.create(displayName: "Anna")
        backend.nextError = .unavailable

        await XCTAssertThrowsErrorAsync(try await account.deleteOnlineData())

        XCTAssertTrue(account.hasAccount)
        XCTAssertNotNil(store.credential)
    }

    func testAnAccountDeletedOnAnotherDeviceClearsThisOne() async throws {
        let account = makeAccount()
        try await account.create(displayName: "Anna")
        var cleared = false
        account.addLocalDataClearer { cleared = true }

        store.credential = nil
        account.refresh()

        XCTAssertFalse(account.hasAccount)
        XCTAssertTrue(cleared)
    }

    func testKeychainStoreRoundTripsASyncedCredential() throws {
        let store = KeychainCredentialStore(service: "com.anmol.voyage.tests.\(UUID().uuidString)")
        defer { try? store.delete() }
        let credential = DeviceCredential.generate()

        XCTAssertNil(try store.load())
        try store.save(credential)
        XCTAssertEqual(try store.load(), credential)
        try store.save(DeviceCredential.generate())
        XCTAssertNotEqual(try store.load(), credential, "saving replaces")
        try store.delete()
        XCTAssertNil(try store.load())
    }

    /// The same values Android's `ColorPaletteTest` pins.
    func testAccountColorsMatchAndroid() {
        let expected: [(Color, Int)] = [
            (AppColors.shortestRouteBadge, 0xF5C4B3),
            (AppColors.shortestRouteSymbol, 0x712B13),
            (AppColors.triviaBadge, 0xFAC775),
            (AppColors.triviaSymbol, 0x633806),
            (AppColors.hotOrColdBadge, 0xF0997B),
            (AppColors.hotOrColdSymbol, 0x4A1B0C),
            (AppColors.sentChipLight, 0xE1F5EE),
            (AppColors.sentChipTextLight, 0x085041),
            (AppColors.sentChipDark, 0x085041),
            (AppColors.sentChipTextDark, 0x9FE1CB),
            (AppColors.notSentChipLight, 0xF1EFE8),
            (AppColors.notSentChipTextLight, 0x444441),
            (AppColors.nameAcceptedLight, 0x3B6D11),
            (AppColors.nameAcceptedDark, 0x97C459),
            (AppColors.nameRejectedLight, 0xA32D2D),
            (AppColors.nameRejectedDark, 0xF09595),
        ]
        for (color, hex) in expected {
            var red: CGFloat = 0, green: CGFloat = 0, blue: CGFloat = 0, alpha: CGFloat = 0
            UIColor(color).getRed(&red, green: &green, blue: &blue, alpha: &alpha)
            XCTAssertEqual(Int((red * 255).rounded()), hex >> 16 & 0xFF)
            XCTAssertEqual(Int((green * 255).rounded()), hex >> 8 & 0xFF)
            XCTAssertEqual(Int((blue * 255).rounded()), hex & 0xFF)
        }
    }

    func testStringsMatchTheSharedFixture() throws {
        struct Fixture: Decodable {
            struct Settings: Decodable {
                let section, footer, name, changeName, save, cancel, renameFailed: String
                let delete, deleteTitle, deleteMessage, deleteConfirm, deleteFailed: String
            }
            let title, intro, accountNote, storedTitle, sentTitle, notSentTitle, syncIOS, nameAccepted: String
            let sent, notSent: [String]
            let nameLabel, setUp, notNow, cantCheck, setUpFailed: String
            let problems: [String: String]
            let settings: Settings
        }
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "account_disclosure", withExtension: "json"))
        let fixture = try JSONDecoder().decode(Fixture.self, from: Data(contentsOf: url))

        XCTAssertEqual(AccountStrings.title, fixture.title)
        XCTAssertEqual(AccountStrings.intro, fixture.intro)
        XCTAssertEqual(AccountStrings.accountNote, fixture.accountNote)
        XCTAssertEqual(AccountStrings.storedTitle, fixture.storedTitle)
        XCTAssertEqual(AccountStrings.sentTitle, fixture.sentTitle)
        XCTAssertEqual(AccountStrings.sent, fixture.sent)
        XCTAssertEqual(AccountStrings.notSentTitle, fixture.notSentTitle)
        XCTAssertEqual(AccountStrings.notSent, fixture.notSent)
        XCTAssertEqual(AccountStrings.sync, fixture.syncIOS)
        XCTAssertEqual(AccountStrings.nameLabel, fixture.nameLabel)
        XCTAssertEqual(AccountStrings.nameAccepted, fixture.nameAccepted)
        XCTAssertEqual(AccountStrings.setUp, fixture.setUp)
        XCTAssertEqual(AccountStrings.notNow, fixture.notNow)
        XCTAssertEqual(AccountStrings.cantCheck, fixture.cantCheck)
        XCTAssertEqual(AccountStrings.setUpFailed, fixture.setUpFailed)
        for problem in [DisplayNameProblem.tooShort, .tooLong, .invalidCharacters, .notAllowed] {
            XCTAssertEqual(AccountStrings.message(for: problem), fixture.problems[problem.rawValue])
        }
        let settings = fixture.settings
        XCTAssertEqual(
            [AccountStrings.Settings.section, AccountStrings.Settings.footer, AccountStrings.Settings.name,
             AccountStrings.Settings.changeName, AccountStrings.Settings.save, AccountStrings.Settings.cancel,
             AccountStrings.Settings.renameFailed, AccountStrings.Settings.delete, AccountStrings.Settings.deleteTitle,
             AccountStrings.Settings.deleteMessage, AccountStrings.Settings.deleteConfirm, AccountStrings.Settings.deleteFailed],
            [settings.section, settings.footer, settings.name, settings.changeName, settings.save, settings.cancel,
             settings.renameFailed, settings.delete, settings.deleteTitle, settings.deleteMessage,
             settings.deleteConfirm, settings.deleteFailed]
        )
    }
}

/// The real backend against a stubbed network: what it actually sends.
final class SupabaseBackendRequestTests: XCTestCase {
    private final class Recorder: @unchecked Sendable {
        var requests: [URLRequest] = []
    }

    private final class MemoryStorage: AuthLocalStorage, @unchecked Sendable {
        var values: [String: Data] = [:]
        func store(key: String, value: Data) throws { values[key] = value }
        func retrieve(key: String) throws -> Data? { values[key] }
        func remove(key: String) throws { values[key] = nil }
    }

    private static let session = """
        {"access_token":"token","token_type":"bearer","expires_in":3600,"expires_at":\(Int(Date().timeIntervalSince1970) + 3600),
         "refresh_token":"refresh","user":{"id":"11111111-1111-4111-8111-111111111111","aud":"authenticated",
         "role":"authenticated","email":"x@device.voyage.invalid","app_metadata":{},"user_metadata":{},
         "created_at":"2026-11-28T00:00:00Z","updated_at":"2026-11-28T00:00:00Z","identities":[]}}
        """

    private func makeBackend(_ recorder: Recorder) -> SupabaseBackend {
        SupabaseBackend(
            url: URL(string: "https://example.supabase.co")!,
            publishableKey: "sb_publishable_test",
            sessionStorage: MemoryStorage(),
            fetch: { request in
                recorder.requests.append(request)
                let status = request.url?.path.hasSuffix("/logout") == true ? 204 : 200
                let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!
                return (status == 204 ? Data() : Data(Self.session.utf8), response)
            }
        )
    }

    func testSignUpSendsTheDisplayName() async throws {
        let recorder = Recorder()
        try await makeBackend(recorder).signUp(DeviceCredential.generate(), displayName: "Anna")

        let request = try XCTUnwrap(recorder.requests.first { $0.url?.path.hasSuffix("/signup") == true })
        let body = try XCTUnwrap(JSONSerialization.jsonObject(with: XCTUnwrap(request.httpBody)) as? [String: Any])
        XCTAssertEqual((body["data"] as? [String: String])?["display_name"], "Anna")
    }

    func testSignOutUsesTheLocalScope() async throws {
        let recorder = Recorder()
        let backend = makeBackend(recorder)
        try await backend.signUp(DeviceCredential.generate(), displayName: "Anna")

        await backend.signOutLocally()

        let logout = try XCTUnwrap(recorder.requests.first { $0.url?.path.hasSuffix("/logout") == true })
        XCTAssertEqual(URLComponents(url: logout.url!, resolvingAgainstBaseURL: false)?
            .queryItems?.first { $0.name == "scope" }?.value, "local")
    }
}

func XCTAssertThrowsErrorAsync<T>(
    _ expression: @autoclosure () async throws -> T,
    file: StaticString = #filePath,
    line: UInt = #line
) async {
    do {
        _ = try await expression()
        XCTFail("expected an error", file: file, line: line)
    } catch {}
}
