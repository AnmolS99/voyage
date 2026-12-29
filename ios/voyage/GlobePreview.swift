import SceneKit
import SwiftUI

/// Where the preview globe is turned to, in radians. Android `GlobePreviewMotion`.
struct GlobePreviewPose: Equatable {
    /// The pose of the stills from `scripts/generate_globe_previews.py`.
    static let home = GlobePreviewPose(latitude: 20 * .pi / 180, longitude: 15 * .pi / 180)

    private static let maxLatitude = Float(GlobeCamera.maxCameraLatitude) * .pi / 180

    var latitude: Float
    var longitude: Float

    /// Turned so the surface follows a finger moving right and down by these angles.
    func turned(right: Float, down: Float) -> GlobePreviewPose {
        GlobePreviewPose(
            latitude: min(Self.maxLatitude, max(-Self.maxLatitude, latitude + down)),
            longitude: longitude - right
        )
    }

    /// `home`, by the shortest way around from here.
    var nearestHome: GlobePreviewPose {
        let turns = ((longitude - Self.home.longitude) / (2 * .pi)).rounded()
        return GlobePreviewPose(latitude: Self.home.latitude, longitude: Self.home.longitude + turns * 2 * .pi)
    }
}

/// The bundled still of a style's globe.
private struct GlobePreviewImage: View {
    let style: GlobeStyle

    var body: some View {
        if let image = UIImage(named: style.previewName) {
            Image(uiImage: image).resizable().scaledToFit()
        }
    }
}

/// One mini globe in Settings, ringed when its style is in use.
struct GlobeStyleOption: View {
    let style: GlobeStyle
    let isSelected: Bool
    /// Whether the large globe, which starts on this spot, stands in for it.
    let isPresented: Bool
    let isLocked: Bool
    let onFrameChange: (CGRect) -> Void
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 8) {
                GlobePreviewImage(style: style)
                    .opacity(isPresented ? 0 : 1)
                    // Swapped at once, not faded along with the press
                    .animation(nil, value: isPresented)
                    .aspectRatio(1, contentMode: .fit)
                    .frame(maxWidth: 72)
                    .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { onFrameChange($0) }
                    .padding(4)
                    .overlay(
                        Circle()
                            .stroke(AppColors.buttonColor, lineWidth: 2)
                            .opacity(isSelected ? 1 : 0)
                    )
                    .overlay(alignment: .bottomTrailing) {
                        if isLocked {
                            Image(systemName: "lock.fill")
                                .font(.system(size: 10, weight: .semibold))
                                .foregroundColor(.white)
                                .frame(width: 22, height: 22)
                                .background(Circle().fill(AppColors.buttonColor))
                                .opacity(isPresented ? 0 : 1)
                        }
                    }

                Text(style.displayName)
                    .font(.voyageText(13, weight: isSelected ? .semibold : .regular))
                    .foregroundColor(isSelected ? .primary : .secondary)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.pressable)
        .accessibilityLabel(style.displayName)
        .accessibilityValue(isLocked ? "Not purchased" : "")
        .accessibilityHint("Shows a larger globe")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// A style's globe, large and spinnable: it grows out of the mini globe at
/// `sourceFrame` and shrinks back into it, as `MedalOverlayView` does.
struct GlobePreviewOverlay: View {
    let style: GlobeStyle
    let isCurrent: Bool
    let isDarkMode: Bool
    let sourceFrame: CGRect
    let onUse: () -> Void
    let onDismissed: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var isExpanded = false
    @State private var hasGrown = false
    @State private var targetFrame: CGRect = .zero
    private let store = StyleStore.shared

