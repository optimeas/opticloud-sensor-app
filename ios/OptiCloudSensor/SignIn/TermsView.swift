import SensorCore
import SwiftUI
import UIKit

/// The terms of use for free accounts, shown by the app itself so that the user accepts exactly the version the app
/// sends (see `docs/spec/onboarding.md`, Terms of use).
struct TermsView: View {
    let terms: Terms
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                Text(Self.text(ofHTML: terms.text))
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding()
            }
            .navigationTitle("Terms of Use")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    /// The text of the HTML in the system font and colors, with its bold and italic parts, paragraphs, and links.
    @MainActor static func text(ofHTML html: String) -> AttributedString {
        guard let data = html.data(using: .utf8),
              let parsed = try? NSAttributedString(
                  data: data,
                  options: [.documentType: NSAttributedString.DocumentType.html, .characterEncoding: String.Encoding.utf8.rawValue],
                  documentAttributes: nil
              )
        else { return AttributedString(html) }
        var text = AttributedString(parsed.string.trimmingCharacters(in: .whitespacesAndNewlines))
        // Keep only emphasis and links; size and color follow the system.
        let trimmedStart = parsed.string.distance(
            from: parsed.string.startIndex,
            to: parsed.string.firstIndex { !$0.isWhitespace && !$0.isNewline } ?? parsed.string.startIndex
        )
        parsed.enumerateAttributes(in: NSRange(location: 0, length: parsed.length)) { attributes, range, _ in
            guard let swiftRange = Range(range, in: parsed.string) else { return }
            let lower = parsed.string.distance(from: parsed.string.startIndex, to: swiftRange.lowerBound) - trimmedStart
            let upper = parsed.string.distance(from: parsed.string.startIndex, to: swiftRange.upperBound) - trimmedStart
            let count = text.characters.count
            let from = max(0, lower), to = min(count, upper)
            guard from < to else { return }
            let start = text.characters.index(text.startIndex, offsetBy: from)
            let end = text.characters.index(text.startIndex, offsetBy: to)
            var font = Font.body
            if let uiFont = attributes[.font] as? UIFont {
                let traits = uiFont.fontDescriptor.symbolicTraits
                if traits.contains(.traitBold) { font = font.bold() }
                if traits.contains(.traitItalic) { font = font.italic() }
            }
            text[start..<end].font = font
            if let link = attributes[.link] as? URL {
                text[start..<end].link = link
            } else if let link = attributes[.link] as? String, let url = URL(string: link) {
                text[start..<end].link = url
            }
        }
        return text
    }
}
