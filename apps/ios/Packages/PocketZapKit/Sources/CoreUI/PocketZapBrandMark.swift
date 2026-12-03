import SwiftUI
import DesignSystem

/// Pure-vector PocketZap wallet-bee mark rendered directly from the canonical
/// `shared-resources/icons/logo.svg` geometry with dynamic accent coloring.
public struct PocketZapBrandMark: View {
    private let accent: Color
    private let outlineColor: Color
    private let wingColor: Color

    public init(
        accent: Color = PocketZapColors.accent,
        outlineColor: Color = Color(red: 0xF5 / 255, green: 0xF3 / 255, blue: 0xFF / 255),
        wingColor: Color = Color.white.opacity(0.16)
    ) {
        self.accent = accent
        self.outlineColor = outlineColor
        self.wingColor = wingColor
    }

    public var body: some View {
        Canvas { context, size in
            let viewW: CGFloat = 199.926
            let viewH: CGFloat = 134.35
            let scale = min(size.width / viewW, size.height / viewH)
            let dx = (size.width - viewW * scale) * 0.5
            let dy = (size.height - viewH * scale) * 0.5

            context.translateBy(x: dx, y: dy)
            context.scaleBy(x: scale, y: scale)

            let accentGradient = GraphicsContext.Shading.linearGradient(
                Gradient(colors: [accent, accent.opacity(0.78)]),
                startPoint: CGPoint(x: 100, y: 12),
                endPoint: CGPoint(x: 100, y: 134)
            )
            let outlineFill = GraphicsContext.Shading.color(outlineColor)
            let wingFill = GraphicsContext.Shading.color(wingColor)

            // 1. Hexagonal wallet body (dynamic accent)
            context.fill(Self.bodyPath, with: accentGradient)

            // 2. Wings (soft translucent white) + outlines
            context.fill(Self.leftLowerWingFill, with: wingFill)
            context.fill(Self.leftLowerWingOutline, with: outlineFill, style: FillStyle(eoFill: true))
            context.fill(Self.leftUpperWingFill, with: wingFill)
            context.fill(Self.leftUpperWingOutline, with: outlineFill, style: FillStyle(eoFill: true))
            context.fill(Self.rightLowerWingFill, with: wingFill)
            context.fill(Self.rightLowerWingOutline, with: outlineFill, style: FillStyle(eoFill: true))
            context.fill(Self.rightUpperWingFill, with: wingFill)
            context.fill(Self.rightUpperWingOutline, with: outlineFill, style: FillStyle(eoFill: true))

            // 3. Antennae & hex body outline
            context.fill(Self.leftAntenna, with: outlineFill)
            context.fill(Self.rightAntenna, with: outlineFill)
            context.fill(Self.hexOutline, with: outlineFill, style: FillStyle(eoFill: true))

            // 4. Lightning stinger (dynamic accent)
            context.fill(Self.lightningStinger, with: accentGradient)

            // 5. Wallet clasp (dynamic accent) + outline
            context.fill(Self.claspFill, with: accentGradient)
            context.fill(Self.claspOutline, with: outlineFill, style: FillStyle(eoFill: true))

            // 6. Wallet button dot + outline
            let dotRect = CGRect(
                x: 116.869 - 6.481,
                y: 51.504 - 6.481,
                width: 6.481 * 2,
                height: 6.481 * 2
            )
            context.fill(Path(ellipseIn: dotRect), with: .color(.white))
            context.fill(Self.buttonOutline, with: outlineFill, style: FillStyle(eoFill: true))
        }
        .aspectRatio(199.926 / 134.35, contentMode: .fit)
    }

    // MARK: - Canonical SVG Paths (shared-resources/icons/logo.svg)