    var body: some View {
        GeometryReader { geo in
            let origin = geo.frame(in: .global).origin
            let frame = (isExpanded || reduceMotion) && targetFrame != .zero ? targetFrame : sourceFrame
            let isLandscape = geo.size.width > geo.size.height
            let size = max(0, min(320, (isLandscape ? geo.size.height : geo.size.width) - 32))

            ZStack {
                Rectangle()
                    .fill(.ultraThinMaterial)
                    .ignoresSafeArea()
                    .opacity(isExpanded ? 1 : 0)
                    .onTapGesture { dismiss() }

                let layout = isLandscape
                    ? AnyLayout(HStackLayout(spacing: 32))
                    : AnyLayout(VStackLayout(spacing: 20))
                layout {
                    Color.clear
                        .frame(width: size, height: size)
                        .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { targetFrame = $0 }
                    details
                        .opacity(isExpanded ? 1 : 0)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                SpinningGlobePreview(style: style, isLive: hasGrown, isSettling: !isExpanded)
                    // The still and the live globe move as one
                    .geometryGroup()
                    .frame(width: frame.width, height: frame.height)
                    .position(x: frame.midX - origin.x, y: frame.midY - origin.y)
                    .opacity(isExpanded || !reduceMotion ? 1 : 0)
            }
        }
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { dismiss() }
        .task {
            if !store.isUnlocked(style) { await store.loadPrices() }
        }
        .task {
            withAnimation(.spring(response: 0.45, dampingFraction: 0.85), completionCriteria: .logicallyComplete) {
                isExpanded = true
            } completion: {
                hasGrown = isExpanded
            }
        }
    }

    private var details: some View {
        VStack(spacing: 8) {
            Text(style.displayName)
                .font(.voyageDisplay(22))
                .foregroundColor(AppColors.textPrimary(isDarkMode: isDarkMode))
                .accessibilityAddTraits(.isHeader)

            DragToSpinLabel(isDarkMode: isDarkMode)

            Group {
                if isCurrent {
                    Label("Current style", systemImage: "checkmark")
                        .foregroundColor(AppColors.buttonColor)
                } else if store.isUnlocked(style) {
                    primaryButton("Use this style", action: use)
                } else if let price = store.prices[style] {
                    primaryButton("Buy for \(price)") {
                        Task { if await store.buy(style) { use() } }
                    }
                    .disabled(store.isBusy)
                    .opacity(store.isBusy ? 0.6 : 1)
                } else {
                    Text("Not available right now")
                        .foregroundColor(AppColors.textSecondary(isDarkMode: isDarkMode))
                }
            }
            .font(.voyageText(15, weight: .semibold))
            .frame(height: 44)
            .padding(.top, 12)

            if !store.isUnlocked(style) {
                Text(store.message ?? "One-time purchase")
                    .font(.voyageText(13))
                    .foregroundColor(AppColors.textSecondary(isDarkMode: isDarkMode))
                    .multilineTextAlignment(.center)
                Button("Restore purchase") {
                    Task { if await store.restore(style) { use() } }
                }
                .font(.voyageText(15))
                .foregroundColor(AppColors.buttonColor)
                .frame(minHeight: 44)
                .disabled(store.isBusy)
            }

            OverlayCloseButton(title: "Close", isDarkMode: isDarkMode, action: dismiss)
        }
    }

    private func primaryButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .foregroundColor(.white)
                .padding(.horizontal, 28)
                .frame(height: 44)
                .background(Capsule().fill(AppColors.buttonColor))
        }
        .buttonStyle(.pressable)
    }

    private func use() {
        onUse()
        dismiss()
    }

    private func dismiss() {
        withAnimation(.spring(response: 0.4, dampingFraction: 0.85), completionCriteria: .logicallyComplete) {
            isExpanded = false
        } completion: {
            onDismissed()
        }
    }
}

/// The still until the globe is live and has its texture, which then covers it.
private struct SpinningGlobePreview: View {
    let style: GlobeStyle
    let isLive: Bool
    let isSettling: Bool
    @State private var texture: CGImage?

    var body: some View {
        ZStack {
            GlobePreviewImage(style: style)
            if isLive, let texture {
                GlobePreviewSceneView(texture: texture, isSettling: isSettling)
            }
        }
        .accessibilityElement()
        .accessibilityLabel("\(style.displayName) globe")
        .task {
            let name = style.textureName
            texture = await Task.detached(priority: .userInitiated) {
                EarthTexture.spinPreview(named: name)
            }.value
        }
    }
}

