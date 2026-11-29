import Foundation
import Security

protocol CredentialStore: Sendable {
    func load() throws -> DeviceCredential?
    func save(_ credential: DeviceCredential) throws
    func delete() throws
}

struct KeychainError: Error {
    let status: OSStatus
}

/// A synced Keychain item, so the player's other devices on the same Apple ID
/// sign in as the same user.
struct KeychainCredentialStore: CredentialStore {
    var service = "com.anmol.voyage.device-credential"

    private var query: [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: "default",
            kSecAttrSynchronizable as String: true,
        ]
    }

    func load() throws -> DeviceCredential? {
        var query = query
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data else { throw KeychainError(status: status) }
        return try JSONDecoder().decode(DeviceCredential.self, from: data)
    }

    func save(_ credential: DeviceCredential) throws {
        try delete()
        var query = query
        query[kSecValueData as String] = try JSONEncoder().encode(credential)
        query[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        let status = SecItemAdd(query as CFDictionary, nil)
        guard status == errSecSuccess else { throw KeychainError(status: status) }
    }

    func delete() throws {
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw KeychainError(status: status) }
    }
}
