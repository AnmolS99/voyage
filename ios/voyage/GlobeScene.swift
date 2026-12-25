import SceneKit
import SwiftUI
import UIKit
import simd

class GlobeScene {

    // MARK: - Launch pose

    /// The globe's starting turn: facing Europe/Africa (~15°E longitude). Where
    /// the idle spin begins, and where re-selecting Home turns the globe back to
    /// (`GlobeView.Coordinator.returnHomeIfRequested`).
    static let homeRotationY: Float = -.pi / 2 - .pi / 12

    /// The camera's starting distance, looking at the equator.
    static let homeCameraDistance: Float = 4.0

    /// The longitude `homeRotationY` faces, in the terms `flyTo` takes.
    static var homeLongitude: Double {
        -Double(homeRotationY) * 180 / .pi - 90
    }

    // MARK: - Border outline materials

    /// Material for border outlines: width is applied by the geometry shader modifier
    /// (see PolygonTriangulator.outlineShaderModifier) from the `outlineThickness` uniform,
    /// which zoom code scales so borders keep a constant on-screen width.
    /// Single-sided (like the fills), so the GPU culls the globe's back hemisphere.
    static func makeOutlineMaterial() -> SCNMaterial {
        let material = SCNMaterial()
        material.diffuse.contents = UIColor.black
        material.lightingModel = .constant // Make it always visible
        material.isDoubleSided = false
        material.shaderModifiers = [.geometry: PolygonTriangulator.outlineShaderModifier]
        material.setValue(GlobeView.Coordinator.baseOutlineThickness, forKey: "outlineThickness")
        material.setValue(Float(0), forKey: "outlineRaise")
        return material
    }

    static func createScene(globeState: GlobeState, coordinator: GlobeView.Coordinator) -> SCNScene {
        let scene = SCNScene()
        scene.background.contents = UIColor.clear

        // Load pre-built globe from bundle
        if let bundledGlobe = GlobeCache.shared.loadBundledGlobe() {
            scene.rootNode.addChildNode(bundledGlobe)
            coordinator.globeNode = bundledGlobe

            // Rebuild the coordinator's node dictionaries from cached nodes
            rebuildCoordinatorData(from: bundledGlobe, coordinator: coordinator)

            bundledGlobe.eulerAngles.y = homeRotationY

            // Add rotation animation (not saved in bundle)
            let rotation = SCNAction.repeatForever(SCNAction.rotateBy(x: 0, y: CGFloat.pi * 2, z: 0, duration: 60))
            bundledGlobe.runAction(rotation, forKey: "autoRotation")
        } else {
            // Fallback: Generate globe from scratch (should not happen in production)
            let globeNode = createGlobeNode(coordinator: coordinator)
            scene.rootNode.addChildNode(globeNode)
            coordinator.globeNode = globeNode
        }

        // Camera
        let cameraNode = SCNNode()
        cameraNode.name = "camera"
        cameraNode.camera = SCNCamera()
        cameraNode.camera?.fieldOfView = 45
        // Well inside `GlobeCamera.minCameraDistance - 1` (the globe surface at the
        // closest zoom) so deep zoom doesn't clip the surface.
        cameraNode.camera?.zNear = 0.01
        cameraNode.camera?.zFar = 100
        cameraNode.position = SCNVector3(0, 0, homeCameraDistance)
        scene.rootNode.addChildNode(cameraNode)
        coordinator.cameraNode = cameraNode

        addLights(to: scene, camera: cameraNode)

        return scene
    }

    static func addLights(to scene: SCNScene, camera cameraNode: SCNNode) {
        // Main light (sun-like). A child of the camera, so it keeps shining from the
        // viewer's upper right as the camera orbits in latitude — fixed in world space,
        // it lit only the northern hemisphere and left the south pole in shadow.
        let lightNode = SCNNode()
        lightNode.name = "light"
        lightNode.light = SCNLight()
        lightNode.light?.type = .directional
        lightNode.light?.color = UIColor(white: 1.0, alpha: 1.0)
        lightNode.light?.intensity = 800
        // From the upper right but only ~35° off the line of sight (world (1, 1, 2) in the
        // camera's starting pose at (0, 0, 4)): further off — it was ~55° at world (5, 5, 5) —
        // the globe's lower-left quarter faces away from the light and goes dark.
        lightNode.position = SCNVector3(1, 1, -2)
        cameraNode.addChildNode(lightNode)
        lightNode.look(at: SCNVector3(0, 0, 0))

        // Ambient light for fill
        let ambientLightNode = SCNNode()
        ambientLightNode.name = "ambientLight"
        ambientLightNode.light = SCNLight()
        ambientLightNode.light?.type = .ambient
        ambientLightNode.light?.color = UIColor(white: 0.4, alpha: 1.0)
        ambientLightNode.light?.intensity = 600
        scene.rootNode.addChildNode(ambientLightNode)
    }

