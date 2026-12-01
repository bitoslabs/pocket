// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "PocketZapKit",
    platforms: [
        .iOS(.v17),
        .macOS(.v14),
    ],
    products: [
        .library(
            name: "PocketZapKit",
            targets: [
                "PocketZapKit",
                "DesignSystem",
                "CoreUI",
                "RustBridge",
                "AppSecurity",
                "FeatureDashboard",
                "FeatureTransactions",
                "FeatureJournal",
                "FeatureBudgets",
                "FeatureSettings",
            ]
        ),
    ],
    targets: [
        .target(name: "DesignSystem"),
        .target(
            name: "CoreUI",
            dependencies: ["DesignSystem"],
            resources: [.process("Resources")]
        ),
        .target(name: "RustBridge"),
        .target(name: "AppSecurity"),
        .target(name: "FeatureDashboard", dependencies: ["DesignSystem", "CoreUI", "RustBridge"]),
        .target(name: "FeatureTransactions", dependencies: ["DesignSystem", "CoreUI", "RustBridge"]),
        .target(name: "FeatureJournal", dependencies: ["DesignSystem", "CoreUI", "RustBridge"]),
        .target(name: "FeatureBudgets", dependencies: ["DesignSystem", "CoreUI", "RustBridge"]),
        .target(name: "FeatureSettings", dependencies: ["DesignSystem", "CoreUI", "RustBridge", "AppSecurity"]),
        .target(
            name: "PocketZapKit",
            dependencies: [
                "DesignSystem",
                "CoreUI",
                "RustBridge",
                "AppSecurity",
                "FeatureDashboard",
                "FeatureTransactions",
                "FeatureJournal",
                "FeatureBudgets",
                "FeatureSettings",
            ]
        ),
    ]
)
