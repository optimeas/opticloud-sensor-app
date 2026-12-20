---
title: optiCLOUD Sensor on Android
description: What is different in the optiCLOUD Sensor app on Android compared to iOS.
sidebar_label: Android
sidebar_position: 13
image: "/img/om_social_card.png"
keywords:
  - Android
  - background
  - notification
  - Quick Settings
  - permissions
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# optiCLOUD Sensor on Android

The app for Android has the same tabs and functions as the app for iOS and sends under the same keys. The other pages of this manual therefore apply to it as well, except for the points on this page. Where they mention Siri, Safari, or the Live Activity, what is written here applies on Android.

The app needs Android 12 or later. It is in development and not in the Play Store yet.

## Sending in the background

While the app is sending, Android shows a notification. With it, the app also sends with the screen off and while you use another app. This works without the group **Location** as well; the app does not need the access "Always".

The notification shows the device, how long the app has been sending, and how many samples are waiting. With **Stop** you end sending without opening the app. The first time you start sending, Android asks whether the app may show notifications. If you decline, the app sends anyway, but the notification is missing.

After a restart of the phone, open the app once so that it goes on sending.

## Tile in Quick Settings

The tile **optiCLOUD Sensor** starts and stops sending. Add it by editing Quick Settings. To start, it opens the app, because Android allows the start only from the open app.

## Permissions

Under **Settings → Transmission → Sensors**, the app shows only the sensors your phone has. When you select a sensor that needs a permission, Android asks for it. If a sensor says **Permission missing**, tap **Allow**. Until then its values are missing; the app goes on sending the others.

## Sensors

| Value | On Android |
|---|---|
| `light` | Ambient light, only on Android |
| `cellularSignal` | Signal strength of the mobile network, only on Android |
| `activityType` | Not available on Android |
| `steps` | Only from the first midnight across which the app measured the steps without a gap. After a restart of the phone, this begins again. |
| `altitude` | Only from Android 14 on |
| `speed`, `course` | Only when the position is accurate to 20 m or better |

The values of the groups motion, environment, activity, and sound also depend on the sensors built into the phone. On Android, too, the app measures the sound level only while it is open.

## Notes

In the tab **Live**, you write a note with the button **Note** at the bottom right and save it with **Save**. Touch and hold the app icon to see **New optiCLOUD Note**. You can also drag this shortcut to the home screen. It opens the app with the form. Writing a note with a voice assistant is not available on Android.

## Pages of optiCLOUD

With **Browser** you open the current page in the browser of the phone. You sign in there yourself. Pages of other websites open in the browser, too.

## Deleting the account

Under **Settings → Account** you find **Delete account**. If you created your account with **Try optiCLOUD**, you delete it there with your password, together with your tenant, its devices, and all its data. This cannot be undone. The app stops sending and removes the device and the notes not yet sent from the phone. If an administrator set up your account, ask the administrator of your tenant.

## Language

The app follows the language of the phone. From Android 13 on, you can choose a separate language in the system settings of the app.

## What is stored on the phone

The app stores the access token of the device, the session of your sign-in, and the identifier of the installation encrypted. The key is in the Keystore of Android.

---

This documentation is licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Attribution: optiMEAS GmbH and optiMEAS Switzerland GmbH.
