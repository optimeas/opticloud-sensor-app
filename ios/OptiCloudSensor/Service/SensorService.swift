import DeviceLink
import Foundation
import Observation
import SensorCore
import UIKit

/// The service layer: samples the selected sensors, puts the samples into the offline queue, and keeps the
/// connection that delivers them. It does not depend on the user interface.
@Observable
final class SensorService {
    private let app: AppModel
    private let defaults: UserDefaults
    private let sampler = DeviceSampler()
    /// The location sensor. It also keeps the app running in the background while it is in use.
    let location = LocationSampler()
    private let motion = MotionSampler()
    private let environment = EnvironmentSampler()
    private let activity = ActivitySampler()
    private let sound = SoundSampler()
    /// The app's own data volume.
    let dataVolume: DataVolumeCounter
    @ObservationIgnored private var isInForeground = UIApplication.shared.applicationState != .background
    private let queue: TelemetryQueue
    @ObservationIgnored private var link: DeviceLink!
    /// Calls to the connection, kept in order.
    @ObservationIgnored private var linkCalls: Task<Void, Never>?
    @ObservationIgnored private var ticks: Task<Void, Never>?
    /// The time of the previous tick, to see a pause of the app.
    @ObservationIgnored private var previousTick: Date?
    /// The number of the tick since transmission was switched on, for `testCounter`.
    @ObservationIgnored private var tickCount = 0
    @ObservationIgnored private var filter = SendFilter()

    private(set) var settings: TransmissionSettings {
        didSet { settings.save(to: defaults) }
    }
    private(set) var connectionState: ConnectionState = .disconnected
    private(set) var queueStatus: TelemetryQueue.Status?
    @ObservationIgnored private var queueStatusRefresh: Task<Void, Never>?
    /// The values of the last tick, rounded as they are sent, and the last kind of activity, for the live view.
    private(set) var liveValues: [String: TelemetryValue] = [:]
    private(set) var lastTick: Date?
    /// Since when transmission is on, and how many samples went into the queue since then.
    private(set) var transmittingSince: Date?
    private(set) var samplesSinceStart = 0
    /// The log of the test area.
    let log = TestLog()

    /// The MQTT client identifier, created once and kept.
    private let clientId: String

    init(app: AppModel, dataVolume: DataVolumeCounter = DataVolumeCounter(), defaults: UserDefaults = .standard) {
        self.app = app
        self.dataVolume = dataVolume
        self.defaults = defaults
        settings = TransmissionSettings.load(from: defaults)
        if let id = defaults.string(forKey: "mqttClientId") {
            clientId = id
        } else {
            clientId = UUID().uuidString.lowercased()
            defaults.set(clientId, forKey: "mqttClientId")
        }
        do {
            let folder = try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
            queue = try TelemetryQueue(url: folder.appending(path: "telemetry.sqlite"))
        } catch {
            fatalError("The offline queue cannot be opened: \(error)")
        }
        link = DeviceLink(queue: queue, handlers: handlers())
        app.deviceChanged = { [weak self] device, isOtherDevice in self?.deviceChanged(device, isOtherDevice: isOtherDevice) }

        // A start by iOS in the background happens when the app was ended while it sent in the background.
        let started = UIApplication.shared.applicationState == .background
            ? String(localized: "Started by iOS in the background") : nil
        log.add(.app, String(localized: "App started"), detail: started)
        if settings.connected { connect() }
        if settings.transmitting { startTicks() }
        activity.activityChanged = { [weak self] type, date in self?.activityChanged(type, at: date) }
        location.logged = { [weak self] kind, title, detail in self?.log.add(kind, title, detail: detail) }
        observeForeground()
        updateSensorUse()
        refreshQueueStatus()
    }

    // MARK: Controls

    var canConnect: Bool { app.device != nil && Keychain.string(for: .deviceToken) != nil }

    func connect() {
        guard let endpoint else { return }
        settings.connected = true
        callLink { await $0.start(endpoint) }
    }

    func disconnect() {
        settings.connected = false
        callLink { await $0.stop() }
    }

    func setTransmitting(_ on: Bool) {
        guard on != settings.transmitting else { return }
        settings.transmitting = on
        if on { startTicks() } else { stopTicks() }
        updateSensorUse()
        publishClientAttributes()
    }

    func setSendRate(_ seconds: Int) {
        guard TransmissionSettings.sendRates.contains(seconds), seconds != settings.sendRate else { return }
        settings.sendRate = seconds
        publishClientAttributes()
    }

    func setSendMode(_ mode: SendMode) {
        settings.sendMode = mode
        filter.mode = mode
    }