    private static let bodyPath = parseSVGPath(
        "M142.181 65.42 L141.35 35.279 C141.195 29.67 138.06 24.57 133.125 21.899 L106.606 7.549 C101.672 4.878 95.687 5.043 90.907 7.982 L65.219 23.772 C60.439 26.71 57.59 31.976 57.745 37.585 L58.576 67.726 C58.73 73.335 61.866 78.435 66.801 81.106 L93.319 95.457 C98.254 98.127 104.239 97.962 109.019 95.024 L134.706 79.233 C139.487 76.295 142.336 71.029 142.181 65.42 Z"
    )
    private static let leftLowerWingFill = parseSVGPath(
        "M58.144 42.202 L22.909 49.59 C18.387 50.538 15.149 54.526 15.149 59.146 L15.149 59.146 C15.149 63.432 17.943 67.216 22.038 68.478 L31.577 71.416 C34.739 72.39 38.178 71.698 40.716 69.575 L58.144 55.001 Z"
    )
    private static let leftLowerWingOutline = parseSVGPath(
        "M34.469 75.361 C33.158 75.361 31.837 75.166 30.544 74.768 L21.006 71.83 C15.404 70.104 11.642 65.007 11.642 59.147 C11.642 52.901 16.078 47.439 22.19 46.158 L57.425 38.769 C58.458 38.549 59.535 38.812 60.355 39.48 C61.175 40.146 61.651 41.146 61.651 42.202 L61.651 55.001 C61.651 56.04 61.191 57.025 60.394 57.692 L42.966 72.265 C40.539 74.294 37.534 75.361 34.469 75.361 Z M54.637 46.521 L23.629 53.022 C20.747 53.626 18.656 56.202 18.656 59.147 C18.656 61.91 20.43 64.313 23.071 65.126 L32.61 68.065 C34.645 68.69 36.833 68.25 38.466 66.885 L54.637 53.363 Z"
    )
    private static let leftUpperWingFill = parseSVGPath(
        "M58.144 42.202 L35.987 46.848 C27.853 48.553 19.415 45.942 13.666 39.941 L6.745 32.716 C3.093 28.904 2.454 23.115 5.187 18.597 L5.187 18.597 C8.244 13.544 14.593 11.57 19.977 13.999 L58.144 31.219 Z"
    )
    private static let leftUpperWingOutline = parseSVGPath(
        "M30.975 50.877 C23.55 50.877 16.413 47.879 11.134 42.367 L4.213 35.143 C-0.527 30.195 -1.36 22.645 2.186 16.782 C6.158 10.217 14.426 7.647 21.419 10.803 L59.586 28.022 C60.844 28.59 61.651 29.841 61.651 31.219 L61.651 42.202 C61.651 43.862 60.488 45.294 58.864 45.634 L36.706 50.28 C34.795 50.681 32.875 50.877 30.975 50.877 Z M15.184 16.474 C12.401 16.474 9.708 17.898 8.187 20.413 C6.28 23.566 6.728 27.629 9.278 30.291 L16.199 37.514 C21.143 42.677 28.271 44.884 35.267 43.415 L54.637 39.354 L54.637 33.485 L18.534 17.196 C17.451 16.707 16.309 16.474 15.184 16.474 Z"
    )
    private static let rightLowerWingFill = parseSVGPath(
        "M141.782 42.202 L177.016 49.59 C181.538 50.538 184.777 54.526 184.777 59.146 L184.777 59.146 C184.777 63.432 181.983 67.216 177.887 68.478 L168.349 71.416 C165.187 72.39 161.748 71.698 159.21 69.575 L141.782 55.001 Z"
    )
    private static let rightLowerWingOutline = parseSVGPath(
        "M165.457 75.361 C162.392 75.361 159.387 74.295 156.96 72.265 L139.532 57.692 C138.735 57.025 138.274 56.04 138.274 55.001 L138.274 42.202 C138.274 41.146 138.75 40.146 139.571 39.48 C140.391 38.812 141.467 38.55 142.501 38.769 L177.736 46.158 C183.848 47.439 188.284 52.901 188.284 59.147 C188.284 65.007 184.521 70.104 178.92 71.83 L169.381 74.768 C168.089 75.166 166.767 75.361 165.457 75.361 Z M145.288 53.363 L161.46 66.885 C163.094 68.25 165.284 68.695 167.316 68.065 L176.855 65.126 C179.496 64.313 181.27 61.91 181.27 59.147 C181.27 56.202 179.178 53.626 176.297 53.022 L145.288 46.521 Z"
    )
    private static let rightUpperWingFill = parseSVGPath(
        "M141.782 42.202 L163.939 46.848 C172.073 48.553 180.511 45.942 186.259 39.941 L193.181 32.716 C196.833 28.904 197.472 23.115 194.739 18.597 L194.739 18.597 C191.682 13.544 185.333 11.57 179.949 13.999 L141.782 31.219 Z"
    )
    private static let rightUpperWingOutline = parseSVGPath(
        "M168.95 50.877 C167.05 50.877 165.131 50.681 163.219 50.28 L141.062 45.634 C139.437 45.294 138.274 43.862 138.274 42.202 L138.274 31.219 C138.274 29.841 139.082 28.59 140.339 28.022 L178.507 10.802 C185.498 7.648 193.768 10.217 197.74 16.782 C201.286 22.644 200.453 30.195 195.713 35.142 L188.792 42.367 C183.513 47.879 176.375 50.877 168.95 50.877 Z M145.288 39.354 L164.659 43.415 C171.654 44.879 178.783 42.675 183.727 37.515 L190.648 30.291 C193.198 27.628 193.646 23.566 191.738 20.413 C189.602 16.882 185.152 15.497 181.392 17.196 L145.288 33.485 Z"
    )
    private static let leftAntenna = parseSVGPath(
        "M82.138 17.01 C81.543 17.01 80.94 16.859 80.388 16.539 L63.076 6.544 C61.399 5.576 60.824 3.432 61.793 1.754 C62.761 0.076 64.907 -0.498 66.583 0.47 L83.895 10.465 C85.572 11.434 86.147 13.578 85.178 15.256 C84.529 16.381 83.35 17.01 82.138 17.01 Z"
    )
    private static let rightAntenna = parseSVGPath(
        "M117.788 17.01 C116.576 17.01 115.397 16.381 114.748 15.256 C113.779 13.578 114.354 11.434 116.031 10.465 L133.343 0.47 C135.021 -0.498 137.165 0.077 138.133 1.754 C139.102 3.432 138.527 5.576 136.85 6.544 L119.538 16.539 C118.986 16.859 118.383 17.01 117.788 17.01 Z"
    )
    private static let hexOutline = parseSVGPath(
        "M135.688 19.79 L109.568 4.71 C103.648 1.29 96.288 1.29 90.358 4.71 L64.248 19.79 C58.318 23.21 54.638 29.58 54.638 36.43 L54.638 66.58 C54.638 73.42 58.318 79.8 64.248 83.22 L89.848 98 L90.358 98.29 C93.318 100.01 96.638 100.86 99.968 100.86 C101.688 100.86 103.418 100.63 105.088 100.17 C106.638 99.74 108.148 99.12 109.568 98.29 L135.688 83.22 C141.608 79.8 145.288 73.42 145.288 66.58 L145.288 36.43 C145.288 29.58 141.608 23.21 135.688 19.79 Z M138.278 66.58 C138.278 70.92 135.938 74.97 132.178 77.14 L112.198 88.68 L106.068 92.22 C102.298 94.39 97.628 94.39 93.868 92.22 L93.278 91.88 L67.748 77.14 C63.988 74.97 61.648 70.92 61.648 66.58 L61.648 36.43 C61.648 32.08 63.988 28.03 67.748 25.86 L93.868 10.79 C95.748 9.7 97.858 9.16 99.968 9.16 C102.078 9.16 104.178 9.7 106.068 10.79 L132.178 25.86 C135.938 28.03 138.278 32.08 138.278 36.43 Z"
    )
    private static let lightningStinger = parseSVGPath(
        "M84.548 134.35 L97.278 108.96 L83.698 108.96 L89.848 98 L93.278 91.88 L93.868 92.22 C97.628 94.39 102.298 94.39 106.068 92.22 L112.198 88.68 L113.618 88.68 L105.088 100.17 L104.048 101.57 L116.228 101.57 Z"
    )
    private static let claspFill = parseSVGPath(
        "M115.904 64.512 L140.684 64.512 C143.836 64.512 146.391 61.957 146.391 58.805 L146.391 44.2 C146.391 41.048 143.836 38.493 140.684 38.493 L115.904 38.493 C108.719 38.493 102.894 44.318 102.894 51.503 L102.894 51.503 C102.894 58.688 108.719 64.512 115.904 64.512 Z"
    )
    private static let claspOutline = parseSVGPath(
        "M140.683 67.012 L115.904 67.012 C107.352 67.012 100.394 60.055 100.394 51.503 C100.394 42.951 107.352 35.993 115.904 35.993 L140.683 35.993 C145.21 35.993 148.891 39.675 148.891 44.201 L148.891 58.805 C148.891 63.33 145.21 67.012 140.683 67.012 Z M115.904 40.993 C110.109 40.993 105.394 45.708 105.394 51.503 C105.394 57.298 110.109 62.012 115.904 62.012 L140.683 62.012 C142.452 62.012 143.891 60.573 143.891 58.805 L143.891 44.201 C143.891 42.432 142.452 40.993 140.683 40.993 Z"
    )
    private static let buttonOutline = parseSVGPath(
        "M116.869 59.562 C112.425 59.562 108.81 55.947 108.81 51.504 C108.81 47.06 112.425 43.445 116.869 43.445 C121.312 43.445 124.927 47.06 124.927 51.504 C124.927 55.947 121.312 59.562 116.869 59.562 Z M116.869 46.599 C114.165 46.599 111.964 48.8 111.964 51.504 C111.964 54.208 114.165 56.408 116.869 56.408 C119.573 56.408 121.773 54.208 121.773 51.504 C121.773 48.8 119.573 46.599 116.869 46.599 Z"
    )

