import Foundation
import SensorCore
import Testing

/// The template the app carries, `docs/spec/templates/dashboard.json`.
struct DashboardTemplateTests {
    static let template: Data = (try? Data(contentsOf: TestVectors.directory
        .deletingLastPathComponent()
        .appending(path: "templates/dashboard.json"))) ?? Data()

    @Test func templateHasOnePlaceholderAndNoServerIdentifiers() throws {
        let text = String(decoding: Self.template, as: UTF8.self)
        #expect(text.components(separatedBy: DashboardTemplate.devicePlaceholder).count == 2)
        #expect(!text.contains("data:image"))
    }

    @Test func filledTemplatePointsAtTheDevice() throws {
        let deviceId = "0f6c2a10-0000-4000-8000-0000000000aa"
        let filled = try DashboardTemplate.fill(Self.template, deviceId: deviceId, deviceName: "iPhone Anna")
        guard case .object(let root) = filled, case .object(let configuration)? = root["configuration"],
              case .object(let aliases)? = configuration["entityAliases"]
        else { Issue.record("no aliases"); return }
        #expect(root["title"] == .string("optiCLOUD Sensor – iPhone Anna"))
        #expect(aliases.count == 1)
        #expect(filled.jsonText.contains(deviceId))
        #expect(!DashboardTemplate.widgetTypes(in: filled).isEmpty)
    }

    @Test func missingDefaultsAreAnError() throws {
        let filled = try DashboardTemplate.fill(Self.template, deviceId: "d", deviceName: "n")
        #expect(throws: DashboardTemplate.TemplateError.self) {
            try DashboardTemplate.complete(filled, defaults: [:])
        }
    }
}