    enum DefaultDashboardError: LocalizedError {
        case notSignedIn, managed

        var errorDescription: String? {
            switch self {
            case .notSignedIn: String(localized: "Sign in to optiCLOUD to change the default dashboard of this device.")
            case .managed: String(localized: "The default dashboard is kept in optiCLOUD. Remove it there.")
            }
        }
    }

    /// Sets or removes the default dashboard (see `docs/spec/favorites.md`, Default dashboard). Without the shared
    /// attribute `dashboard` the phone keeps it. With the attribute the app changes it in optiCLOUD, which needs a
    /// signed-in user, and applies the value once optiCLOUD has accepted it; it cannot be removed on the phone then.
    func setDefaultDashboard(_ id: String?) async throws {
        guard settings.managed.contains("dashboard") else {
            settings.dashboard = id
            return
        }
        guard let id else { throw DefaultDashboardError.managed }
        guard id != settings.dashboard else { return }
        guard let client = app.client, let device = app.device, await client.isSignedIn else {
            throw DefaultDashboardError.notSignedIn
        }
        try await client.setSharedAttributes(deviceId: device.id, ["dashboard": .string(id)])
        guard app.device?.id == device.id else { return }
        settings.dashboard = id
        log.add(.sharedAttribute, String(localized: "Default dashboard changed in optiCLOUD"), detail: id)
    }

    /// Whether the user can change the default dashboard now: always while the phone keeps it, and with a signed-in
    /// user while optiCLOUD keeps it.
    var canChangeDefaultDashboard: Bool {
        !settings.managed.contains("dashboard") || (app.isSignedIn && app.device != nil)
    }

    /// The item keys this phone offers.
    let offered: Set<String> = DeviceSampler.offered
        .union(["dataVolume"])
        .union(LocationSampler.offered)
        .union(MotionSampler.offered)
        .union(EnvironmentSampler.offered)
        .union(ActivitySampler.offered)
        .union(SoundSampler.offered)
        .union(["testCounter", "testSine"])

    /// Changes the selection on the phone. Not possible while optiCLOUD manages it.
    func setSelection(_ selection: Selection) {
        guard !settings.managed.contains("sensors") else { return }
        let text = selection.reported(offered: offered)
        guard text != settings.sensors else { return }
        settings.sensors = text
        selectionChanged()
    }

    // MARK: Test area

    /// Puts a single telemetry value into the offline queue. It is sent as it is, without rounding.
    func sendTestTelemetry(key: String, value: TelemetryValue) async {
        do {
            try await queue.append(Sample(ts: Self.now(), values: [key: value]))
            log.add(.sent, String(localized: "Telemetry \(key)"), detail: value.text)
        } catch {
            log.add(.problem, String(localized: "Telemetry \(key) not queued"), detail: error.localizedDescription)
        }
        refreshQueueStatus()
    }

    /// Publishes a single client attribute. Needs a connection.
    func sendTestAttribute(key: String, value: TelemetryValue) async {
        do {
            try await link.publishClientAttributes([key: value])
            log.add(.sent, String(localized: "Client attribute \(key)"), detail: value.text)
        } catch {
            log.add(.problem, String(localized: "Client attribute \(key) not sent"), detail: String(localized: "Not connected."))
        }
    }

    func resetDiscardedCount() {
        Task {
            try? await queue.resetDiscarded()
            refreshQueueStatus()
        }
    }

    // MARK: Sampling

    private func startTicks() {
        ticks?.cancel()
        filter = SendFilter(mode: settings.sendMode)
        transmittingSince = Date()
        samplesSinceStart = 0
        tickCount = 0
        ticks = Task { [weak self] in
            let clock = ContinuousClock()
            var next = clock.now
            while !Task.isCancelled, let self {
                await self.tick()
                next += .seconds(self.settings.sendRate)
                // After a pause, for example in the background, the ticks start again from now.
                if next < clock.now { next = clock.now + .seconds(self.settings.sendRate) }
                try? await Task.sleep(until: next, clock: clock)
            }
        }
    }

    /// A sensor runs while transmission is on and one of its items is selected; its permission is asked for then.
    /// The microphone runs only in the foreground (see `docs/spec/sensors.md`, `sound`).
    private func updateSensorUse() {
        func wanted(_ items: Set<String>) -> Bool {
            settings.transmitting && !settings.selection.items(offered: items).isEmpty
        }
        if wanted(LocationSampler.offered) { location.start() } else { location.stop() }
        if wanted(MotionSampler.offered) { motion.start() } else { motion.stop() }
        if wanted(EnvironmentSampler.offered) { environment.start() } else { environment.stop() }
        if wanted(ActivitySampler.offered) { activity.start() } else { activity.stop() }
        if wanted(SoundSampler.offered) && isInForeground {
            Task { await sound.start() }
        } else {
            sound.stop()
        }
    }

