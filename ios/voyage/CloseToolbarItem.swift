import SwiftUI

/// The round ✕ that closes a page or sheet: at the top left of a full-screen
/// page, like the games' `SweepHUDButton`, and at the top right of a sheet, like
/// the Home card's. Android `ScreenCloseButton`.
struct CloseToolbarItem: ToolbarContent {
    let isDarkMode: Bool
    var placement: ToolbarItemPlacement = .cancellationAction
    let action: () -> Void

    var body: some ToolbarContent {
        ToolbarItem(placement: placement) {
            if #available(iOS 26, *) {
                Button(role: .close, action: action)
            } else {
                SweepHUDButton(icon: "xmark", isDarkMode: isDarkMode, action: action)
                    .accessibilityLabel("Close")
            }
        }
    }
}
