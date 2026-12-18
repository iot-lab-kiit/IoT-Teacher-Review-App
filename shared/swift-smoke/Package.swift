// swift-tools-version:5.9
import PackageDescription

// Smoke test for the shared XCFramework. Build the framework first (see run.sh).
let package = Package(
    name: "SharedSmoke",
    platforms: [.iOS(.v16)],
    targets: [
        .binaryTarget(name: "Shared", path: "../build/XCFrameworks/debug/Shared.xcframework"),
        .testTarget(name: "SharedSmokeTests", dependencies: ["Shared"]),
    ]
)
