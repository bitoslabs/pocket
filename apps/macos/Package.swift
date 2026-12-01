// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "PocketZapMacOS",
    platforms: [.macOS(.v14)],
    dependencies: [
        .package(path: "../ios/Packages/PocketZapKit"),
    ],
    targets: [
        .executableTarget(
            name: "PocketZapMacOS",
            dependencies: [
                .product(name: "PocketZapKit", package: "PocketZapKit"),
            ],
            resources: [.copy("Resources/AppIcon.icns")]
        ),
    ]
)
