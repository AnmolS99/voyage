import SwiftUI

extension CountrySearchIndex {
    /// Guess-field suggestions for `query`: nothing until something is typed,
    /// then the index's ranked matches — prefix matches first, so typing "Os"
    /// surfaces "Oslo" before "Buenos Aires".
    func suggestions(for query: String) -> [SearchMatch<Item>] {
        guard !query.trimmingCharacters(in: .whitespaces).isEmpty else { return [] }
        return search(query)
    }
}

extension CountrySearchIndex where Item == String {
    /// What pressing Enter in a game's guess field submits: the top row of the
    /// dropdown for `query` — "norw" submits Norway — or the typed text itself
    /// when nothing matches. Used by the challenge games and the Daily
    /// Challenge; Android's `GuessEntry` does the same.
    func guessToSubmit(for query: String) -> String {
        suggestions(for: query).first?.item ?? query
    }
}

/// Floating suggestion dropdown: hugs its rows (up to 5 shown), capped at
/// `maxHeight` (200pt by default) where it scrolls. Used by `ChallengeSearchField` and floated above
/// the native search field in Name the Capital.
struct ChallengeSuggestionList: View {
    /// Filtered matches; the list shows the first five.
    let suggestions: [SearchMatch<String>]
    let guessedItems: Set<String>
    let isDarkMode: Bool
    /// Liquid glass styling (iOS 26) for in-game HUDs.
    var usesGlass: Bool = false
    /// Where the list stops growing and scrolls.
    var maxHeight: CGFloat = ChallengeSuggestionList.defaultMaxHeight
    let onSelect: (String) -> Void

    /// Measured height of the rows, so the dropdown hugs them (a ScrollView
    /// would otherwise greedily fill the whole height cap).
    @State private var measuredHeight: CGFloat = 0

    static let defaultMaxHeight: CGFloat = 200

    private var shown: [SearchMatch<String>] { Array(suggestions.prefix(5)) }

    private func isGuessed(_ item: String) -> Bool {
        guessedItems.contains(where: { $0.caseInsensitiveCompare(item) == .orderedSame })
    }

    var body: some View {
        if usesGlass, #available(iOS 26, *) {
            list
                .glassEffect(in: .rect(cornerRadius: 20))
        } else {
            list
                .background(
                    RoundedRectangle(cornerRadius: 20)
                        .fill(AppColors.cardBackground(isDarkMode: isDarkMode))
                        .shadow(color: .black.opacity(isDarkMode ? 0.3 : 0.08), radius: 8, y: -4)
                )
        }
    }

    private var list: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(shown, id: \.item) { match in
                    let suggestion = match.item
                    let guessed = isGuessed(suggestion)
                    Button {
                        onSelect(suggestion)
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(suggestion)
                                    .font(.voyageText(15))
                                    .foregroundColor(guessed
                                        ? AppColors.textMuted(isDarkMode: isDarkMode)
                                        : AppColors.textPrimary(isDarkMode: isDarkMode))
                                // Why a country turned up for "uk" or "burma".
                                if let alias = match.matchedAlias {
                                    Text(alias.label)
                                        .font(.voyageText(12))
                                        .foregroundColor(AppColors.textTertiary(isDarkMode: isDarkMode))
                                }
                            }
                            Spacer()
                            if guessed {
                                Text("Guessed")
                                    .font(.voyageText(12))
                                    .foregroundColor(AppColors.textTertiary(isDarkMode: isDarkMode))
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 14)
                    }
                    .disabled(guessed)
                    if suggestion != shown.last?.item {
                        Divider()
                            .padding(.leading, 16)
                    }
                }
            }
            .onGeometryChange(for: CGFloat.self) { proxy in
                proxy.size.height
            } action: { height in
                measuredHeight = height
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: min(measuredHeight, maxHeight))
    }
}

/// Floating suggestion dropdown for a guess-entry field: ranks `suggestions`
/// against `query` (prefix matches first, country names also by alias), greys
/// out already-guessed items, and
/// reports the tapped suggestion. Renders nothing when the query has no matches.
/// Shared by the Daily Challenge and the Challenges game modes so suggestions
/// look and behave identically everywhere.
struct GuessSuggestionDropdown: View {
    let suggestions: CountrySearchIndex<String>
    let query: String
    /// Already-guessed items, greyed out. Only the daily challenge (five
    /// attempts) has any; the one-guess game modes leave it empty.
    var guessedItems: Set<String> = []
    let isDarkMode: Bool
    /// Liquid-glass styling to sit above the native iOS 26 search field.
    var usesGlass: Bool = false
    let onSelect: (String) -> Void