    static func setEarthTexture(_ contents: Any, on material: SCNMaterial) {
        material.diffuse.contents = contents
        // Shift texture to align with country polygon coordinate system
        // latLonToSphere maps lon=0 to +X axis, but SCNSphere UV has U=0.5 offset
        material.diffuse.contentsTransform = SCNMatrix4MakeTranslation(-0.25, 0, 0)
        material.diffuse.wrapS = .repeat
        // Blend between mipmap levels, and keep the texture sharp where the
        // sphere turns away from the camera toward its edge
        material.diffuse.mipFilter = .linear
        material.diffuse.maxAnisotropy = 16
    }

    private static func createGlobeNode(coordinator: GlobeView.Coordinator) -> SCNNode {
        let globeNode = SCNNode()
        globeNode.name = "globe"

        // Create ocean sphere (base)
        let oceanSphere = SCNSphere(radius: 1.0)
        oceanSphere.segmentCount = GlobeLayer.oceanSegmentCount
        let oceanMaterial = SCNMaterial()
        oceanMaterial.diffuse.contents = AppColors.oceanUI
        oceanMaterial.specular.contents = UIColor.clear
        oceanMaterial.shininess = 0.3
        oceanSphere.materials = [oceanMaterial]

        let oceanNode = SCNNode(geometry: oceanSphere)
        oceanNode.name = "ocean"
        globeNode.addChildNode(oceanNode)
        coordinator.oceanNode = oceanNode

        // Add countries from GeoJSON
        addCountriesFromGeoJSON(to: globeNode, coordinator: coordinator)

        globeNode.eulerAngles.y = homeRotationY

        // Add subtle rotation animation
        let rotation = SCNAction.repeatForever(SCNAction.rotateBy(x: 0, y: CGFloat.pi * 2, z: 0, duration: 60))
        globeNode.runAction(rotation, forKey: "autoRotation")

        return globeNode
    }

    private static func rebuildCoordinatorData(from globeNode: SCNNode, coordinator: GlobeView.Coordinator) {
        // Country nodes are direct children of the globe (see addCountriesFromGeoJSON
        // and GlobeCacheGenerator), so one pass finds them all — rather than a
        // recursive name search of the whole tree per country.
        var nodesByName: [String: SCNNode] = [:]
        for node in globeNode.childNodes {
            if let name = node.name, nodesByName[name] == nil { nodesByName[name] = node }
        }
        coordinator.oceanNode = nodesByName["ocean"]
        for country in CountryDataCache.shared.countries {
            if let node = nodesByName[country.name] {
                coordinator.countryNodes[country.name] = node
            }
            if country.isPointCountry, let outline = nodesByName["\(country.name)_outline"] {
                coordinator.dotOutlineNodes[country.name] = outline
            }
        }

        settleLayersOnGlobeLayerRadii(globeNode)

        // Country borders live in lon x lat sector nodes (culled per frame when on
        // the globe's far side). All share ONE shader-driven material instance, so zoom
        // code updates a single uniform — the cached .scn's materials lack the modifier.
        let material = makeOutlineMaterial()
        var sectorNodes: [SCNNode] = []
        globeNode.enumerateChildNodes { node, _ in
            if node.name?.hasPrefix("outline_sector_") == true {
                node.geometry?.materials = [material]
                sectorNodes.append(node)
            }
        }
        if !sectorNodes.isEmpty {
            coordinator.sharedOutlineMaterial = material
            coordinator.registerOutlineSectors(sectorNodes)
        }
    }

    /// Moves a cached globe's layers onto the `GlobeLayer` radii, whatever radii
    /// `globe.scn` was generated with — so lowering a layer takes effect without
    /// regenerating the cache, and is a no-op once it has been.
    static func settleLayersOnGlobeLayerRadii(_ globeNode: SCNNode) {
        if let ocean = globeNode.childNode(withName: "ocean", recursively: false)?.geometry as? SCNSphere {
            ocean.segmentCount = GlobeLayer.oceanSegmentCount
        }

        func scale(_ node: SCNNode, onto radius: Float) {
            guard let geometry = node.geometry,
                  let built = PolygonTriangulator.builtRadius(of: geometry),
                  built > 0 else { return }
            let s = radius / built
            node.scale = SCNVector3(s, s, s)
        }

        for node in globeNode.childNodes {
            guard node.name != "ocean" else { continue }
            if node.name?.hasPrefix("outline_sector_") == true {
                scale(node, onto: GlobeLayer.outline)
            } else if node.geometry is SCNCylinder || node.geometry is SCNTube {
                // Microstate dot or its ring: positioned, not built, on its radius.
                let p = simd_float3(Float(node.position.x), Float(node.position.y), Float(node.position.z))
                guard simd_length(p) > 0 else { continue }
                let settled = simd_normalize(p) * GlobeLayer.dot
                node.position = SCNVector3(settled.x, settled.y, settled.z)
            } else {
                scale(node, onto: GlobeLayer.fill)
            }
        }
    }

