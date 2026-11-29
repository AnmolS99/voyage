import SwiftUI

/// What the account screens say. Pinned to `shared/fixtures/account_disclosure.json`,
/// which Android's strings match too.
enum AccountStrings {
    static let title = "Play with the world"
    static let intro = "See how your daily results stack up against everyone's."
    static let accountNote = "Playing online needs an account. It only takes a name you choose."
    static let storedTitle = "What's stored online?"
    static let sentTitle = "Sent"
    static let sent = ["Your name", "Daily scores", "Random ID"]
    static let notSentTitle = "Never sent"
    static let notSent = ["Email", "Location", "Device ID"]
    static let sync = "Syncs through iCloud Keychain. Delete it any time in Settings."
    static let nameLabel = "Your name"
    static let nameAccepted = "Looks good"
    static let setUp = "Set up account"
    static let notNow = "Not now"
    static let cantCheck = "Can't check names right now."
    static let setUpFailed = "Couldn't set up your account. Try again."

    enum Settings {
        static let section = "Online account"
        static let footer = "Your online account is used for the daily games."
        static let name = "Name"
        static let changeName = "Change name"
        static let save = "Save"
        static let cancel = "Cancel"
        static let renameFailed = "Couldn't change your name. Check your connection and try again."
        static let delete = "Delete my online data"
        static let deleteTitle = "Delete your online data?"
        static let deleteMessage = "This deletes your account, name and daily results from voyage's server, on all your devices. The online daily games lock until you set up a new account."
        static let deleteConfirm = "Delete"
        static let deleteFailed = "Couldn't delete your online data. Check your connection and try again."
    }

    static func message(for problem: DisplayNameProblem) -> String {
        switch problem {
        case .tooShort: "Use at least 2 characters."
        case .tooLong: "Use at most 20 characters."
        case .invalidCharacters: "Use letters, numbers, spaces and . - _ ' only."
        case .notAllowed: "That name isn't allowed. Try another."
        }
    }
}

/// A name field that asks the server about the name shortly after typing stops.
/// `isAcceptable` is true only once the server has said the current text is fine.
struct DisplayNameField: View {
    @Environment(UserAccount.self) private var account
    @Binding var name: String
    @Binding var isAcceptable: Bool
    var isDarkMode: Bool

    @State private var problem: DisplayNameProblem?
    @State private var cantCheck = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                Image(systemName: "person")
                    .foregroundStyle(AppColors.buttonColor)
                TextField(AccountStrings.nameLabel, text: $name)
                    .font(.voyageText(17))
                    .textInputAutocapitalization(.words)
                    .autocorrectionDisabled()
                if isAcceptable {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(AppColors.nameAccepted(isDarkMode: isDarkMode))
                        .transition(.scale.combined(with: .opacity))
                } else if problem != nil {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(AppColors.nameRejected(isDarkMode: isDarkMode))
                        .transition(.scale.combined(with: .opacity))
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(AppColors.cardBackground(isDarkMode: isDarkMode), in: RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(AppColors.buttonColor, lineWidth: 1.5))
            .animation(.spring(duration: 0.3), value: isAcceptable)
            .animation(.spring(duration: 0.3), value: problem)

            Text(message)
                .font(.voyageText(13))
                .foregroundStyle(messageColor)
                .padding(.horizontal, 4)
        }
        .task(id: name) {
            isAcceptable = false
            problem = nil
            cantCheck = false
            guard !name.trimmingCharacters(in: .whitespaces).isEmpty else { return }
            do {
                try await Task.sleep(for: .milliseconds(400))
                problem = try await account.problem(with: name)
                isAcceptable = problem == nil
            } catch is CancellationError {
            } catch {
                cantCheck = true
            }
        }
    }

    private var message: String {
        if isAcceptable { return AccountStrings.nameAccepted }
        if let problem { return AccountStrings.message(for: problem) }
        return cantCheck ? AccountStrings.cantCheck : " "
    }

    private var messageColor: Color {
        if isAcceptable { return AppColors.nameAccepted(isDarkMode: isDarkMode) }
        if problem != nil { return AppColors.nameRejected(isDarkMode: isDarkMode) }
        return AppColors.textSecondary(isDarkMode: isDarkMode)
    }
}

/// The three daily games, gently bobbing in turn (still with Reduce Motion).
private struct GameBadges: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var raised = false

    private let badges: [(symbol: String, badge: Color, ink: Color)] = [
        ("point.topleft.down.to.point.bottomright.curvepath", AppColors.shortestRouteBadge, AppColors.shortestRouteSymbol),
        ("lightbulb", AppColors.triviaBadge, AppColors.triviaSymbol),
        ("flame", AppColors.hotOrColdBadge, AppColors.hotOrColdSymbol),
    ]

    var body: some View {
        HStack(spacing: 14) {
            ForEach(badges.indices, id: \.self) { index in
                Image(systemName: badges[index].symbol)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(badges[index].ink)
                    .frame(width: 58, height: 58)
                    .background(badges[index].badge, in: Circle())
                    .offset(y: raised ? -6 : 0)
                    .animation(
                        reduceMotion ? nil : .easeInOut(duration: 1.2).repeatForever().delay(Double(index) * 0.3),
                        value: raised
                    )
            }
        }
        .accessibilityHidden(true)
        .onAppear { raised = !reduceMotion }
    }
}

