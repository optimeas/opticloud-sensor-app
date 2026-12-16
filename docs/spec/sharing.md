# Sharing live

**Status: planned.** Sharing needs a function of optiCLOUD that does not exist yet: a dashboard shared for a limited time. It was requested from the optiCLOUD developers on 2026-12-16. The app does not offer sharing until optiCLOUD has it. The interfaces below are a proposal; they are settled with the optiCLOUD developers and then written here.

A user shares the live values of the phone for a limited time with people who have no account in optiCLOUD. For example, on the way to a customer, the customer sees where the user is, how fast they travel, and when they arrive, on the dashboard of the device, updated every second. Sharing shows people outside optiCLOUD what optiCLOUD can do, so it serves the users and the marketing of optiCLOUD alike.

## What optiCLOUD needs to offer

A **timed share** of a single dashboard, separate from making dashboards and devices public:

- A user who may change the dashboard creates a share of it with an end. optiCLOUD returns a link of its own for this share. The link does not open anything else of the tenant.
- People with the link see this dashboard with the live values of the devices it shows, and nothing else: no other dashboards or devices, no attributes the dashboard does not show, no functions beyond viewing.
- optiCLOUD ends the share at its end by itself, without the app. The owner can end it earlier or move its end.
- When a share ends, open views of it stop receiving values at once, and the link no longer opens the dashboard.
- Making a dashboard or a device public is not needed and not changed by a share.
- Tenants created by "Try optiCLOUD" can use it, within limits of their own.

Proposed interface, to be settled:

| Purpose | Request | Answer |
| --- | --- | --- |
| Create | `POST` with the dashboard and the end | Identifier, link, end |
| Move the end | `PUT` with the identifier and the new end | The share |
| End | `DELETE` with the identifier | — |
| List | `GET` for a dashboard | The running shares |

## What the app does

- **Duration.** A setting, for all shares: 30 minutes, 1 hour (default), 2, 3, 5, or 12 hours.
- **Sharing.** While the phone transmits, a signed-in user shares the default dashboard of the device (see [favorites.md](favorites.md#default-dashboard)). The app creates a share that ends after the duration and offers its link in the share sheet of the system, with a short text that names the device and the end and says that the link shows the live values, including the location. One link can be sent to any number of people.
- **Sharing again** while a share runs gives the same link and moves its end to now plus the duration.
- **Running share.** The tab Live shows it: the end, a button to share the link again, and a button to end it.
- **Ending early.** The app ends a running share when the user ends it, when the phone stops transmitting (also by a command), and when the user signs out or picks another device. When the app ends without being able to do this, optiCLOUD still ends the share at its end, and no new values arrive while the phone does not transmit; at its next start the app ends a share it left running.

## Open points

1. **The function in optiCLOUD**, as described above, requested from the optiCLOUD developers on 2026-12-16.
2. **Permissions.** Who may share: tenant administrators, and tenant users with the right to change the dashboard.
3. **Default dashboard required.** Without a default dashboard the app does not offer sharing; decide whether it offers to pick one.
