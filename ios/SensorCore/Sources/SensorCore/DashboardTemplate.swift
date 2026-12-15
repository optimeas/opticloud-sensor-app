import Foundation

/// Builds the dashboard of a new device from the template (see `docs/spec/onboarding.md`, Dashboard from the template).
public enum DashboardTemplate {
    /// The text in the template that stands for the identifier of the device.
    public static let devicePlaceholder = "${deviceId}"

    /// A widget type, whose defaults the app reads from the server.
    public struct WidgetType: Hashable, Sendable {
        public let bundleAlias: String
        public let typeAlias: String
        public let isSystem: Bool

        public init(bundleAlias: String, typeAlias: String, isSystem: Bool = true) {
            self.bundleAlias = bundleAlias
            self.typeAlias = typeAlias
            self.isSystem = isSystem
        }
    }

    public enum TemplateError: Error, Hashable, Sendable {
        /// The template is not a JSON object with a configuration.
        case invalidTemplate
        /// The defaults of a widget type are missing or not an object.
        case missingDefaults(WidgetType)
    }

    /// The title and name of the dashboard of a device.
    public static func title(deviceName: String) -> String {
        "optiCLOUD Sensor – \(deviceName)"
    }

    /// Fills in the device and sets title and name. The widgets are not yet completed with their defaults.
    public static func fill(_ template: Data, deviceId: String, deviceName: String) throws -> JSONValue {
        let text = String(decoding: template, as: UTF8.self).replacing(devicePlaceholder, with: deviceId)
        guard case .object(var dashboard)? = try? JSONDecoder().decode(JSONValue.self, from: Data(text.utf8)),
              case .object? = dashboard["configuration"]
        else { throw TemplateError.invalidTemplate }
        dashboard["title"] = .string(title(deviceName: deviceName))
        dashboard["name"] = .string(title(deviceName: deviceName))
        return .object(dashboard)
    }

    /// The widget types of a dashboard, each once.
    public static func widgetTypes(in dashboard: JSONValue) -> Set<WidgetType> {
        Set(widgets(of: dashboard).values.compactMap(widgetType(of:)))
    }

    /// Completes the configuration of every widget with the defaults of its widget type.
    ///
    /// `defaults` holds the `defaultConfig` of each widget type, as an object or as a text holding one in JSON.
    public static func complete(_ dashboard: JSONValue, defaults: [WidgetType: JSONValue]) throws -> JSONValue {
        guard case .object(var root) = dashboard, case .object(var configuration)? = root["configuration"] else {
            throw TemplateError.invalidTemplate
        }
        var widgets = widgets(of: dashboard)
        for (id, widget) in widgets {
            guard case .object(var members) = widget, let type = widgetType(of: widget) else { continue }
            guard let defaultConfig = defaults[type].flatMap(object(from:)) else {
                throw TemplateError.missingDefaults(type)
            }
            guard case .object(let own) = members["config"] ?? .object([:]) else { continue }
            members["config"] = .object(merge(defaultConfig, own))
            widgets[id] = .object(members)
        }
        configuration["widgets"] = .object(widgets)
        root["configuration"] = .object(configuration)
        return .object(root)
    }

    /// The configuration of a widget from the defaults of its type and the configuration in the template.
    /// Members of `own` replace those of `defaults`; only `settings` is merged one level deep.
    public static func merge(_ defaults: [String: JSONValue], _ own: [String: JSONValue]) -> [String: JSONValue] {
        var result = defaults
        for (key, value) in own {
            if key == "settings", case .object(let ownSettings) = value {
                var settings: [String: JSONValue] = [:]
                if case .object(let defaultSettings)? = defaults["settings"] { settings = defaultSettings }
                settings.merge(ownSettings) { _, new in new }
                result[key] = .object(settings)
            } else {
                result[key] = value
            }
        }
        return result
    }

    // MARK: Internals

    private static func widgets(of dashboard: JSONValue) -> [String: JSONValue] {
        guard case .object(let root) = dashboard, case .object(let configuration)? = root["configuration"],
              case .object(let widgets)? = configuration["widgets"]
        else { return [:] }
        return widgets
    }

    private static func widgetType(of widget: JSONValue) -> WidgetType? {
        guard case .object(let members) = widget,
              case .string(let bundleAlias)? = members["bundleAlias"],
              case .string(let typeAlias)? = members["typeAlias"]
        else { return nil }
        var isSystem = true
        if case .bool(let value)? = members["isSystemType"] { isSystem = value }
        return WidgetType(bundleAlias: bundleAlias, typeAlias: typeAlias, isSystem: isSystem)
    }

    /// An object, or the object held as JSON in a text.
    static func object(from value: JSONValue) -> [String: JSONValue]? {
        switch value {
        case .object(let object):
            return object
        case .string(let text):
            guard case .object(let object)? = try? JSONDecoder().decode(JSONValue.self, from: Data(text.utf8)) else {
                return nil
            }
            return object
        default:
            return nil
        }
    }
}