    private func observeForeground() {
        let center = NotificationCenter.default
        Task { [weak self] in
            for await _ in center.notifications(named: UIApplication.didEnterBackgroundNotification) {
                self?.log.add(.app, String(localized: "In the background"))
                self?.isInForeground = false
                self?.updateSensorUse()
                self?.dataVolume.save()
            }
        }
        Task { [weak self] in
            for await _ in center.notifications(named: UIApplication.willEnterForegroundNotification) {
                self?.log.add(.app, String(localized: "In the foreground"))
                self?.isInForeground = true
                self?.updateSensorUse()
            }
        }
    }

    private func selectionChanged() {
        filter.selectionDidChange()
        updateSensorUse()
        publishClientAttributes()
    }

    /// An event value: sent when it arrives, with the time of the measurement (see `docs/spec/sensors.md`, Sampling).
    private func activityChanged(_ type: String, at date: Date) {
        guard settings.transmitting,
              settings.selection.items(offered: offered).contains(where: { $0.key == "activityType" })
        else { return }
        let ts = Int64((date.timeIntervalSince1970 * 1000).rounded())
        liveValues["activityType"] = .string(type)
        Task {
            try? await queue.append(Sample(ts: ts, values: ["activityType": .string(type)]))
            refreshQueueStatus()
        }
    }

    private func stopTicks() {
        ticks?.cancel()
        ticks = nil
        transmittingSince = nil
        liveValues = [:]
        lastTick = nil
        previousTick = nil
    }

    /// A value older than this is not available (see `docs/spec/sensors.md`, Age of values).
    private var maxAge: TimeInterval { max(10, 2 * Double(settings.sendRate)) }

    private func tick() async {
        let now = Date()
        if let previousTick, now.timeIntervalSince(previousTick) > maxAge {
            let seconds = Int(now.timeIntervalSince(previousTick).rounded())
            log.add(.app, String(localized: "Paused"), detail: String(localized: "No tick for \(seconds) s, since \(previousTick.formatted(date: .omitted, time: .standard))."))
        }
        previousTick = now
        tickCount += 1
        // The time stamp of the sample is the time of the tick; `testSine` is computed from it.
        let ts = Self.milliseconds(now)
        let measured = measureSelected(at: now, ts: ts, tick: tickCount)
        var live = measured.filter { $0.value.isSendable }.reduce(into: [String: TelemetryValue]()) { result, entry in
            result[entry.key] = SendFilter.round(entry.value, key: entry.key)
        }
        live["activityType"] = liveValues["activityType"]
        liveValues = live
        lastTick = Date()
        guard let sample = filter.sample(at: ts, measured: measured) else { return }
        try? await queue.append(sample)
        samplesSinceStart += 1
        refreshQueueStatus()
    }

    /// One sample of all selected values, rounded, for the command `sendNow`.
    private func sendNow() async {
        let now = Date()
        let ts = Self.milliseconds(now)
        // Not a tick, so without `testCounter`.
        let values = measureSelected(at: now, ts: ts, tick: nil).filter { $0.value.isSendable }.reduce(into: [:]) { result, entry in
            result[entry.key] = SendFilter.round(entry.value, key: entry.key)
        }
        guard !values.isEmpty else { return }
        try? await queue.append(Sample(ts: ts, values: values))
        refreshQueueStatus()
    }

    private func measureSelected(at now: Date, ts: Int64, tick: Int?) -> [String: TelemetryValue] {
        let keys = Set(settings.selection.items(offered: offered).flatMap(\.sentKeys))
        var values = sampler.measure().merging(dataVolume.telemetry()) { $1 }
        let measurements = [
            location.measure(now: now, maxAge: maxAge),
            motion.measure(now: now, maxAge: maxAge),
            environment.measure(now: now, maxAge: maxAge),
            activity.measure(now: now, maxAge: maxAge),
            sound.measure(),
            TestSignal.values(at: ts, counter: tick),
        ]
        for measured in measurements {
            values.merge(measured) { $1 }
        }
        return values.filter { keys.contains($0.key) }
    }

    private static func now() -> Int64 {
        milliseconds(Date())
    }

    private static func milliseconds(_ date: Date) -> Int64 {
        Int64((date.timeIntervalSince1970 * 1000).rounded())
    }

    // MARK: Device

