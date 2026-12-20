# Changelog of optiCLOUD Sensor for iOS

Every version of the iOS app, newest first, in the format of [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). The app shows the same changes in its version history (`OptiCloudSensor/WhatsNew/ReleaseNotes.swift`), and the user manual on the page [What's New](../docs/manual/en/whats-new.md). A change to one goes into all three. The behavior of the screens is in [docs/spec/whats-new.md](../docs/spec/whats-new.md).

## 1.2.0 – 2026-12-20

### Added

- Under Settings → Account you can delete your account. If you created it with Try optiCLOUD, your tenant with its devices and data is deleted as well.

### Changed

- When you pick another device, the settings that optiCLOUD managed for the previous device go back to their defaults. Your own settings stay.

### Fixed

- With a rough position, for example indoors, the app could send a speed that was far off. It now sends speed and course only when the position is accurate to 20 m or better.
- A phone facing north could send the direction yaw as 360°. It now sends 0°.
- The section In optiCLOUD of the tab Favorites stayed empty. It now shows the favorites of your role in the tenant.

## 1.1.0 – 2026-12-15

### Added

- When you create a device, the app also creates a dashboard for it in optiCLOUD from a template and makes it the default dashboard. A switch in the form turns this off.
- In the tab Favorites you can choose any dashboard of the project as the default dashboard, also when optiCLOUD keeps it with the device in the shared attribute `dashboard`; the app then changes the attribute.

### Changed

- The default dashboard of a device shows in the tab Favorites right after you pick the device, before the phone sends.

### Fixed

- Taking over a device that is bound to another phone failed with HTTP 400. It works now.

## 1.0.0 – 2026-12-13

### Changed

- The first version for public testing. The functions are the same as in version 0.9.0.

## 0.9.0 – 2026-10-28

### Added

- Live Activity on the Lock Screen and in the Dynamic Island while the app sends: the state, the device, the time since sending started, and the waiting values, with a button to stop.
- Control "Send to optiCLOUD" for Control Center, the Lock Screen, and the Action button.

### Changed

- After an update over several versions, the screen "What's New" shows the highlights of each version since the last one seen, and of all versions when none was kept.

## 0.8.0 – 2026-10-27

### Added

- Tab Favorites: the default dashboard, the favorites from the web application, and favorites of your own, opened signed in.
- Quick note from the live view. The title is optional; without one, the note takes the first line of the text.
- App Shortcuts for Siri and the Shortcuts app: "New optiCLOUD Note" saves a dictated note without opening the app; "New optiCLOUD Note in the App" opens the form.
- A queue for notes: they wait without a network or sign-in and are sent later. The Diagnosis tab shows them.
- Welcome screen, the screen "What's New" after an update, and the version history.

### Fixed

- The app no longer stops when the connection drops while data arrives (MQTTNIO issue #274; fork `optimeas/mqtt-nio` until a release has the fix).
- The tenant stays shown after choosing a device.
- The list of devices shows only the devices of the chosen project.

## 0.1.0 (build 74) – 2026-10-26

### Added

- Test signal (group `test`) to check in optiCLOUD that every value has arrived.

### Changed

- Sending in the background goes on with the screen locked, with fresh positions (standard location updates instead of live updates).
- The diagnosis log is kept in a file and survives a restart of the app.

### Fixed

- The log no longer shows the installation identifier of the phone.

## 0.1.0 (build 66) – 2026-10-26

The first build on TestFlight.

### Added

- Sign-in to optiCLOUD, choice of tenant, project, and device, and binding of the device to the phone.
- Sensor groups motion, environment, location, activity, device, and sound.
- Sending over MQTT in the foreground and background, with an offline queue.
- Commands and managed settings through shared attributes, and the data volume of the app.
- Diagnosis with log, offline queue, and test values; the app in five languages; the user manual.
