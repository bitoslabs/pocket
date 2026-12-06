// swift-tools-version: 6.0
import Foundation
import PackageDescription

let infoPlistPath = URL(fileURLWithPath: #filePath)
    .deletingLastPathComponent()
    .appendingPathComponent("Info.plist")
    .path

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
            resources: [.copy("Resources/AppIcon.icns")],
            linkerSettings: [
                .unsafeFlags([
                    "-Xlinker", "-sectcreate",
                    "-Xlinker", "__TEXT",
                    "-Xlinker", "__info_plist",
                    "-Xlinker", infoPlistPath,
                ])
            ]
        ),
    ]
)
