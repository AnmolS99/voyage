import SwiftUI

struct StarryBackground: View {
    let starCount = 150

    var body: some View {
        GeometryReader { geometry in
            ZStack {
                Color.black

                ForEach(0..<starCount, id: \.self) { i in
                    Circle()
                        .fill(Color.white.opacity(Double.random(in: 0.3...1.0)))
                        .frame(width: CGFloat.random(in: 1...3), height: CGFloat.random(in: 1...3))
                        .position(
                            x: CGFloat.random(in: 0...geometry.size.width),
                            y: CGFloat.random(in: 0...geometry.size.height)
                        )
                }
            }
        }
        .ignoresSafeArea()
    }
}

/// Backdrop behind the 3D globe: starry sky in dark mode, warm gradient in light.
struct GlobeBackdrop: View {
    let isDarkMode: Bool

    var body: some View {
        if isDarkMode {
            StarryBackground()
        } else {
            LinearGradient(
                colors: [AppColors.backgroundLightTop, AppColors.backgroundLightBottom],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()
        }
    }
}

struct HomeView: View {
    let globeState: GlobeState
    /// The country list, open on this filter: All from the dock's +, Visited
    /// from its count.
    @Binding var countryList: CountryListFilter?
    @Binding var showingExplore: Bool
    @Binding var newVisit: VisitDraft?

    /// How long the crossfade between globe and map takes. Both renderers stay
    /// in the hierarchy so the switch starts at once; the one faded out stops
    /// working when this has run (`GlobeView.Coordinator.updateVisibility`, and
    /// `MapView.lookToDraw` for the map).
    static let modeSwitchDuration: TimeInterval = 0.3

    var body: some View {
        ZStack {
            // Background - starry or warm gradient based on dark mode (only for globe)
            if globeState.viewMode == .globe {
                GlobeBackdrop(isDarkMode: globeState.isDarkMode)
            }

            // Globe or Map view - fullscreen
            GlobeView(globeState: globeState)
                .ignoresSafeArea()
                .opacity(globeState.viewMode == .globe ? 1 : 0)
                .allowsHitTesting(globeState.viewMode == .globe)

            MapView(globeState: globeState)
                .ignoresSafeArea()
                .opacity(globeState.viewMode == .map ? 1 : 0)
                .allowsHitTesting(globeState.viewMode == .map)

            // UI Overlay
            VStack {
                // Header at top
                header
                    // The visit form reaches up to it.
                    .opacity(newVisit == nil ? 1 : 0)
                    .allowsHitTesting(newVisit == nil)
                    .accessibilityHidden(newVisit != nil)
                    .animation(.easeOut(duration: 0.2), value: newVisit == nil)

                Spacer()
            }

            if newVisit != nil {
                // The globe rests while the form is up, so a tap can't lose what is typed.
                Color.clear
                    .contentShape(Rectangle())
                    .onTapGesture(perform: leaveVisitForm)
                    .ignoresSafeArea()
                    .accessibilityHidden(true)
            }

            GeometryReader { proxy in
                CountriesDock(
                    globeState: globeState,
                    onAddCountry: { countryList = .all },
                    onShowVisited: { countryList = .visited },
                    onExplore: { showingExplore = true },
                    newVisit: $newVisit,
                    availableHeight: proxy.size.height,
                    bottomInset: proxy.safeAreaInsets.bottom
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottom)
            }
        }
        .animation(.easeInOut(duration: Self.modeSwitchDuration), value: globeState.viewMode)
        .toolbar(newVisit == nil ? .automatic : .hidden, for: .tabBar)
        .sheet(item: $countryList) { filter in
            CountryListView(globeState: globeState, filter: filter)
        }
        .sheet(isPresented: $showingExplore) {
            if let country = globeState.selectedCountry {
                CountryExploreView(globeState: globeState, countryName: country)
            }
        }
    }

    private func leaveVisitForm() {
        UIApplication.shared.endEditing()
        if newVisit?.isBlank == true { newVisit = nil }
    }

    private var header: some View {
        HStack(alignment: .top) {
            if #available(iOS 26, *) {
                // Map/Globe toggle — standalone circle
                GlassEffectContainer {
                    Button(action: {
                        withAnimation(.spring(response: 0.5, dampingFraction: 0.8)) {
                            globeState.viewMode = globeState.viewMode == .globe ? .map : .globe
                        }
                    }) {
                        Image(systemName: globeState.viewMode == .globe ? "map" : "globe.europe.africa.fill")
                            .font(.system(size: 17, weight: .medium))
                            .frame(width: 44, height: 44)
                    }
                    .buttonStyle(.glass)
                    .buttonBorderShape(.circle)
                }
            } else {
                legacyToggleButton
            }

            Spacer()
        }
        .padding(.horizontal, 24)
        .padding(.top, 16)
        .padding(.bottom, 12)
        .tint(nil)
    }

    // Fallbacks for iOS < 26
    private var legacyToggleButton: some View {
        Button(action: {
            withAnimation(.spring(response: 0.5, dampingFraction: 0.8)) {
                globeState.viewMode = globeState.viewMode == .globe ? .map : .globe
            }
        }) {
            Image(systemName: globeState.viewMode == .globe ? "map" : "globe.europe.africa.fill")
                .font(.system(size: 18, weight: .medium))
                .foregroundColor(.white)
                .frame(width: 44, height: 44)
                .background(Circle().fill(AppColors.buttonColor))
                .shadow(color: AppColors.buttonColor.opacity(0.4), radius: 8, y: 4)
        }
    }
}