    var body: some View {
        let matches = suggestions.suggestions(for: query)
        if !matches.isEmpty {
            ChallengeSuggestionList(
                suggestions: matches,
                guessedItems: guessedItems,
                isDarkMode: isDarkMode,
                usesGlass: usesGlass,
                onSelect: onSelect
            )
        }
    }
}

@available(iOS 26, *)
extension View {
    /// The app's default guess-entry search (iOS 26+): pins the system
    /// `.searchable` field into the bottom toolbar — liquid glass and
    /// thumb-reachable — and clears the text after each submit. Callers float a
    /// `GuessSuggestionDropdown` above it to show suggestions.
    func bottomBarGuessSearch(
        text: Binding<String>,
        prompt: String = "Type your guess...",
        focused: FocusState<Bool>.Binding? = nil,
        onSubmit: @escaping (String) -> Void
    ) -> some View {
        self
            .toolbar { DefaultToolbarItem(kind: .search, placement: .bottomBar) }
            .submittableGuessSearch(text: text, prompt: prompt, focused: focused, onSubmit: onSubmit)
    }

    /// Same as `bottomBarGuessSearch`, plus a `trailing` control pinned beside
    /// the field in the bottom toolbar (e.g. a restart button). Both items share
    /// one `.toolbar` block so their left-to-right order is preserved.
    func bottomBarGuessSearch<Trailing: View>(
        text: Binding<String>,
        prompt: String = "Type your guess...",
        focused: FocusState<Bool>.Binding? = nil,
        @ViewBuilder trailing: @escaping () -> Trailing,
        onSubmit: @escaping (String) -> Void
    ) -> some View {
        self
            .toolbar {
                DefaultToolbarItem(kind: .search, placement: .bottomBar)
                ToolbarItem(placement: .bottomBar) { trailing() }
            }
            .submittableGuessSearch(text: text, prompt: prompt, focused: focused, onSubmit: onSubmit)
    }

    private func submittableGuessSearch(
        text: Binding<String>,
        prompt: String,
        focused: FocusState<Bool>.Binding? = nil,
        onSubmit: @escaping (String) -> Void
    ) -> some View {
        let field = self
            .searchable(text: text, prompt: prompt)
            .onSubmit(of: .search) {
                onSubmit(text.wrappedValue)
                text.wrappedValue = ""
            }
        // `.searchFocused` needs a concrete binding, so branch on whether a
        // host opted into programmatic focus (e.g. the daily challenge
        // auto-focusing the field when it opens).
        return Group {
            if let focused {
                field.searchFocused(focused)
            } else {
                field
            }
        }
    }
}

extension View {
    /// Focuses the field once a round, unless the page is left before that.
    func takesKeyboard(_ isFocused: FocusState<Bool>.Binding, when isWanted: Bool = true, round: Int = 0) -> some View {
        modifier(KeyboardOnOpening(isFocused: isFocused, isWanted: isWanted, round: round))
    }
}

private struct KeyboardOnOpening: ViewModifier {
    let isFocused: FocusState<Bool>.Binding
    let isWanted: Bool
    let round: Int
    @State private var lastRound: Int?

    func body(content: Content) -> some View {
        content.task(id: round) {
            guard isWanted, lastRound != round else { return }
            // A short hop past the first layout pass lets the field install
            // before it claims focus, which the keyboard reliably follows.
            guard (try? await Task.sleep(for: .seconds(0.4))) != nil else { return }
            lastRound = round
            isFocused.wrappedValue = true
        }
    }
}

struct ChallengeSearchField: View {
    @Binding var searchText: String
    let suggestions: CountrySearchIndex<String>
    /// Already-guessed items, greyed out in the suggestion list. Only the
    /// daily challenge (five attempts) has any.
    var guessedItems: Set<String> = []
    let isDarkMode: Bool
    /// Liquid glass styling (iOS 26) for in-game HUDs; the default card look
    /// is kept for the daily challenge.
    var usesGlass: Bool = false
    /// Reports keyboard focus changes so a host can adapt its layout (e.g.
    /// hide an adjacent button while typing).
    var onFocusChange: ((Bool) -> Void)? = nil
    /// When true, the field grabs keyboard focus as soon as it appears so the
    /// user can start typing immediately (used by the daily challenge).
    var autofocus: Bool = false
    var placeholder = "Type your guess..."
    /// Where the suggestion list stops growing and scrolls.
    var suggestionsMaxHeight: CGFloat = ChallengeSuggestionList.defaultMaxHeight
    let onSubmit: (String) -> Void

    @State private var showSuggestions = false
    @FocusState private var isFieldFocused: Bool

    /// Fixed height of the glass field row, so in-game HUD buttons can match.
    static let fieldHeight: CGFloat = 46

    private var filtered: [SearchMatch<String>] {
        suggestions.suggestions(for: searchText)
    }

