import SwiftUI

struct NZSlider: View {
    let title: String
    @Binding var value: Double
    let range: ClosedRange<Double>
    var neutral: Double = 0
    var format: (Double) -> String = { String(Int(($0 * 100).rounded())) }
    var onEditingChanged: (Bool) -> Void = { _ in }

    var body: some View {
        let changed: Bool = abs(value - neutral) > 0.0005
        VStack(spacing: 2) {
            HStack {
                Text(title)
                    .font(NZFont.medium(12))
                    .foregroundColor(Theme.silver)
                Spacer()
                Text(format(value))
                    .font(NZFont.mono(12))
                    .foregroundColor(changed ? Theme.amber : Theme.muted)
            }
            .contentShape(Rectangle())
            .onTapGesture(count: 2) {
                onEditingChanged(true)
                value = neutral
                onEditingChanged(false)
            }
            Slider(value: $value, in: range, onEditingChanged: onEditingChanged)
                .tint(changed ? Theme.amber : Theme.paper)
        }
    }
}

struct NZChip: View {
    let title: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(NZFont.medium(12))
                .foregroundColor(selected ? Theme.shutterBlack : Theme.silver)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(Capsule().fill(selected ? Theme.paper : Theme.surface))
                .overlay(Capsule().stroke(Theme.hairline, lineWidth: selected ? 0 : 1))
        }
        .buttonStyle(.plain)
    }
}

struct NZSegmented: View {
    let items: [String]
    @Binding var selection: Int

    var body: some View {
        HStack(spacing: 2) {
            ForEach(0..<items.count, id: \.self) { i in
                Button(action: { selection = i }) {
                    Text(items[i])
                        .font(NZFont.medium(12))
                        .foregroundColor(selection == i ? Theme.paper : Theme.muted)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 8).fill(selection == i ? Theme.elevated : Color.clear))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(2)
        .background(RoundedRectangle(cornerRadius: 10).fill(Theme.surface))
    }
}

struct NZToggleRow: View {
    let title: String
    @Binding var isOn: Bool

    var body: some View {
        Toggle(isOn: $isOn) {
            Text(title)
                .font(NZFont.medium(13))
                .foregroundColor(Theme.silver)
        }
        .tint(Theme.amber)
    }
}

struct NZIconButton: View {
    let icon: String
    var size: CGFloat = 18
    var color: Color = Theme.paper
    var enabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            FAIcon(icon, size: size, color: enabled ? color : Theme.hairline)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

struct NZPrimaryButton: View {
    let title: String
    var icon: String? = nil
    var filled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if let icon = icon {
                    FAIcon(icon, size: 15, color: filled ? Theme.shutterBlack : Theme.paper)
                }
                Text(title)
                    .font(NZFont.semibold(14))
                    .foregroundColor(filled ? Theme.shutterBlack : Theme.paper)
            }
            .padding(.horizontal, 18)
            .frame(minHeight: 44)
            .frame(maxWidth: .infinity)
            .background(RoundedRectangle(cornerRadius: 12).fill(filled ? Theme.paper : Theme.surface))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Theme.hairline, lineWidth: filled ? 0 : 1))
        }
        .buttonStyle(.plain)
    }
}

struct NZSectionTitle: View {
    let title: String

    var body: some View {
        Text(title.uppercased())
            .font(NZFont.semibold(11))
            .foregroundColor(Theme.muted)
            .padding(.top, 6)
    }
}

struct NZToast: View {
    let message: String

    var body: some View {
        Text(message)
            .font(NZFont.medium(13))
            .foregroundColor(Theme.paper)
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(Capsule().fill(Theme.elevated))
            .overlay(Capsule().stroke(Theme.hairline, lineWidth: 1))
    }
}
