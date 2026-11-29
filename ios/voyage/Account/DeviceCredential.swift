import Foundation
import Security

/// The generated sign-in behind a player's Supabase account. Only this syncs
/// between devices; each device keeps its own session (docs/DEVICE_IDENTITY.md).
struct DeviceCredential: Codable, Equatable, Sendable {
    static let emailDomain = "device.voyage.invalid"

    let email: String
    let password: String

    static func generate() -> DeviceCredential {
        var bytes = [UInt8](repeating: 0, count: 32)
        precondition(SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes) == errSecSuccess)
        return DeviceCredential(
            email: "\(UUID().uuidString.lowercased())@\(emailDomain)",
            password: bytes.map { String(format: "%02x", $0) }.joined()
        )
    }
}