/// One textured sphere. Nothing in it moves by itself, so SceneKit draws only
/// while it is dragged, coasting or settling.
private struct GlobePreviewSceneView: UIViewRepresentable {
    let texture: CGImage
    let isSettling: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> SCNView {
        let view = SCNView()
        view.backgroundColor = .clear
        view.antialiasingMode = .multisampling4X
        view.scene = context.coordinator.makeScene(texture: texture)
        view.addGestureRecognizer(UIPanGestureRecognizer(
            target: context.coordinator, action: #selector(Coordinator.handlePan(_:))
        ))
        return view
    }

    func updateUIView(_ view: SCNView, context: Context) {
        context.coordinator.reduceMotion = reduceMotion
        view.isUserInteractionEnabled = !isSettling
        if isSettling { context.coordinator.settle() }
    }

    static func dismantleUIView(_ view: SCNView, coordinator: Coordinator) {
        coordinator.stopCoasting()
    }

    final class Coordinator: NSObject {
        var reduceMotion = false

        private let tiltNode = SCNNode()
        private let spinNode = SCNNode()
        private let inertia = GlobeInertia()
        private var displayLink: CADisplayLink?
        private var pose = GlobePreviewPose.home { didSet { applyPose() } }

        func makeScene(texture: CGImage) -> SCNScene {
            let scene = SCNScene()
            scene.background.contents = UIColor.clear

            let cameraNode = SCNNode()
            let camera = SCNCamera()
            camera.usesOrthographicProjection = true
            // `VIEW_RADIUS` in generate_globe_previews.py
            camera.orthographicScale = 1.02
            cameraNode.camera = camera
            cameraNode.position = SCNVector3(0, 0, GlobeScene.homeCameraDistance)
            scene.rootNode.addChildNode(cameraNode)
            GlobeScene.addLights(to: scene, camera: cameraNode)

            let sphere = SCNSphere(radius: 1)
            sphere.segmentCount = 96
            let material = SCNMaterial()
            material.specular.contents = UIColor.clear
            GlobeScene.setEarthTexture(texture, on: material)
            sphere.materials = [material]
            spinNode.geometry = sphere

            tiltNode.addChildNode(spinNode)
            scene.rootNode.addChildNode(tiltNode)
            applyPose()
            return scene
        }

        private func applyPose() {
            tiltNode.eulerAngles.x = pose.latitude
            spinNode.eulerAngles.y = -pose.longitude - .pi / 2
        }

        func settle() {
            stopCoasting()
            guard pose != pose.nearestHome else { return }
            SCNTransaction.begin()
            SCNTransaction.animationDuration = 0.4
            SCNTransaction.animationTimingFunction = CAMediaTimingFunction(name: .easeOut)
            pose = pose.nearestHome
            SCNTransaction.commit()
        }

        @objc func handlePan(_ gesture: UIPanGestureRecognizer) {
            guard let view = gesture.view, view.bounds.width > 0 else { return }
            // An arc of one radius per radian, so the middle of the globe stays under the finger
            let radius = view.bounds.width / 2

            switch gesture.state {
            case .began, .changed:
                stopCoasting()
                let translation = gesture.translation(in: view)
                gesture.setTranslation(.zero, in: view)
                pose = pose.turned(right: Float(translation.x / radius), down: Float(translation.y / radius))
            case .ended where !reduceMotion:
                let velocity = gesture.velocity(in: view)
                inertia.velocityY = Float(velocity.x / radius)
                inertia.velocityX = Float(velocity.y / radius)
                let link = CADisplayLink(target: self, selector: #selector(coast(_:)))
                link.add(to: .main, forMode: .common)
                displayLink = link
            default:
                break
            }
        }

        @objc private func coast(_ link: CADisplayLink) {
            let step = inertia.step(dt: Float(link.targetTimestamp - link.timestamp))
            pose = pose.turned(right: step.dy, down: step.dx)
            if !inertia.isActive { stopCoasting() }
        }

        func stopCoasting() {
            displayLink?.invalidate()
            displayLink = nil
            inertia.reset()
        }
    }
}
