import SwiftUI
import DesignSystem

struct AIMarkdownView: View {
    let markdown: String
    let isStreaming: Bool

    var body: some View {
        let blocks = Self.parseBlocks(markdown)
        VStack(alignment: .leading, spacing: 6) {
            ForEach(Array(blocks.enumerated()), id: \.offset) { idx, block in
                blockView(block)
                if isStreaming && idx == blocks.count - 1 {
                    StreamingCursor()
                }
            }
        }
        .textSelection(.enabled)
    }

    @ViewBuilder
    private func blockView(_ block: Block) -> some View {
        switch block {
        case .heading(let level, let text):
            inlineText(text)
                .font(level <= 2 ? .subheadline.weight(.bold) : .callout.weight(.bold))
                .foregroundStyle(PocketZapColors.text)
                .padding(.top, 2)
        case .paragraph(let text):
            inlineText(text)
                .font(.callout)
                .foregroundStyle(PocketZapColors.text)
                .fixedSize(horizontal: false, vertical: true)
        case .bulletList(let items):
            VStack(alignment: .leading, spacing: 3) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    HStack(alignment: .top, spacing: 6) {
                        Text("•")
                            .font(.callout.weight(.bold))
                            .foregroundStyle(PocketZapColors.accent)
                        inlineText(item)
                            .font(.callout)
                            .foregroundStyle(PocketZapColors.text)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        case .orderedList(let items):
            VStack(alignment: .leading, spacing: 3) {
                ForEach(Array(items.enumerated()), id: \.offset) { num, item in
                    HStack(alignment: .top, spacing: 6) {
                        Text("\(num + 1).")
                            .font(.caption.monospacedDigit().weight(.semibold))
                            .foregroundStyle(PocketZapColors.muted)
                            .padding(.top, 2)
                        inlineText(item)
                            .font(.callout)
                            .foregroundStyle(PocketZapColors.text)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        case .codeBlock(let code):
            ScrollView(.horizontal, showsIndicators: false) {
                Text(code)
                    .font(.caption.monospaced())
                    .foregroundStyle(PocketZapColors.text)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(PocketZapColors.surface2)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        case .quote(let text):
            HStack(alignment: .top, spacing: 8) {
                RoundedRectangle(cornerRadius: 2)
                    .fill(PocketZapColors.accent)
                    .frame(width: 3)
                inlineText(text)
                    .font(.callout)
                    .foregroundStyle(PocketZapColors.text2)
                    .fixedSize(horizontal: false, vertical: true)
            }
        case .rule:
            Divider().overlay(PocketZapColors.borderSoft)
        }
    }

    private func inlineText(_ raw: String) -> Text {
        let options = AttributedString.MarkdownParsingOptions(
            interpretedSyntax: .inlineOnlyPreservingWhitespace
        )
        if let attributed = try? AttributedString(markdown: raw, options: options) {
            return Text(attributed)
        }
        return Text(raw)
    }

    // MARK: - Block Parser

    private enum Block {
        case heading(Int, String)
        case paragraph(String)
        case bulletList([String])
        case orderedList([String])
        case codeBlock(String)
        case quote(String)
        case rule
    }

    private static func parseBlocks(_ markdown: String) -> [Block] {
        let lines = markdown
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")
            .components(separatedBy: "\n")
        var blocks: [Block] = []
        var i = 0

        while i < lines.count {
            let trimmed = lines[i].trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty {
                i += 1
                continue
            }

            if trimmed.hasPrefix("```") {
                var codeLines: [String] = []
                i += 1
                while i < lines.count, !lines[i].trimmingCharacters(in: .whitespaces).hasPrefix("```") {
                    codeLines.append(lines[i])
                    i += 1
                }
                if i < lines.count, lines[i].trimmingCharacters(in: .whitespaces).hasPrefix("```") {
                    i += 1
                }
                blocks.append(.codeBlock(codeLines.joined(separator: "\n")))
                continue
            }

            if let (level, title) = parseHeading(trimmed) {
                blocks.append(.heading(level, title))
                i += 1
                continue
            }

            if isHorizontalRule(trimmed) {
                blocks.append(.rule)
                i += 1
                continue
            }

            if trimmed.hasPrefix(">") {
                var quoteLines: [String] = []
                while i < lines.count {
                    let q = lines[i].trimmingCharacters(in: .whitespaces)
                    guard q.hasPrefix(">") else { break }
                    let stripped = q.dropFirst().trimmingCharacters(in: .whitespaces)
                    quoteLines.append(stripped)
                    i += 1
                }
                blocks.append(.quote(quoteLines.joined(separator: "\n")))
                continue
            }

            if let firstItem = stripBulletPrefix(trimmed) {
                var items = [firstItem]
                i += 1
                while i < lines.count,
                      let nextItem = stripBulletPrefix(lines[i].trimmingCharacters(in: .whitespaces)) {
                    items.append(nextItem)
                    i += 1
                }
                blocks.append(.bulletList(items))
                continue
            }

            if let firstOrdered = stripOrderedPrefix(trimmed) {
                var items = [firstOrdered]
                i += 1
                while i < lines.count,
                      let nextOrdered = stripOrderedPrefix(lines[i].trimmingCharacters(in: .whitespaces)) {
                    items.append(nextOrdered)
                    i += 1
                }
                blocks.append(.orderedList(items))
                continue
            }

            var paraLines = [lines[i]]
            i += 1
            while i < lines.count {
                let next = lines[i].trimmingCharacters(in: .whitespaces)
                if next.isEmpty
                    || next.hasPrefix("```")
                    || parseHeading(next) != nil
                    || isHorizontalRule(next)
                    || next.hasPrefix(">")
                    || stripBulletPrefix(next) != nil
                    || stripOrderedPrefix(next) != nil {
                    break
                }
                paraLines.append(lines[i])
                i += 1
            }
            blocks.append(.paragraph(paraLines.joined(separator: "\n")))
        }
        return blocks
    }

    private static func parseHeading(_ line: String) -> (Int, String)? {
        var hashes = 0
        for ch in line {
            if ch == "#" { hashes += 1 } else { break }
        }
        guard (1...4).contains(hashes) else { return nil }
        let rest = line.dropFirst(hashes)
        guard rest.first == " " else { return nil }
        let title = rest.trimmingCharacters(in: .whitespaces)
        return title.isEmpty ? nil : (hashes, title)
    }

    private static func isHorizontalRule(_ line: String) -> Bool {
        guard line.count >= 3 else { return false }
        return line.allSatisfy { $0 == "-" } || line.allSatisfy { $0 == "*" } || line.allSatisfy { $0 == "_" }
    }

    private static func stripBulletPrefix(_ line: String) -> String? {
        for prefix in ["- ", "* ", "+ "] where line.hasPrefix(prefix) {
            return String(line.dropFirst(prefix.count))
        }
        return nil
    }

    private static func stripOrderedPrefix(_ line: String) -> String? {
        guard let dotIndex = line.firstIndex(where: { $0 == "." || $0 == ")" }),
              dotIndex > line.startIndex,
              line[..<dotIndex].allSatisfy(\.isNumber)
        else { return nil }
        let after = line.index(after: dotIndex)
        guard after < line.endIndex, line[after] == " " else { return nil }
        return String(line[line.index(after: after)...])
    }
}

private struct StreamingCursor: View {
    @State private var visible = true

    var body: some View {
        RoundedRectangle(cornerRadius: 2)
            .fill(PocketZapColors.accent)
            .frame(width: 7, height: 14)
            .opacity(visible ? 1 : 0.25)
            .onAppear {
                withAnimation(.easeInOut(duration: 0.55).repeatForever(autoreverses: true)) {
                    visible.toggle()
                }
            }
    }
}
