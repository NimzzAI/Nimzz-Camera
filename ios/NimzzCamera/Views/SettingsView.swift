import SwiftUI

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var options = ExportOptions.fromDefaults()

    private var versionText: String {
        let v = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0"
        let b = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "1"
        return v + " (" + b + ")"
    }

    var body: some View {
        ZStack {
            Theme.chassis.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack {
                        Text(L("settings.title"))
                            .font(NZFont.semibold(20))
                            .foregroundColor(Theme.paper)
                        Spacer()
                        NZIconButton(icon: "xmark", size: 16) { dismiss() }
                    }
                    languageSection
                    VStack(alignment: .leading, spacing: 10) {
                        NZSectionTitle(title: L("settings.export_defaults"))
                        ExportOptionsForm(options: $options)
                    }
                    aboutSection
                }
                .padding(20)
            }
        }
        .preferredColorScheme(.dark)
        .onChange(of: options) { newValue in newValue.saveAsDefaults() }
    }

    private var languageSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            NZSectionTitle(title: L("settings.language"))
            Text(L("settings.language_note"))
                .font(NZFont.regular(13))
                .foregroundColor(Theme.silver)
            NZPrimaryButton(title: L("home.open_settings"), icon: "language", filled: false) {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
        }
    }

    private var aboutSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            NZSectionTitle(title: L("settings.about"))
            HStack(spacing: 10) {
                FAIcon("camera-retro", size: 22)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Nimzz Camera")
                        .font(NZFont.semibold(16))
                        .foregroundColor(Theme.paper)
                    Text(LF("settings.version", versionText))
                        .font(NZFont.mono(11))
                        .foregroundColor(Theme.muted)
                }
            }
            Text(L("settings.developer"))
                .font(NZFont.regular(13))
                .foregroundColor(Theme.silver)
            NZSectionTitle(title: L("settings.credits"))
            Text("Font Awesome Free 7 (CC BY 4.0)")
                .font(NZFont.regular(13))
                .foregroundColor(Theme.silver)
            Text("Fira Sans (SIL OFL 1.1)")
                .font(NZFont.regular(13))
                .foregroundColor(Theme.silver)
            Text("JetBrains Mono (SIL OFL 1.1)")
                .font(NZFont.regular(13))
                .foregroundColor(Theme.silver)
        }
    }
}