    private var endpoint: DeviceEndpoint? {
        guard app.device != nil, let token = Keychain.string(for: .deviceToken) else { return nil }
        return DeviceEndpoint(
            host: app.address.host,
            port: ServerAddress.mqttPort,
            accessToken: token,
            clientId: clientId,
            installationId: app.installationId
        )
    }

    /// A device was picked, or the device was forgotten. The samples in the queue belong to the old device.
    private func deviceChanged(_ device: SelectedDevice?, isOtherDevice: Bool) {
        callLink { await $0.stop() }
        if isOtherDevice {
            forgetManagedSettings()
            Task {
                try? await queue.removeAll()
                refreshQueueStatus()
            }
        }
        if device == nil {
            setTransmitting(false)
            settings.connected = false
        } else if settings.connected {
            connect()
        }
        if let device { readSharedAttributes(of: device) }
    }

    /// Forgets the settings optiCLOUD managed for the device before: they go back to their defaults and are no longer
    /// locked. The settings of the user stay (see `docs/spec/configuration.md`, Signing out and changing the device).
    private func forgetManagedSettings() {
        guard !settings.managed.isEmpty else { return }
        let defaults = TransmissionSettings()
        let before = settings
        if settings.managed.contains("sendRate") { settings.sendRate = defaults.sendRate }
        if settings.managed.contains("sensors") { settings.sensors = defaults.sensors }
        if settings.managed.contains("dashboard") { settings.dashboard = defaults.dashboard }
        settings.managed = []
        log.add(.sharedAttribute, String(localized: "Settings managed by optiCLOUD forgotten"), detail: before.managed.sorted().joined(separator: ", "))
        if settings.sensors != before.sensors { selectionChanged() }
    }

    /// Reads the shared attributes of a newly picked device through REST, so that a default dashboard set in optiCLOUD
    /// shows before the phone connects (see `docs/spec/onboarding.md`, Dashboard from the template).
    private func readSharedAttributes(of device: SelectedDevice) {
        guard let client = app.client else { return }
        Task { @MainActor in
            guard let entries = try? await client.sharedAttributes(deviceId: device.id),
                  app.device?.id == device.id
            else { return }
            let attributes = Dictionary(entries.map { ($0.key, $0.value) }) { _, last in last }
                .filter { ["sendRate", "sensors", "dashboard"].contains($0.key) }
            if !attributes.isEmpty { apply(attributes, complete: false) }
        }
    }

    private func callLink(_ call: @escaping (DeviceLink) async -> Void) {
        let previous = linkCalls
        let link = link!
        linkCalls = Task {
            await previous?.value
            await call(link)
        }
    }

    // MARK: Connection

    private func handlers() -> DeviceLinkHandlers {
        DeviceLinkHandlers(
            stateChanged: { [weak self] state in
                Task { @MainActor in self?.connectionStateChanged(state) }
            },
            clientAttributes: { [weak self] in
                await self?.clientAttributes() ?? [:]
            },
            bind: { [weak self] in
                await self?.bind() ?? false
            },
            sharedAttributes: { [weak self] attributes, complete in
                Task { @MainActor in self?.apply(attributes, complete: complete) }
            },
            command: { [weak self] command in
                await self?.carryOut(command) ?? ["error": .string("unknown method")]
            },
            queueChanged: { [weak self] in
                Task { @MainActor in self?.refreshQueueStatus() }
            },
            transferred: { [dataVolume] direction, bytes in
                dataVolume.record(direction, bytes)
            }
        )
    }

    private func connectionStateChanged(_ state: ConnectionState) {
        connectionState = state
        switch state {
        case .connected: log.add(.connection, String(localized: "Connected"))
        case .disconnected: log.add(.connection, String(localized: "Disconnected"))
        case .waiting(let problem, _): log.add(.connection, String(localized: "Waiting"), detail: problem.rawValue)
        case .refused(let problem): log.add(.connection, String(localized: "Refused"), detail: problem.rawValue)
        case .connecting: break
        }
        if case .refused(.boundToAnotherPhone) = state {
            setTransmitting(false)
        }
    }

    /// Reads the queue half a second after a change and takes the changes of that half second together. A sample
    /// is delivered a few milliseconds after it was queued; showing it in between made the numbers flicker.
    private func refreshQueueStatus() {
        guard queueStatusRefresh == nil else { return }
        queueStatusRefresh = Task {
            try? await Task.sleep(for: .milliseconds(500))
            let status = try? await queue.status()
            if status != queueStatus { queueStatus = status }
            queueStatusRefresh = nil
        }
    }

    private func publishClientAttributes() {
        callLink { await $0.publishClientAttributes() }
    }