    private static func parseSVGPath(_ d: String) -> Path {
        var path = Path()
        let scanner = Scanner(string: d)
        scanner.charactersToBeSkipped = CharacterSet.whitespacesAndNewlines.union(CharacterSet(charactersIn: ","))

        var cmd: Character = "M"
        while !scanner.isAtEnd {
            if let nextCmd = scanner.scanCharacters(from: CharacterSet(charactersIn: "MLCZmlcz")),
               let first = nextCmd.first {
                cmd = first
                if cmd == "Z" || cmd == "z" {
                    path.closeSubpath()
                    continue
                }
            }
            switch cmd {
            case "M":
                if let x = scanner.scanDouble(), let y = scanner.scanDouble() {
                    path.move(to: CGPoint(x: x, y: y))
                    cmd = "L"
                } else { return path }
            case "L":
                if let x = scanner.scanDouble(), let y = scanner.scanDouble() {
                    path.addLine(to: CGPoint(x: x, y: y))
                } else { return path }
            case "C":
                if let x1 = scanner.scanDouble(), let y1 = scanner.scanDouble(),
                   let x2 = scanner.scanDouble(), let y2 = scanner.scanDouble(),
                   let x = scanner.scanDouble(), let y = scanner.scanDouble() {
                    path.addCurve(
                        to: CGPoint(x: x, y: y),
                        control1: CGPoint(x: x1, y: y1),
                        control2: CGPoint(x: x2, y: y2)
                    )
                } else { return path }
            default:
                return path
            }
        }
        return path
    }
}
