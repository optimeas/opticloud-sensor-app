# Onboarding

**Status: draft.** The iOS app implements the dashboard from the template when a device is created in the device selection, and "Try optiCLOUD" with the automatic setup in development builds only (see [Availability](#availability)). The Android app implements the same; its "Try optiCLOUD" with the automatic setup passed in the emulator against a simulated server on 2026-12-19 and is not yet tested against an optiCLOUD server. With the dashboard from the template it created a device with its dashboard on an optiCLOUD server on 2026-12-19, the dashboard was the default dashboard in Favorites at once, and it showed the values of the phone. The interfaces were read from the optiCLOUD source on 2026-12-15. Creating a dashboard from the template and the registration were tested against optiCLOUD servers on 2026-12-15: a new address got status 200 and an inactive user, an existing one status 400 with the message "User with specified email already exists!" and `errorCode` 31. On 2026-12-16 the whole path was tested in the simulator against an optiCLOUD server, with a Gmail address and a fresh installation of the app: the registration got status 200 and the server logged the activation e-mail as sent, but it never reached the mailbox (see open point 1), so the account was activated by a system administrator. After the sign-in the app created the device, bound it, created the dashboard and set its attribute `dashboard`; the dashboard was first in Favorites and opened, and the values the app sent were stored.

On 2026-12-20 the registration changed: it needs the accepted version of the terms of use, answers the same for a new and an existing address, and can be switched off on the server; deleting the account is new. This page describes the changed interfaces, read from the optiCLOUD source. Both apps follow them. On 2026-12-20 the registration with the terms, a change of the terms in between, the automatic setup, and deleting a tenant passed on Android in the emulator against a simulated server. On the same day an administrator switched creating accounts on on the test server and stored the [terms of use](terms-free-accounts.md) in English and German. The server answers in English for French, Spanish, and Italian. In the evening the Android app on a phone signed up there with a Gmail address: it read and showed the terms, the server accepted the registration, and the app showed [Waiting for activation](#waiting-for-activation). The server logged the activation e-mail as sent, but it did not arrive, not even in the spam folder (see open point 1). The activation, the first sign-in with the automatic setup, and deleting the account are therefore not yet tested against an optiCLOUD server.

On 2026-12-22 the test server got three more changes, read from the optiCLOUD source on the same day: a request whether creating accounts is switched on, a request to [send the activation e-mail again](#sending-the-e-mail-again), and a marker in the answer to a registration with terms that changed in between. The Android app follows them. Against the test server on 2026-12-22: it reported creating accounts as switched on, and a registration with an old version of the terms got status 400 with the marker. Sending the e-mail again got status 503 without a body, also without the app, so that a new link and the wait of 60 seconds are not yet tested against an optiCLOUD server.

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
| Consent | yes | The user accepts the [terms of use](#terms-of-use) and the privacy policy of optiMEAS |

The app sends:

```
POST /api/noauth/registration
{ "email": "anna@example.com", "firstName": "Anna", "lastName": "Muster", "lang": "en-US", "acceptedTermsVersion": 1797000000000 }
```

The request needs no sign-in. The e-mail address is sent in lower case; it and the names are sent without leading and trailing white space. `lang` and `acceptedTermsVersion` (a number) are the language and the version of the terms the user accepted.

The server then:

1. creates a tenant, named after the e-mail address,
2. creates the user in it with the role of tenant administrator,
3. sends the user an e-mail with a link to activate the account. On the page of the link the user sets the password.

Each e-mail address can have only one account. If a user with this address exists, the server creates nothing and sends no e-mail, but answers as for a new address, so that nobody can find out who has an account. The app cannot tell the two apart and says so while [waiting for activation](#waiting-for-activation).

| Answer | What the app does |
| --- | --- |
| 2xx (202 without a body) | Shows [Waiting for activation](#waiting-for-activation) |
| 400 with `"details": "TERMS_VERSION_MISMATCH"` | The terms changed or were removed since the form read them. The app reads them again, clears the consent, says that they changed, and the user accepts them again; the input stays. If the server no longer has terms, see [Terms of use](#terms-of-use) |
| Other 400 | Says that the server did not accept the address. An older server answers a changed version of the terms with a 400 without `details`; so the app also reads the terms again here, and if their version changed, it acts as above |
| 404 | Says that new accounts cannot be created on this server at the moment: creating accounts is switched off |
| `errorCode` 33 | Says that there were too many new accounts from this network and that the user tries again later |
| No network, 5xx | Says that optiCLOUD cannot be reached; the form keeps its content |

### Terms of use

The server keeps the terms of use for free accounts. When the form opens, the app reads them in its own language:

```
GET /api/noauth/policy-template?type=FREE_ACCOUNT&lang=<language>
{ "defaultPolicy": { "type": "FREE_ACCOUNT", "lang": "en-US", "updateTime": 1797000000000, "text": "<p>…</p>" }, … }
```

- The request needs no sign-in. `<language>` is the two-letter code of the app's language. If the server does not have the terms in it, it answers with the English ones; `lang` tells which.
- `updateTime` is the version and `text` the text in HTML.
- The app shows this text itself, not a web page, so that the user accepts exactly the version the app sends. The privacy policy stays a link.
- The consent can be given only after the terms were read. If another version arrives, the user has to accept again.
- On status 404, or if `type` is not `FREE_ACCOUNT`, the app says that new accounts cannot be created on this server at the moment. The second case is an older server: it ignores the parameter and answers with its general terms, which are not the ones for free accounts.

### Waiting for activation

The app says that it has sent an e-mail to the address, that the user sets the password there, and that they then come back to the app. It adds that no e-mail comes if an account with this address exists, and that the user then signs in with it. It offers:

- **Sign in**: the sign-in with the e-mail address filled in.
- **Send the e-mail again**: see [Sending the e-mail again](#sending-the-e-mail-again).
- **Wrong address**: back to the form, with the input kept.

The app keeps the e-mail address and the first name until the first sign-in, so that the sign-in can be filled in and the device can be named after it also after a restart of the app.

The activation happens in the web application. The app does not receive the password or a session from it.

### Sending the e-mail again

A user whose e-mail did not arrive asks for it again; the app does not send the registration a second time. The request needs no sign-in and only the address, in lower case and without white space around it:

```
POST /api/noauth/registration/resend
{ "email": "anna@example.com" }
```

The server sends a new link only for an account created by the registration that is not yet activated and not yet expired. The new link expires when the account would expire anyway, 7 days after the registration; links sent before stay valid. The server answers the same whether it sent an e-mail or not, so that nobody can find out who has an account. It lets an address ask for an e-mail at most once a minute, counting the e-mail of the registration, and limits the requests per address and per network.

| Answer | What the app does |
| --- | --- |
| 2xx (202 without a body) | Says that, if the address has an account waiting for activation, a new e-mail is on its way, and waits 60 seconds before it offers the request again |
| 400 | Says that the server did not accept the address; the user goes back to the form to correct it |
| 404 | Says that new accounts cannot be created on this server at the moment, and does not offer the request any more |
| 429 | Says that there were too many requests and that the user tries again later |
| 503 and other 5xx | Says that the server reported an error; the user can try again. 503 means that the server cannot build a trustworthy link, a fault of its setup |
| No network | Says that optiCLOUD cannot be reached; the user can try again |

The 60 seconds also start when the registration was accepted, because the server sent the first e-mail then. The wait lasts while the screen is open; it does not need to survive a restart of the app, because the server enforces it anyway.

A user who comes back later, for example after a restart of the app, finds the request on the form of "Try optiCLOUD" as well ("Already registered? Send the e-mail again"). It uses the address in the form. When the server has taken the request, the app goes on to [Waiting for activation](#waiting-for-activation) with the note that a new e-mail is on its way and with the wait of 60 seconds; otherwise the form stays open with the message, so that the address can be corrected. If the app does not keep the address and the first name of a registration for this address, for example after it was installed again, and the form has both names, it keeps them now, so that the first sign-in sets up the device as after a registration.

## Automatic setup

After the first sign-in of an account that the app created, and only then, the app sets the tenant up:

1. It picks the tenant and the project as in [sign-in.md](sign-in.md). A new tenant has one of each, so the user is not asked.
2. If the project has no device of the app, it creates one (see [sign-in.md](sign-in.md#creating-a-device)). The name is the name of the phone the app proposes there, followed by the first name, for example "iPhone Anna". If the server refuses the name as invalid, the app tries it with " 2" to " 5" appended.
3. It binds the device to the phone and reads its access token, as when the user picks a device.
4. It creates a dashboard for the device from the template. If that fails, the setup goes on without it.
5. It closes the sign-in and shows the live view, where the user starts sending.

The app forgets the kept e-mail address and first name when the setup starts, so that it is tried only once. If the project already has a device of the app, or a step fails, the app shows the device selection, with the error if there was one, as after a normal sign-in.

## Deleting the account

A signed-in user finds "Delete account" in the settings, in the section of the account. The app first reads who the user is, with `GET /api/user-data?projectId=<project of the session>`:

| Answer | What the app offers |
| --- | --- |
| `tenant.origin` is `SELF_SIGNUP` and `authority` is `TENANT_ADMIN` | Deleting the account and the tenant with all its users, devices, dashboards, and data |
| `tenant.origin` is `SELF_SIGNUP` with another `authority` | Deleting the user's own account; the tenant stays |
| Anything else, also without `origin` | Nothing: the app says that an administrator set the account up and that the user asks the administrator of the tenant |

The app says what is deleted and that it cannot be undone, links the page `/legal/account-deletion` of the web application, which explains it without a sign-in, and asks for the password. Then it sends, with the session of the user:

```
POST /api/account/delete
{ "password": "…" }
```

| Answer | What the app does |
| --- | --- |
| 204 | Cleans up as below and says that the account is being deleted |
| 400 | Says that the password is not correct; the user can try again |
| Other errors | Shows the error; nothing changes on the phone |

The server blocks the devices at once and deletes the data of a tenant afterwards, in the background. The session is not valid any more.

After the 204 the app stops transmission, disconnects, forgets the session, the device with its token, the samples that were not sent, and the settings optiCLOUD managed, and removes the notes of this user that were not sent. The user's own settings stay. The app then shows its start without a device. It does the same for an account that was not the tenant administrator's, although the device still exists then.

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

It stays switched off in builds for the stores, also for TestFlight, until the production server offers what the store rules and the operation of free accounts need and the open points marked as blockers are closed (see [Open points](#open-points)). Development builds offer it for every server, so that it can be tested against a test server.

Both apps implement "Try optiCLOUD" and the automatic setup in their debug builds only; the switch for release builds is off.

The dashboard from the template and [deleting the account](#deleting-the-account) do not depend on this switch.

An administrator of the server can also switch creating accounts off; it is off by default.

## Open points

Solved in optiCLOUD, as read from the source on 2026-12-20, and not yet on the production server: deleting the account, the limits of free accounts and the deletion of unused ones, protection against misuse, and the terms of use with the accepted version.

1. **Delivery of the e-mails (blocker).** Newcomers activate their account with the link in an e-mail, so it must reach the common free mail services. On 2026-12-16 it did not reach a Gmail address, not even its spam folder. Since then the sender domain publishes SPF and DMARC. On 2026-12-20 the e-mail of a registration on the test server again did not reach a Gmail address, while a test e-mail from the same server reached an address of optiMEAS; the cause is not yet confirmed. Needed: a test with Gmail, Outlook.com, and iCloud Mail. The same applies to the e-mails for resetting a password and for confirmation codes.
2. **The text of the terms of use (blocker).** The text is [terms-free-accounts.md](terms-free-accounts.md), a draft that is stored on the test server since 2026-12-20 and that a lawyer still has to review. The server has it in English and German and answers in English for the other languages of the app. The privacy policy of optiMEAS still says that accounts cannot be created or deleted in the app; it has to change as well.
3. ~~**Sending the activation e-mail again.**~~ Solved on the test server on 2026-12-22, see [Sending the e-mail again](#sending-the-e-mail-again); not yet on the production server.
4. **Returning to the app** after the activation, for example with a link that opens the app; for now the user switches back by hand.
5. **News of a sign-up.** optiMEAS learns about every new account created by "Try optiCLOUD" by e-mail to its info addresses in Switzerland and Germany. Not yet confirmed.