/// "Sent" or "Never sent": one column of chips.
private struct DisclosureChips: View {
    let title: String
    let items: [(text: String, symbol: String)]
    let colors: (background: Color, text: Color)
    var isDarkMode: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.voyageText(13))
                .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
            chips
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private var chips: some View {
        ForEach(items, id: \.text) { item in
            Label(item.text, systemImage: item.symbol)
                .font(.voyageText(13, weight: .medium))
                .foregroundStyle(colors.text)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(colors.background, in: Capsule())
                .fixedSize()
        }
    }
}

/// The lock on the online daily games: a card of what an account stores online and
/// what it never does, a name, and an account made only when the player taps
/// "Set up account".
struct AccountSetupView: View {
    @Environment(UserAccount.self) private var account
    var isDarkMode: Bool
    var onNotNow: () -> Void

    @State private var name = ""
    @State private var nameIsAcceptable = false
    @State private var isCreating = false
    @State private var failed = false

    private static let sentSymbols = ["person", "trophy", "number"]
    private static let notSentSymbols = ["envelope", "location", "iphone"]

    var body: some View {
        ScrollView {
            VStack(spacing: 22) {
                GameBadges()
                    .padding(.top, 12)

                VStack(spacing: 6) {
                    Text(AccountStrings.title)
                        .font(.voyageDisplay(28))
                        .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                    Text(AccountStrings.intro)
                        .font(.voyageText(15))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                }
                .multilineTextAlignment(.center)

                VStack(alignment: .leading, spacing: 8) {
                    Text(AccountStrings.accountNote)
                        .font(.voyageText(14))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))

                    VStack(alignment: .leading, spacing: 14) {
                        Text(AccountStrings.storedTitle)
                            .font(.voyageText(16, weight: .semibold))
                            .foregroundStyle(AppColors.textPrimary(isDarkMode: isDarkMode))
                            .accessibilityAddTraits(.isHeader)
                        HStack(alignment: .top, spacing: 12) {
                            DisclosureChips(
                                title: AccountStrings.sentTitle,
                                items: Array(zip(AccountStrings.sent, Self.sentSymbols)).map { ($0, $1) },
                                colors: AppColors.sentChip(isDarkMode: isDarkMode),
                                isDarkMode: isDarkMode
                            )
                            DisclosureChips(
                                title: AccountStrings.notSentTitle,
                                items: Array(zip(AccountStrings.notSent, Self.notSentSymbols)).map { ($0, $1) },
                                colors: AppColors.notSentChip(isDarkMode: isDarkMode),
                                isDarkMode: isDarkMode
                            )
                        }
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(AppColors.cardBackground(isDarkMode: isDarkMode), in: RoundedRectangle(cornerRadius: 16))
                }

                DisplayNameField(name: $name, isAcceptable: $nameIsAcceptable, isDarkMode: isDarkMode)

                VStack(spacing: 12) {
                    if failed {
                        Text(AccountStrings.setUpFailed)
                            .font(.voyageText(13))
                            .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                    }
                    Button {
                        Task { await create() }
                    } label: {
                        Group {
                            if isCreating { ProgressView().tint(.white) } else { Text(AccountStrings.setUp) }
                        }
                        .font(.voyageText(17, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(AppColors.buttonColor, in: RoundedRectangle(cornerRadius: 14))
                    }
                    .disabled(!nameIsAcceptable || isCreating || !account.isConfigured)
                    .opacity(nameIsAcceptable && account.isConfigured ? 1 : 0.5)
                    .animation(.easeInOut(duration: 0.2), value: nameIsAcceptable)

                    Button(AccountStrings.notNow, action: onNotNow)
                        .font(.voyageText(16))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                }

                Text(AccountStrings.sync)
                    .font(.voyageText(12))
                    .foregroundStyle(AppColors.textMuted(isDarkMode: isDarkMode))
                    .multilineTextAlignment(.center)
            }
            .padding(24)
        }
        .background(AppColors.pageBackground(isDarkMode: isDarkMode))
    }

    private func create() async {
        isCreating = true
        failed = false
        do {
            try await account.create(displayName: name)
        } catch {
            failed = true
        }
        isCreating = false
    }
}

/// Settings' "Change name": the same live-checked field as the setup screen.
struct RenameAccountView: View {
    @Environment(UserAccount.self) private var account
    @Environment(\.dismiss) private var dismiss
    var isDarkMode: Bool

    @State private var name = ""
    @State private var nameIsAcceptable = false
    @State private var isSaving = false
    @State private var failed = false

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                DisplayNameField(name: $name, isAcceptable: $nameIsAcceptable, isDarkMode: isDarkMode)
                if failed {
                    Text(AccountStrings.Settings.renameFailed)
                        .font(.voyageText(13))
                        .foregroundStyle(AppColors.textSecondary(isDarkMode: isDarkMode))
                }
                Spacer()
            }
            .padding(24)
            .background(AppColors.pageBackground(isDarkMode: isDarkMode))
            .navigationTitle(AccountStrings.Settings.changeName)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(AccountStrings.Settings.cancel) { dismiss() }
                        .font(.voyageText(17))
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(AccountStrings.Settings.save) { Task { await save() } }
                        .font(.voyageText(17, weight: .semibold))
                        .disabled(!nameIsAcceptable || isSaving)
                }
            }
        }
        .onAppear { name = account.displayName ?? "" }
    }

    private func save() async {
        isSaving = true
        failed = false
        do {
            try await account.rename(to: name)
            dismiss()
        } catch {
            failed = true
        }
        isSaving = false
    }
}