    /// The client attributes of `docs/spec/messages.md`, Client attributes.
    private func clientAttributes() -> [String: TelemetryValue] {
        let info = Bundle.main.infoDictionary
        return [
            "appVersion": .string(info?["CFBundleShortVersionString"] as? String ?? ""),
            "os": "iOS",
            "osVersion": .string(UIDevice.current.systemVersion),
            "model": .string(DeviceModel.current),
            "sensorsAvailable": .string(Catalog.items.map(\.key).filter(offered.contains).joined(separator: ",")),
            "sensors": .string(settings.selection.reported(offered: offered)),
            "sendRate": .number(Double(settings.sendRate)),
            "transmitting": .bool(settings.transmitting),
        ]
    }

    /// Binds the device to this phone when the binding is missing. Needs a signed-in user.
    private func bind() async -> Bool {
        guard let client = app.client, let device = app.device, await client.isSignedIn else { return false }
        do {
            try await client.setSharedAttributes(deviceId: device.id, [DeviceMessages.bindingKey: .string(app.installationId)])
            return true
        } catch {
            return false
        }
    }

    // MARK: Shared attributes and commands

    /// Applies the settings optiCLOUD manages (see `docs/spec/messages.md`, Changes of shared attributes).
    /// A value the app cannot use is ignored.
    private func apply(_ attributes: [String: JSONValue], complete: Bool) {
        log.add(
            .sharedAttribute,
            complete ? String(localized: "Shared attributes after connect") : String(localized: "Shared attributes changed"),
            detail: JSONValue.object(loggable(attributes)).jsonText
        )
        let before = settings
        for key in ["sendRate", "sensors", "dashboard"] {
            switch (key, attributes[key]) {
            case (_, nil):
                if complete { settings.managed.remove(key) }
            case (_, .null?):
                settings.managed.remove(key)
            case ("sendRate", .number(let value)?) where value == value.rounded() && TransmissionSettings.sendRates.contains(Int(value)):
                settings.sendRate = Int(value)
                settings.managed.insert(key)
            case ("sensors", .string(let value)?) where Selection(parsing: value) != nil:
                settings.sensors = value
                settings.managed.insert(key)
            case ("dashboard", .string(let value)?):
                settings.dashboard = value
                settings.managed.insert(key)
            default:
                log.add(.problem, String(localized: "Ignored \(key)"), detail: String(localized: "The value \(attributes[key]?.jsonText ?? "") cannot be used."))
            }
        }
        if settings.sensors != before.sensors {
            selectionChanged()
        } else if settings.sendRate != before.sendRate {
            publishClientAttributes()
        }
    }

    /// The installation identifier is a secret and does not go into the log; the log says only whose it is.
    private func loggable(_ attributes: [String: JSONValue]) -> [String: JSONValue] {
        guard case .string(let binding)? = attributes[DeviceMessages.bindingKey] else { return attributes }
        var result = attributes
        result[DeviceMessages.bindingKey] = .string(
            binding == app.installationId ? String(localized: "this phone") : String(localized: "another phone")
        )
        return result
    }

    /// Carries out a command and shows it with its answer in the test area.
    private func carryOut(_ command: DeviceMessages.Command) async -> [String: JSONValue] {
        let answer = await answer(command)
        log.add(
            .command,
            String(localized: "Command \(command.method)"),
            detail: String(localized: "Params: \(command.params?.jsonText ?? "none")\nAnswer: \(JSONValue.object(answer).jsonText)")
        )
        return answer
    }

    /// The effect and the answer of a command (see `docs/spec/messages.md`, Commands).
    private func answer(_ command: DeviceMessages.Command) async -> [String: JSONValue] {
        switch command.method {
        case "ping":
            return ["pong": .bool(true)]
        case "getState":
            return [
                "transmitting": .bool(settings.transmitting),
                "sendRate": .number(Double(settings.sendRate)),
                "sensors": .string(settings.selection.reported(offered: offered)),
            ]
        case "startTransmission", "stopTransmission":
            let on = command.method == "startTransmission"
            setTransmitting(on)
            return ["transmitting": .bool(on)]
        case "setSendRate":
            guard case .object(let params)? = command.params, case .number(let seconds)? = params["seconds"],
                  seconds == seconds.rounded(), TransmissionSettings.sendRates.contains(Int(seconds))
            else { return ["error": .string("invalid params")] }
            guard !settings.managed.contains("sendRate") else { return ["error": .string("managed setting")] }
            setSendRate(Int(seconds))
            return ["sendRate": .number(seconds)]
        case "sendNow":
            await sendNow()
            return ["sent": .bool(true)]
        default:
            return ["error": .string("unknown method")]
        }
    }
}