    static func addCountriesFromGeoJSON(to globeNode: SCNNode, coordinator: GlobeView.Coordinator) {
        let countries = CountryDataCache.shared.countries
        let landColor = AppColors.landUI
        var allOutlinePolygons: [Ring] = []

        for country in countries {
            if country.isPointCountry {
                // Render as point marker (small island nations and microstates)
                guard let pointCoord = country.pointCoordinate else { continue }

                // Convert lat/lon to 3D position
                let position = PolygonTriangulator.latLonToSphere(lat: pointCoord.lat, lon: pointCoord.lon, radius: GlobeLayer.dot)

                // Create black outline circle (slightly larger, behind)
                let outlineCircle = SCNCylinder(radius: 0.014, height: 0.0005)
                let outlineMaterial = SCNMaterial()
                outlineMaterial.diffuse.contents = UIColor.black
                outlineMaterial.lightingModel = .constant
                outlineMaterial.isDoubleSided = true
                outlineCircle.materials = [outlineMaterial]

                let outlineNode = SCNNode(geometry: outlineCircle)
                outlineNode.name = "\(country.name)_outline"

                // Create a flat circle (thin cylinder) for the country
                let circle = SCNCylinder(radius: 0.012, height: 0.001)
                let material = SCNMaterial()
                material.diffuse.contents = landColor
                material.specular.contents = UIColor.clear
                material.shininess = 0.2
                material.isDoubleSided = true
                circle.materials = [material]

                let node = SCNNode(geometry: circle)
                node.name = country.name
                node.position = position

                // Orient the circles to face outward from globe center
                let direction = SCNVector3(position.x, position.y, position.z)
                let up = SCNVector3(0, 1, 0)
                node.look(at: SCNVector3(direction.x * 2, direction.y * 2, direction.z * 2), up: up, localFront: SCNVector3(0, 1, 0))

                // Position outline at same location
                outlineNode.position = position
                outlineNode.look(at: SCNVector3(direction.x * 2, direction.y * 2, direction.z * 2), up: up, localFront: SCNVector3(0, 1, 0))

                globeNode.addChildNode(outlineNode)
                globeNode.addChildNode(node)

                coordinator.countryNodes[country.name] = node
                coordinator.dotOutlineNodes[country.name] = outlineNode
            } else {
                // Render as polygon (regular countries)
                if let geometry = PolygonTriangulator.createCountryGeometry(polygons: country.polygons, holes: country.holes) {
                    let material = SCNMaterial()
                    material.diffuse.contents = landColor
                    material.specular.contents = UIColor.clear
                    material.shininess = 0.2
                    // Single-sided: fills face outward, so the GPU culls the back hemisphere
                    material.isDoubleSided = false
                    geometry.materials = [material]

                    let node = SCNNode(geometry: geometry)
                    node.name = country.name
                    globeNode.addChildNode(node)
                    coordinator.countryNodes[country.name] = node

                    allOutlinePolygons.append(contentsOf: country.polygons)
                }
            }
        }

        // Black border outlines merged into lon x lat sector nodes sharing one
        // material/uniform; far-side sectors are hidden per frame. The selected
        // country's colored outline is a separate node managed by
        // GlobeView.Coordinator, drawn thicker and raised above these.
        let outlineMaterial = makeOutlineMaterial()
        var sectorNodes: [SCNNode] = []
        for (index, outlineGeometry) in PolygonTriangulator.createSectoredOutlineGeometries(polygons: allOutlinePolygons).enumerated() {
            outlineGeometry.materials = [outlineMaterial]
            let outlineNode = SCNNode(geometry: outlineGeometry)
            outlineNode.name = "outline_sector_\(index)"
            globeNode.addChildNode(outlineNode)
            sectorNodes.append(outlineNode)
        }
        if !sectorNodes.isEmpty {
            coordinator.sharedOutlineMaterial = outlineMaterial
            coordinator.registerOutlineSectors(sectorNodes)
        }
    }

}
