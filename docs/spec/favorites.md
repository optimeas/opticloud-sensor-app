# Favorites

**Status: draft.** The interfaces were read from the optiCLOUD source on 2026-10-27. The Android app was tested against an optiCLOUD server on 2026-12-19: pages open signed in, the favorites from optiCLOUD are listed and open, favorites on the phone are added from the lists, and the default dashboard is set and removed on the phone. A default dashboard that optiCLOUD manages is shown and opens. Not yet tested: changing it from the app.

The tab Favorites lists pages of the optiCLOUD web application. A tap opens the page in a browser view of the app, already signed in with the user's account, so that it shows exactly this page (see [Opening a page](#opening-a-page)).

## Entries

The tab has three sections, in this order.

1. **Default dashboard.** With a default dashboard set (see [configuration.md](configuration.md)), the first entry opens `/dashboards/<dashboard id>`. Its title is the `title` from `GET /api/dashboard/info/<dashboard id>`; while it cannot be read, the entry says "Default dashboard". Without a default dashboard, the entry opens the home view `/home`.
2. **Favorites from optiCLOUD.** The favorites the user keeps in the web application, in their order there. The app only reads them. They are changed in the web application.
3. **Favorites on this phone.** Pages the user picks in the app. They are kept on the phone only.

The sections 2 and 3 need a signed-in user. Without one, the app shows only the first entry and a note that it needs a sign-in for the rest.

## Favorites from optiCLOUD

The app reads the data of the signed-in user with `GET /api/user-data?projectId=<projectId>`, with the project of the session. The favorites are the list `additionalInfo.favoritePages`; it can be missing or empty. `GET /api/auth/user` is not the right source: it answers with the user without the role, and its `additionalInfo` does not have the favorites (found on Android on 2026-12-19). Each favorite has:

| Member | Meaning |
| --- | --- |
| `title` | The name the user gave it |
| `path` | Where it leads, see [Address of a page](#address-of-a-page) |
| `icon` | The name of an icon of the web application. The apps do not use it; they choose a symbol of their own platform by the kind of page. |
| `isLandingPage` | The web application opens this favorite after sign-in. The apps ignore it. |

- A favorite without `title` or with a `path` the app cannot open is left out.
- Favorites belong to the role of the user in a tenant; with another role the user has other favorites.
- The app reads the favorites when the tab appears and when the user pulls to refresh. It keeps the last list, so that the tab also shows it without a network.

## Favorites on this phone

The user adds a page from one of these lists:

| Kind | Path | Title | Source |
| --- | --- | --- | --- |
| Dashboard | `/dashboards/<id>` | `title` of the dashboard | `GET /api/dashboards?projectId=<projectId>&limit=<n>&page=<p>` |
| Device | `/devices/<id>` | `name` of the device | The device list of [sign-in.md](sign-in.md#listing-devices), of every type |
| Device of this phone | `/devices/<id>` | name of the device | The device the phone sends to |
| Dashboard list | `/dashboards` | "Dashboards" | fixed |
| Device list | `/devices` | "Devices" | fixed |

- The lists refer to the project of the session, `projectId` from the access token (see [sign-in.md](sign-in.md#the-session)).
- The dashboard list is a page like the device list: `{ "data": [ … ], "hasNext": true }`, pages counted from 0, an optional `textSearch` filters by the start of the title. Each dashboard has `id` and `title`.
- The app keeps for each favorite its kind, its title, and its path. The favorites belong to the address of the web application and the tenant; the app shows those of the current session only.
- The user can remove favorites and change their order. A page that is already a favorite on this phone is not added a second time.

## Default dashboard

The user sets a dashboard as the default dashboard: one of the second or third section, or any dashboard of the project of the session, picked from the dashboard list. Where the app keeps the setting depends on the shared attribute `dashboard` of the device:

- **Without the attribute** the app keeps the default dashboard on the phone. The user can also remove it.
- **With the attribute** optiCLOUD manages the setting (see [messages.md](messages.md)). The app then changes the attribute of the device in optiCLOUD, the way [sign-in.md](sign-in.md) describes for shared attributes, and applies the new value only when optiCLOUD has accepted it. This needs a signed-in user who may change the device; without one, or when optiCLOUD refuses, the default dashboard stays and the app says why. The change counts for every phone and for everyone who reads the attribute. The user cannot remove the default dashboard on the phone; that is done in optiCLOUD by deleting the attribute.

## Address of a page

A `path` that starts with `/` is a page of the web application. Its address is the address of the web application followed by the path, with query and fragment as they are. Any other `path` is a complete address; the app opens it only if it starts with `https://` or `http://`, and leaves the favorite out otherwise. The test vectors are in [`favorite-url.json`](vectors/favorite-url.json).

## Opening a page

**Depends on internal behavior of the web application.** optiCLOUD offers no supported way to open a page of the web application signed in. optiMEAS is asked for one (see [Open points](#open-points)); until then the app uses the way described here, which can break when the web application changes.

- A page of the web application opens in a browser view of the app. A complete address of another site opens in the browser of the system.
- Before it opens the page, the app gets a second session of the same user and role: it renews its session with `POST /api/auth/token` and its refresh token, and hands the new token pair to the browser view. The app keeps its own token pair; on the server a refresh token stays valid when it is used.
- The web application keeps its session in the local storage of the browser, under `jwt_token` and `refresh_token`, and the moments at which they expire, in milliseconds since 1970 by the clock of the phone, under `jwt_token_expiration` and `refresh_token_expiration`. The app writes these four entries before the scripts of the page run, only for the address of the web application, and only at the first load of the view. The moment a token expires is the current time of the phone plus the lifetime of the token, `exp` minus `iat`, so that a wrong clock of the phone does not matter; without `iat` it is `exp`.
- The browser view keeps no website data on the phone. The second session ends when the view is closed.
- Without a session of the app, the page opens with the sign-in of the web application.
- The browser view has a button that opens the current page in the browser of the system.
- The web application takes its height from the browser view when the page loads. A page loaded before the view has its size keeps a height of 0 and stays empty, although it is signed in (found on Android on 2026-12-19). The app loads the page only when the view has its size.

Neither the tokens nor the session appear in an address, so they do not reach the history of a browser or the logs of a web server. The sign-in of the web application also accepts `/login?accessToken=…&refreshToken=…`, the return of single sign-on, but it then opens its start page, not the page asked for, and the tokens would be part of the address; the app does not use it.

The web application works in the tenant and the project of the session. A device page of another project or a page of another tenant does not open; a dashboard of another project of the same tenant opens.

## Open points

1. Test against an optiCLOUD server, with a tenant administrator and with a tenant user: the favorites from optiCLOUD with both roles, and changing the default dashboard that optiCLOUD manages.
2. optiMEAS is asked for a supported way to open a page of the web application signed in, for example a one-time code that the app gets through the REST interface and that the web application exchanges for a session before it opens a return address. The apps then switch to it.
3. Picking another device: when the device before had the attribute `dashboard` and the new one has not, the setting keeps its last value (see [messages.md](messages.md#changes-of-shared-attributes)), so the dashboard of the device before stays the default dashboard. Decide whether the app forgets the values that optiCLOUD managed when the user picks another device; the same holds for `sendRate` and `sensors`.
