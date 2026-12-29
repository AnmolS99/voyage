import StoreKit

enum PurchaseOutcome {
    case bought(Transaction)
    case pending
    case cancelled
}

extension Product {
    /// Buys and finishes the transaction. Throws when it fails verification.
    func buy() async throws -> PurchaseOutcome {
        switch try await purchase() {
        case .success(let result):
            let transaction = try result.payloadValue
            await transaction.finish()
            return .bought(transaction)
        case .pending:
            return .pending
        case .userCancelled:
            return .cancelled
        @unknown default:
            return .cancelled
        }
    }
}

/// The globe styles that cost money, each a one-time purchase. Android `StyleStore`.
@MainActor
@Observable
final class StyleStore {
    static let shared = StyleStore()

    private(set) var prices: [GlobeStyle: String] = [:]
    private(set) var owned: Set<GlobeStyle> = []
    private(set) var isBusy = false
    private(set) var message: String?

    private var products: [GlobeStyle: Product] = [:]

    func isUnlocked(_ style: GlobeStyle) -> Bool {
        style.productID == nil || owned.contains(style)
    }

    /// Follows purchases for as long as the app runs.
    func observe(onRevoked: @escaping (GlobeStyle) -> Void) async {
        await refresh(onRevoked: onRevoked)
        for await result in Transaction.updates {
            guard case .verified(let transaction) = result,
                  GlobeStyle.allCases.contains(where: { $0.productID == transaction.productID }) else { continue }
            await transaction.finish()
            await refresh(onRevoked: onRevoked)
        }
    }

    /// A style is given up only on an explicit refund: a new device may not have
    /// its transactions yet when iCloud has already brought the chosen style.
    func refresh(onRevoked: (GlobeStyle) -> Void = { _ in }) async {
        for style in GlobeStyle.allCases {
            guard let id = style.productID,
                  case .verified(let transaction)? = await Transaction.latest(for: id) else { continue }
            if transaction.revocationDate == nil {
                owned.insert(style)
            } else {
                owned.remove(style)
                onRevoked(style)
            }
        }
    }

    func loadPrices() async {
        message = nil
        let ids = GlobeStyle.allCases.compactMap(\.productID)
        guard products.count < ids.count, let loaded = try? await Product.products(for: ids) else { return }
        for style in GlobeStyle.allCases {
            guard let product = loaded.first(where: { $0.id == style.productID }) else { continue }
            products[style] = product
            prices[style] = product.displayPrice
        }
    }

    /// Whether the style can be used now.
    func buy(_ style: GlobeStyle) async -> Bool {
        guard let product = products[style] else { return false }
        return await unlock(style) {
            switch try await product.buy() {
            case .bought: self.owned.insert(style)
            case .pending: self.message = "Waiting for approval. The style unlocks once it is approved."
            case .cancelled: break
            }
        }
    }

    func restore(_ style: GlobeStyle) async -> Bool {
        await unlock(style) {
            try await AppStore.sync()
            await self.refresh()
            if !self.isUnlocked(style) { self.message = "No purchase found for this Apple Account." }
        }
    }

    private func unlock(_ style: GlobeStyle, _ work: () async throws -> Void) async -> Bool {
        isBusy = true
        message = nil
        defer { isBusy = false }
        do {
            try await work()
        } catch StoreKitError.userCancelled {
        } catch {
            message = "Something went wrong. You can try again."
        }
        return isUnlocked(style)
    }
}
