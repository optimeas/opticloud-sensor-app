---
title: What's New
description: What is new, improved, and fixed in the versions of the optiCLOUD Sensor app.
sidebar_label: What's New
sidebar_position: 12
image: "/img/om_social_card.png"
keywords:
  - what's new
  - versions
  - changelog
  - welcome
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH and optiMEAS Switzerland GmbH
---

# What's New

This page lists every version of the app for iOS, newest first.

## Welcome and what's new in the app

- At its first start, the app greets you with a **welcome screen**. It shows in a few points what the app can do. **Get Started** takes you on to the sign-in.
- After an update, the app shows **What’s New in optiCLOUD Sensor** once, with the most important changes of the version. If you skipped versions, it shows those of each version since the last one you saw. **Continue** closes the screen. New builds of the same version do not show it again.
- You find both screens at any time under **Settings** → **About optiCLOUD Sensor**: **Welcome** and **Version History**. In the version history, each change is marked as new (✦), improved (↑), or fixed (wrench).

## Version 1.2.0

December 20, 2026

- **New:** Under Settings → Account you can delete your account. If you created it with Try optiCLOUD, your tenant with its devices and data is deleted as well.
- **Improved:** When you pick another device, the settings that optiCLOUD managed for the previous device go back to their defaults. Your own settings stay.
- **Fixed:** With a rough position, for example indoors, the app could send a speed that was far off. It now sends speed and course only when the position is accurate to 20 m or better.
- **Fixed:** A phone facing north could send the direction yaw as 360°. It now sends 0°.
- **Fixed:** The section In optiCLOUD of the tab Favorites stayed empty. It now shows the favorites of your role in the tenant.

## Version 1.1.0

December 15, 2026

- **New:** When you create a device, the app also creates a dashboard for it in optiCLOUD and makes it the default dashboard. A switch in the form turns this off.
- **New:** In the tab Favorites you can choose any dashboard of the project as the default dashboard, also when optiCLOUD keeps it with the device.
- **Improved:** The default dashboard of a device shows in the tab Favorites right after you pick the device, before the phone sends.
- **Fixed:** Taking over a device that is bound to another phone failed with HTTP 400. It works now.

## Version 1.0.0

December 13, 2026

- **New:** The first version for public testing. The functions are the same as in version 0.9.0.

## Version 0.9.0

October 28, 2026

- **New:** While the app sends, a Live Activity on the Lock Screen and in the Dynamic Island shows the state, the device, and the waiting values, with a button to stop. See [Background and location](background.md).
- **New:** The control “Send to optiCLOUD” starts and stops sending from Control Center, the Lock Screen, or the Action button.
- **Improved:** After an update over several versions, What’s New shows the highlights of each of them.

## Version 0.8.0

October 27, 2026

- **New:** The tab Favorites shows the default dashboard, your favorites from the web application, and favorites of your own, and opens them signed in. See [Favorites](favorites.md).
- **New:** Quick note from the live view. The title is optional; without one, the note takes the first line of the text. See [Notes](notes.md).
- **New:** Siri and the Shortcuts app: “New optiCLOUD Note” saves a dictated note without opening the app.
- **New:** Notes wait without a network or sign-in and are sent later. The Diagnosis tab shows them.
- **New:** Welcome screen, this overview of what is new, and the version history.
- **Fixed:** The app no longer stops when the connection drops while data arrives, for example on a train.
- **Fixed:** The tenant stays shown after choosing a device.
- **Fixed:** The list of devices shows only the devices of the chosen project.

## Version 0.1.0 (build 74)

October 26, 2026

- **Improved:** Sending in the background goes on with the screen locked, with fresh positions.
- **New:** Test signal to check in optiCLOUD that every value has arrived.
- **Improved:** The diagnosis log is kept when the app restarts.
- **Fixed:** The log no longer shows the identifier of the installation.

## Version 0.1.0 (build 66)

October 26, 2026. The first version on TestFlight.

- **New:** Sign in to optiCLOUD and choose the device of this phone.
- **New:** Sensors for motion, environment, location, activity, the device, and sound.
- **New:** Sending in the background and an offline queue that delivers the values later.
- **New:** Commands and settings from optiCLOUD, and the data volume of the app.
- **New:** Diagnosis with log and test values, in five languages, with a user manual.

---

This documentation is licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Attribution: optiMEAS GmbH and optiMEAS Switzerland GmbH.
