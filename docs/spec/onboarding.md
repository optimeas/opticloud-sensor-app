# Onboarding

**Status: draft.** The iOS app implements the dashboard from the template when a device is created in the device selection, and "Try optiCLOUD" with the automatic setup in development builds only (see [Availability](#availability)). The Android app implements the same; its "Try optiCLOUD" with the automatic setup passed in the emulator against a simulated server on 2026-12-19 and is not yet tested against an optiCLOUD server. With the dashboard from the template it created a device with its dashboard on an optiCLOUD server on 2026-12-19, the dashboard was the default dashboard in Favorites at once, and it showed the values of the phone. The interfaces were read from the optiCLOUD source on 2026-12-15. Creating a dashboard from the template and the registration were tested against optiCLOUD servers on 2026-12-15: a new address got status 200 and an inactive user, an existing one status 400 with the message "User with specified email already exists!" and `errorCode` 31. On 2026-12-16 the whole path was tested in the simulator against an optiCLOUD server, with a Gmail address and a fresh installation of the app: the registration got status 200 and the server logged the activation e-mail as sent, but it never reached the mailbox (see open point 7), so the account was activated by a system administrator. After the sign-in the app created the device, bound it, created the dashboard and set its attribute `dashboard`; the dashboard was first in Favorites and opened, and the values the app sent were stored.

A new user should see values of their own phone in optiCLOUD within a few minutes. There are two kinds of new users:

- **Customers** already have a tenant and an account. They sign in as described in [sign-in.md](sign-in.md).
- **Newcomers** want to try the app and get to know optiCLOUD. They have neither a tenant nor an account. The app lets them create both ("Try optiCLOUD") and sets up a device and a dashboard for them.

Both get a dashboard for a new device of the app, made from a template (see [Dashboard from the template](#dashboard-from-the-template)).

## Start

The form of the sign-in (see [sign-in.md](sign-in.md)) offers a second way below the button to sign in: "Try optiCLOUD", which leads to [Creating an account](#creating-an-account). It uses the server address of the form and is offered only where it is switched on (see [Availability](#availability)).

## Creating an account

The user enters:

| Field | Required | Rule |
| --- | --- | --- |
| E-mail address | yes | A valid address; it becomes the user name |
| First name | yes | Not empty after trimming white space |
| Last name | yes | Not empty after trimming white space |
| Consent | yes | The user accepts the privacy policy of optiMEAS, shown as a link; later also the terms of use (see [Open points](#open-points)) |

The app sends:

```
POST /api/noauth/registration
{ "email": "anna@example.com", "firstName": "Anna", "lastName": "Muster" }
```

The request needs no sign-in. The e-mail address is sent in lower case; all three are sent without leading and trailing white space.

The server then:

1. creates a tenant, named after the e-mail address,
2. creates the user in it with the role of tenant administrator,
3. sends the user an e-mail with a link to activate the account. On the page of the link the user sets the password.

Each e-mail address can have only one account: if a user with this address exists, the server refuses the request.

| Answer | What the app does |
| --- | --- |
| 200 | Shows [Waiting for activation](#waiting-for-activation) |
| 400 with a message that contains "exist" | Says that an account with this address exists and that the user signs in with it |
| 400 otherwise | Says that the server did not accept the address |
| No network, 5xx | Says that optiCLOUD cannot be reached; the form keeps its content |

### Waiting for activation

The app says that it has sent an e-mail to the address, that the user sets the password there, and that they then come back to the app. It offers:

- **Sign in**: the sign-in with the e-mail address filled in.
- **Wrong address**: back to the form, with the input kept.

The app keeps the e-mail address and the first name until the first sign-in, so that the sign-in can be filled in and the device can be named after it also after a restart of the app.

The activation happens in the web application. The app does not receive the password or a session from it.

## Automatic setup

After the first sign-in of an account that the app created, and only then, the app sets the tenant up:

1. It picks the tenant and the project as in [sign-in.md](sign-in.md). A new tenant has one of each, so the user is not asked.
2. If the project has no device of the app, it creates one (see [sign-in.md](sign-in.md#creating-a-device)). The name is the name of the phone the app proposes there, followed by the first name, for example "iPhone Anna". If the server refuses the name as invalid, the app tries it with " 2" to " 5" appended.
3. It binds the device to the phone and reads its access token, as when the user picks a device.
4. It creates a dashboard for the device from the template. If that fails, the setup goes on without it.
5. It closes the sign-in and shows the live view, where the user starts sending.

The app forgets the kept e-mail address and first name when the setup starts, so that it is tried only once. If the project already has a device of the app, or a step fails, the app shows the device selection, with the error if there was one, as after a normal sign-in.

## Dashboard from the template

When the app creates a device, it can create a dashboard for it:

- In the automatic setup it always does.
- In the device selection, the form for a new device has a switch "Create dashboard". It is on by default.

The app creates the dashboard like this:

1. It takes the template [`templates/dashboard.json`](templates/dashboard.json), which the app carries.
2. It replaces every occurrence of the text `${deviceId}` with the identifier of the new device.
3. It sets `title` and `name` to "optiCLOUD Sensor – " followed by the name of the device.
4. It completes the configuration of every widget with the defaults of its widget type, see [Defaults of the widgets](#defaults-of-the-widgets).
5. It creates the dashboard with `POST /api/dashboard`. The server puts it into the project of the session and answers with the dashboard; its identifier is `id.id`.
6. It sets the shared attribute `dashboard` of the device to the identifier of the new dashboard, with `POST` or `PUT` as described in [sign-in.md](sign-in.md#binding-to-the-phone). The app then shows it as the default dashboard in the tab Favorites (see [favorites.md](favorites.md)).

After a device is picked or created, the app reads its shared attributes once with `GET /api/plugins/telemetry/DEVICE/<device id>/values/attributes/SHARED_SCOPE` and applies `sendRate`, `sensors`, and `dashboard` as if they came over the connection. So the default dashboard shows before the phone connects for the first time.

If one of the steps 4 to 6 fails, the device stays and is used; the app says that the dashboard could not be created. A dashboard that was created in step 5 stays as well. The test vectors are in [`dashboard-template.json`](vectors/dashboard-template.json).

### Defaults of the widgets

The template holds of each widget only what differs from the defaults of its widget type. The defaults belong to optiCLOUD and are not copied into this repository; the app reads them from the server:

```
GET /api/widgetDescriptor?isSystem=true&bundleAlias=<bundleAlias>&alias=<typeAlias>
```

`bundleAlias` and `typeAlias` are members of the widget. The answer has `descriptor.defaultConfig`, an object or a text holding an object in JSON. The app reads each widget type once per dashboard it creates.

The configuration of a widget is then built from the defaults `D` and the configuration `T` in the template:

- It starts as a copy of `D`.
- Every member of `T` except `settings` replaces the member of the same name.
- `settings` is `D.settings` with every member of `T.settings` replacing the member of the same name. Members only in `D.settings` stay.

Nothing deeper is merged: a member of `T` that is an object replaces the whole object of `D`.

### The template

The template is a dashboard of the optiCLOUD web application, exported and stored in this repository. It shows the values of one device of the app:

- **Overview:** map with the track of the last hour, gauges for battery, speed, and sound level, the vibration of the last 15 minutes, the network, charging, the activity, and the steps, with buttons to four detail views.
- **Motion, Location, Environment & Activity, Device:** the curves and values of these sensor groups.

All widgets get their data through one entity alias of the type "single entity", whose device identifier is `${deviceId}`. The template has no other identifiers of a tenant, a device, or a user.

The template is made from the dashboard "optiCLOUD Sensor – Demo" of the review tenant: it is exported, the identifier of the device is replaced, and every member of a widget configuration that equals the default of its widget type is removed. Built back as above, it gave the same 44 widgets, states, and time window on 2026-12-15. A change is made in the web application and exported again the same way. Every version of optiCLOUD must be checked with the template before the apps are used with that version.

## Availability

"Try optiCLOUD" creates accounts on a server of optiMEAS. It is offered only:

- for the official optiCLOUD server `https://dashboard.opticloud.io`, and
- in builds in which it is switched on.

It stays switched off in builds for TestFlight and the App Store until optiCLOUD offers what the store rules and the operation of free accounts need (see [Open points](#open-points)). Development builds offer it for every server, so that it can be tested against a test server.

Both apps implement "Try optiCLOUD" and the automatic setup in their debug builds only; the switch for release builds is off.

The dashboard from the template does not depend on this switch.

## Open points

The points 1 to 4 and 6 were requested from the optiCLOUD developers on 2026-12-15, point 7 on 2026-12-16. Deleting the account and the delivery of the e-mails come first, because without them the store versions cannot offer "Try optiCLOUD".

1. **Deleting the account.** An app that creates accounts must also delete them. Planned: a tenant administrator of a tenant created by "Try optiCLOUD" deletes the account and with it the tenant, its devices, and its data, in the app and in the web application. In other tenants a user deletes only their own account. optiCLOUD has no interface for this yet.
2. **Free accounts.** Planned limits for tenants created by "Try optiCLOUD": up to 3 phones and 2 other devices, data kept for 2 months. Tenants that were not activated are deleted after 7 days; tenants without sign-in and without data from devices for 12 months are deleted after warnings by e-mail. This needs a separate tenant profile and jobs in optiCLOUD.
3. **Protection against misuse** of the open registration, agreed with the optiCLOUD developers.
4. **Terms of use** for free accounts. optiMEAS proposes them to the optiCLOUD developers, who keep them in optiCLOUD and serve them at a fixed public address, in English and German; the form then links them, and optiCLOUD stores which version the user accepted. The proposal is [terms-free-accounts.md](terms-free-accounts.md), a draft that a lawyer still has to review.
5. **Returning to the app** after the activation, for example with a link that opens the app; for now the user switches back by hand.
6. **News of a sign-up.** optiMEAS learns about every new account created by "Try optiCLOUD" by e-mail to its info addresses in Switzerland and Germany.
7. **Delivery of the e-mails (blocker).** Newcomers activate their account with the link in an e-mail, so the activation e-mail must reach the common free mail services. On 2026-12-16 it did not reach a Gmail address, not even its spam folder, though the server logged it as sent; e-mails of the same sender do reach the mailboxes of optiMEAS. The sender domain of optiCLOUD publishes neither SPF nor DMARC, and Gmail refuses senders without SPF or DKIM since 2024. Needed: SPF, DKIM, and DMARC for the server that sends the e-mails of optiCLOUD, then a test with Gmail, Outlook.com, and iCloud Mail. The same applies to the e-mails for resetting a password and for confirmation codes.
