import SwiftUI

struct RecipePanel: View {
    @ObservedObject var session: EditSession
    @ObservedObject private var store = RecipeStore.shared
    @State private var name = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(L("recipe.hint"))
                .font(NZFont.regular(12))
                .foregroundColor(Theme.muted)
            HStack(spacing: 8) {
                TextField(L("recipe.name_placeholder"), text: $name)
                    .font(NZFont.regular(15))
                    .foregroundColor(Theme.paper)
                    .padding(10)
                    .background(RoundedRectangle(cornerRadius: 8).fill(Theme.surface))
                Button(action: save) {
                    FAIcon("floppy-disk", size: 16, color: Theme.shutterBlack)
                        .frame(width: 48, height: 44)
                        .background(RoundedRectangle(cornerRadius: 10).fill(Theme.paper))
                }
                .buttonStyle(.plain)
            }
            if store.recipes.isEmpty {
                Text(L("recipe.empty"))
                    .font(NZFont.regular(12))
                    .foregroundColor(Theme.silver)
            }
            ForEach(store.recipes) { item in
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.name)
                            .font(NZFont.medium(14))
                            .foregroundColor(Theme.paper)
                        Text(Presets.find(item.recipe.filterID).name)
                            .font(NZFont.mono(10))
                            .foregroundColor(Theme.muted)
                    }
                    Spacer()
                    Button(action: { session.replaceRecipe(item.recipe) }) {
                        Text(L("recipe.apply"))
                            .font(NZFont.semibold(12))
                            .foregroundColor(Theme.shutterBlack)
                            .padding(.horizontal, 14)
                            .frame(minHeight: 34)
                            .background(Capsule().fill(Theme.paper))
                    }
                    .buttonStyle(.plain)
                    Button(action: { store.delete(item.id) }) {
                        FAIcon("trash", size: 14, color: Theme.record).frame(width: 34, height: 34)
                    }
                    .buttonStyle(.plain)
                }
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 10).fill(Theme.surface))
            }
        }
    }

    private func save() {
        store.add(name: name, recipe: session.recipe)
        name = ""
    }
}