    var body: some View {
        VStack(spacing: 0) {
            // Suggestions open upward, above the text field
            if showSuggestions && !filtered.isEmpty {
                ChallengeSuggestionList(
                    suggestions: filtered,
                    guessedItems: guessedItems,
                    isDarkMode: isDarkMode,
                    usesGlass: usesGlass,
                    maxHeight: suggestionsMaxHeight,
                    onSelect: { suggestion in
                        searchText = suggestion
                        showSuggestions = false
                        onSubmit(suggestion)
                    }
                )
                .padding(.bottom, 4)
            }

            // The field itself is a capsule under glass — the native iOS 26
            // search-field shape — and the classic rounded card otherwise
            if usesGlass, #available(iOS 26, *) {
                fieldRow
                    .glassEffect()
            } else {
                fieldRow
                    .background(
                        RoundedRectangle(cornerRadius: 12)
                            .fill(AppColors.cardBackground(isDarkMode: isDarkMode))
                            .shadow(color: .black.opacity(isDarkMode ? 0.3 : 0.08), radius: 8, y: 2)
                    )
            }
        }
        .takesKeyboard($isFieldFocused, when: autofocus)
    }

    private var fieldRow: some View {
        HStack(spacing: 12) {
            Image(systemName: "magnifyingglass")
                .foregroundColor(AppColors.textMuted(isDarkMode: isDarkMode))

            TextField(placeholder, text: $searchText)
                .textFieldStyle(.plain)
                .font(.voyageText(16))
                .foregroundColor(AppColors.textPrimary(isDarkMode: isDarkMode))
                .autocorrectionDisabled()
                .textInputAutocapitalization(.words)
                .focused($isFieldFocused)
                .onChange(of: searchText) {
                    showSuggestions = !searchText.isEmpty
                }
                .onChange(of: isFieldFocused) { _, focused in
                    onFocusChange?(focused)
                }

            if !searchText.isEmpty {
                Button {
                    searchText = ""
                    showSuggestions = false
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundColor(AppColors.textMuted(isDarkMode: isDarkMode))
                }
            }
        }
        .padding(.horizontal, 16)
        // Glass: fixed height shared with the HUD buttons beside it.
        // Card (daily challenge): original padding-derived height.
        .frame(height: usesGlass ? Self.fieldHeight : nil)
        .padding(.vertical, usesGlass ? 0 : 12)
    }
}

/// A scrolling page of clues with the guess search at the bottom: on iOS 26 the
/// system's bottom-bar search field with suggestions floating above it, before
/// that a `ChallengeSearchField`. `onSubmit` gets the suggestion to guess: the
/// tapped one, or the top match for typed text. Hosts sit in a `NavigationStack`.
/// The daily challenge and Trivia use it.
struct GuessSearchPage<Content: View>: View {
    @Binding var searchText: String
    let suggestions: CountrySearchIndex<String>
    var guessedItems: Set<String> = []
    let isDarkMode: Bool
    var prompt = "Type your guess..."
    let onSubmit: (String) -> Void
    @ViewBuilder let content: () -> Content

    @FocusState private var isSearchFocused: Bool

    var body: some View {
        let page = ScrollView {
            content()
                .padding(.vertical, 24)
        }

        if #available(iOS 26, *) {
            // The dropdown is a bottom ZStack layer, not an `.overlay`: the
            // ZStack proposes the full width, so `maxWidth: .infinity` fills the
            // screen instead of collapsing to the widest row.
            ZStack(alignment: .bottom) {
                page
                GuessSuggestionDropdown(
                    suggestions: suggestions,
                    query: searchText,
                    guessedItems: guessedItems,
                    isDarkMode: isDarkMode,
                    usesGlass: true,
                    onSelect: { guess in
                        onSubmit(guess)
                        searchText = ""
                    }
                )
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 20)
                .padding(.bottom, 12)
            }
            .bottomBarGuessSearch(text: $searchText, prompt: prompt, focused: $isSearchFocused) { typed in
                onSubmit(suggestions.guessToSubmit(for: typed))
            }
            .takesKeyboard($isSearchFocused)
        } else {
            page
                .safeAreaInset(edge: .bottom) {
                    ChallengeSearchField(
                        searchText: $searchText,
                        suggestions: suggestions,
                        guessedItems: guessedItems,
                        isDarkMode: isDarkMode,
                        autofocus: true,
                        placeholder: prompt,
                        onSubmit: { typed in
                            onSubmit(suggestions.guessToSubmit(for: typed))
                            searchText = ""
                        }
                    )
                    .padding(.horizontal, 20)
                    .padding(.vertical, 12)
                    .background(AppColors.pageBackground(isDarkMode: isDarkMode))
                }
        }
    }
}
