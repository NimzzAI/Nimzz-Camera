import Foundation
import Combine

final class RecipeStore: ObservableObject {
    static let shared = RecipeStore()

    @Published private(set) var recipes: [SavedRecipe] = []

    private let fileURL: URL

    private init() {
        fileURL = AppPaths.directory("recipes").appendingPathComponent("recipes.json")
        if let data = try? Data(contentsOf: fileURL) {
            let decoder = JSONDecoder()
            decoder.dateDecodingStrategy = .iso8601
            if let list = try? decoder.decode([SavedRecipe].self, from: data) {
                recipes = list
            }
        }
    }

    private func persist() {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        if let data = try? encoder.encode(recipes) {
            try? data.write(to: fileURL, options: .atomic)
        }
    }

    func add(name: String, recipe: EditRecipe) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let finalName = clean.isEmpty ? LF("recipe.default_name", recipes.count + 1) : clean
        let item = SavedRecipe(id: UUID().uuidString, name: finalName, created: Date(), recipe: recipe.portableCopy())
        recipes.insert(item, at: 0)
        persist()
    }

    func delete(_ id: String) {
        recipes.removeAll { $0.id == id }
        persist()
    }

    func find(_ id: String) -> SavedRecipe? {
        for r in recipes where r.id == id { return r }
        return nil
    }
}
