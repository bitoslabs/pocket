import SwiftUI
import CoreImage
import CoreImage.CIFilterBuiltins
import DesignSystem
import CoreUI
import AICore

#if os(iOS)
import UIKit
#elseif os(macOS)
import AppKit
#endif

@MainActor
struct AITopupSheet: View {
    let assistant: AIAssistantModel
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase
    @State private var copied = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let invoice = assistant.topupInvoice {
                        invoiceStep(invoice)
                    } else {
                        packSelectionStep
                    }
                }
                .padding(PocketZapSpacing.lg)
            }
            .background(PocketZapColors.bg)
            .navigationTitle(assistant.topupInvoice == nil ? "Top up AI credits" : "Pay with Lightning")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                if assistant.topupInvoice != nil {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Packs") {
                            copied = false
                            assistant.backToPacks()
                        }
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { assistant.closeTopup() }
                }
            }
        }
        #if os(macOS)
        .frame(minWidth: 420, minHeight: 480)
        #endif
        .onChange(of: scenePhase) { _, phase in
            if phase == .active, assistant.topupOrderId != nil {
                Task { await assistant.recheckTopup() }
            }
        }
        .onDisappear {
            assistant.cancelTopupPolling()
        }
    }

    // MARK: - Step 1: Choose Pack

    @ViewBuilder
    private var packSelectionStep: some View {
        HStack(spacing: 10) {
            ZStack {
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .fill(PocketZapColors.zap.opacity(0.14))
                    .frame(width: 34, height: 34)
                Image(systemName: "bolt.fill")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(PocketZapColors.zap)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text("Current balance")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                Text("\(AIAssistantModel.formatCredits(assistant.balanceUnits ?? "0")) credits")
                    .font(.headline)
                    .foregroundStyle(PocketZapColors.text)
            }
            Spacer()
        }
        .padding(12)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )

        if assistant.giftsLoading && assistant.gifts.isEmpty {
            Text("Checking for gifts…")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
        }

        ForEach(assistant.gifts) { gift in
            let isClaiming = assistant.claimingGiftID == gift.id
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(gift.title)
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    if let message = gift.message, !message.isEmpty {
                        Text(message)
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                    Text(
                        "+\(AIAssistantModel.formatCredits(gift.amountUnits)) credits"
                    )
                    .font(.caption.weight(.bold))
                    .foregroundStyle(PocketZapColors.zap)
                }
                Spacer()
                Button {
                    Task { await assistant.claimGift(gift) }
                } label: {
                    if isClaiming {
                        ProgressView()
                            .controlSize(.small)
                    } else {
                        Text("Claim")
                            .font(.caption.weight(.bold))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(PocketZapColors.zap)
                            .foregroundStyle(.black)
                            .clipShape(Capsule())
                    }
                }
                .buttonStyle(.plain)
                .disabled(assistant.claimingGiftID != nil)
            }
            .padding(12)
            .background(PocketZapColors.zap.opacity(0.1))
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(PocketZapColors.zap.opacity(0.35), lineWidth: 1)
            )
        }

        if let notice = assistant.giftNotice {
            Text(notice)
                .font(.caption.weight(.medium))
                .foregroundStyle(PocketZapColors.zap)
        }

        Text("Choose a pack. Credits are added automatically after the Lightning invoice is paid.")
            .font(.caption)
            .foregroundStyle(PocketZapColors.muted)

        if let error = assistant.errorMessage {
            Text(error)
                .font(.caption)
                .foregroundStyle(PocketZapColors.expense)
        }

        if assistant.packsLoading && assistant.packs.isEmpty {
            VStack(spacing: 10) {
                ProgressView()
                Text("Loading credit packs…")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 28)
        } else if assistant.packs.isEmpty {
            VStack(spacing: 12) {
                Text(assistant.packsError ?? "No credit packs are available right now.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.text2)
                    .multilineTextAlignment(.center)
                Button {
                    Task { await assistant.retryLoadPacks() }
                } label: {
                    Text("Retry")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(PocketZapColors.accent)
                        .foregroundStyle(.white)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(16)
            .background(PocketZapColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        } else {
            VStack(spacing: 10) {
                ForEach(assistant.packs) { pack in
                    let isCreating = assistant.topupPhase == .creating && assistant.selectedPack?.id == pack.id
                    Button {
                        Task { await assistant.createTopup(pack: pack) }
                    } label: {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(pack.label)
                                    .font(.headline)
                                    .foregroundStyle(PocketZapColors.text)
                                Text("\(AIAssistantModel.formatCredits(pack.credits)) credits")
                                    .font(.caption)
                                    .foregroundStyle(PocketZapColors.muted)
                            }
                            Spacer()
                            if isCreating {
                                ProgressView()
                                    .controlSize(.small)
                            } else {
                                HStack(spacing: 4) {
                                    Image(systemName: "bolt.fill")
                                        .font(.caption2.weight(.bold))
                                    Text("\(AIAssistantModel.formatCredits(pack.prices["SAT"])) sats")
                                        .font(.caption.monospaced().weight(.bold))
                                }
                                .foregroundStyle(PocketZapColors.zap)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(PocketZapColors.zap.opacity(0.14))
                                .clipShape(Capsule())
                            }
                        }
                        .padding(14)
                        .background(PocketZapColors.surface)
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16, style: .continuous)
                                .strokeBorder(
                                    isCreating ? PocketZapColors.accent : PocketZapColors.borderSoft,
                                    lineWidth: 1
                                )
                        )
                    }
                    .buttonStyle(.plain)
                    .disabled(assistant.topupPhase == .creating)
                }
            }
        }

        Text("Zero-retention by default · pay with any Lightning wallet")
            .font(.caption2)
            .foregroundStyle(PocketZapColors.muted)
            .frame(maxWidth: .infinity, alignment: .center)
            .padding(.top, 4)
    }

    // MARK: - Step 2: Lightning Invoice

    @ViewBuilder
    private func invoiceStep(_ invoice: String) -> some View {
        if let pack = assistant.selectedPack {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(pack.label)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                    Text("\(AIAssistantModel.formatCredits(pack.credits)) credits")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                Text("\(AIAssistantModel.formatCredits(pack.prices["SAT"])) sats")
                    .font(.subheadline.monospaced().weight(.bold))
                    .foregroundStyle(PocketZapColors.zap)
            }
            .padding(12)
            .background(PocketZapColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        }

        if let qr = makeQrImage(invoice.uppercased()) {
            HStack {
                Spacer()
                qr
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 210, height: 210)
                    .padding(12)
                    .background(Color.white)
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                    )
                Spacer()
            }
        }

        if let status = assistant.topupStatus {
            statusPill(status)
        }

        HStack(spacing: 8) {
            Text(shortenInvoice(invoice))
                .font(.caption.monospaced())
                .foregroundStyle(PocketZapColors.text2)
                .lineLimit(1)
                .truncationMode(.middle)
                .textSelection(.enabled)
            Spacer()
            Button {
                copy(invoice)
                copied = true
                Task {
                    try? await Task.sleep(for: .seconds(1.8))
                    copied = false
                }
            } label: {
                Label(copied ? "Copied" : "Copy", systemImage: copied ? "checkmark" : "doc.on.doc")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(copied ? PocketZapColors.income : PocketZapColors.accent)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(
                        (copied ? PocketZapColors.income : PocketZapColors.accent).opacity(0.12)
                    )
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )

        if assistant.topupPhase == .paid {
            Button {
                assistant.closeTopup()
            } label: {
                Text("Done")
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(PocketZapColors.accent)
                    .foregroundStyle(.white)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
        } else {
            VStack(spacing: 8) {
                Button {
                    if let url = URL(string: "lightning:\(invoice)") {
                        openURL(url)
                    }
                } label: {
                    Label("Open Lightning wallet", systemImage: "bolt.fill")
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(PocketZapColors.accent)
                        .foregroundStyle(.white)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)

                Button {
                    Task { await assistant.recheckTopup() }
                } label: {
                    HStack(spacing: 6) {
                        if assistant.checkingPayment {
                            ProgressView()
                                .controlSize(.small)
                        } else {
                            Image(systemName: "arrow.clockwise")
                                .font(.caption.weight(.semibold))
                        }
                        Text(assistant.checkingPayment ? "Checking payment…" : "I've paid — Check payment")
                            .font(.subheadline.weight(.semibold))
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(PocketZapColors.surface)
                    .foregroundStyle(PocketZapColors.accent)
                    .clipShape(Capsule())
                    .overlay(Capsule().strokeBorder(PocketZapColors.accent.opacity(0.4), lineWidth: 1))
                }
                .buttonStyle(.plain)
                .disabled(assistant.checkingPayment)

                Button {
                    copied = false
                    assistant.backToPacks()
                } label: {
                    Text("Choose another pack")
                        .font(.subheadline.weight(.medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(PocketZapColors.surface)
                        .foregroundStyle(PocketZapColors.text)
                        .clipShape(Capsule())
                        .overlay(Capsule().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            Text("Invoices expire after about 15 minutes. Keep this sheet open to watch confirmation.")
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder
    private func statusPill(_ status: String) -> some View {
        let color: Color = {
            switch assistant.topupPhase {
            case .paid: return PocketZapColors.income
            case .expired, .failed: return PocketZapColors.expense
            default: return PocketZapColors.zap
            }
        }()

        HStack(spacing: 8) {
            switch assistant.topupPhase {
            case .paid:
                Image(systemName: "checkmark.circle.fill")
                    .foregroundStyle(color)
            case .expired, .failed:
                Image(systemName: "exclamationmark.triangle.fill")
                    .foregroundStyle(color)
            default:
                ProgressView()
                    .controlSize(.small)
                    .tint(color)
            }
            Text(status)
                .font(.caption.weight(.semibold))
                .foregroundStyle(color)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 9)
        .padding(.horizontal, 14)
        .background(color.opacity(0.12))
        .clipShape(Capsule())
    }

    private func shortenInvoice(_ invoice: String) -> String {
        guard invoice.count > 42 else { return invoice }
        return "\(invoice.prefix(22))…\(invoice.suffix(14))"
    }

    private func copy(_ value: String) {
        #if os(iOS)
        UIPasteboard.general.string = value
        #elseif os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
    }

    private func makeQrImage(_ value: String) -> Image? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(value.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let scaled = output.transformed(by: CGAffineTransform(scaleX: 8, y: 8))
        let context = CIContext()
        guard let cgImage = context.createCGImage(scaled, from: scaled.extent) else {
            return nil
        }
        #if os(iOS)
        return Image(uiImage: UIImage(cgImage: cgImage))
        #elseif os(macOS)
        return Image(nsImage: NSImage(cgImage: cgImage, size: NSSize(width: cgImage.width, height: cgImage.height)))
        #endif
    }
}
