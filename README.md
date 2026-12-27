# Facet

Run Xiaomi band watch faces on your Android phone, on a 3D band, before (or without) installing them on the real one.

![Facet](docs/screens.png)

![Face maker](docs/maker.png)

## Features
- **Opens `.bin` and `.face` files**, and faces inside zip or rpk files. Use +, "Open with" or Share.
- **Store**: 120 free faces for Band 7 to 11 and the Pro bands, each with its maker and license, plus the OpenMemeBand Community and links to AstroBox makers. Submit your own with an issue.
- **Face maker**: build real faces on the phone, with your own fonts and pictures, hollow outlines, groups, light animations from GIFs, editable parts, shortcuts, and an always-on screen that lines up with Wake.
- **Depth**: parts of your face at different distances slide against each other when the wrist tilts, with thick sides and shadows if you like.
- **Smart Band 7** faces (Zepp OS) run too, in a sandbox of their own.
- **Install on Band**: sends a face to a paired Smart Band 7, 9, 10 or 11 over Bluetooth, and lists or removes the faces on it. Needs the band's pairing key: sign in once on Xiaomi's page, or enter it.
- **Runs both kinds of face**: native ones (digits, rings, hands, complications) and Lua ones (LVGL, animations, touch, timers).
- **3D band**: drag beside the screen to turn it, pinch to zoom, tilt the phone and it leans with you. Modelled on a real Smart Band 11, with woven or silicone straps, or a flat view.
- **Always-on display**, waking up, long-press editing of a face's parts, and vibration.
- **Data**: set the time, date and speed, health values, weather, battery and more.
- **One button** on the Band page. Hold it to choose what it does.
- **Inspect**: load, Lua console, packed files and scripts, for people who make faces.

Faces run in a sandbox without network access. The app goes online only for the Store (GitHub, and the [OpenMemeBand Store](https://store.omb.touchtech.club) for its Community faces, with their consent), for its updates (GitHub) and, if you sign in to get your band's pairing key, to Xiaomi. It keeps the key encrypted on the phone and forgets the account.

## Limits
Fonts, speed and rare functions can differ from the real band. The numbers under Inspect are measured on the phone.

## Building
CI builds Facet as a module of [COUI17](https://github.com/TIANLI0/COUI17) (pinned by commit), signs it in a separate job and publishes it to Releases. `node tools/serve.mjs` runs the band alone in a browser.

## License
GPL-3.0; the code that talks to the band (`app/src/main/java/com/facet/band/link`) is AGPL-3.0-or-later. That protocol was worked out by the people of [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) and [AstroBox](https://github.com/AstralSightStudios/AstroBox-NG), the key service by [huami-token](https://codeberg.org/argrento/huami-token). Uses COUI17 (Apache-2.0), three.js, wasmoon, Lua and parts of band-face-viewer (MIT); how Zepp OS behaves was learned from [ZeppPlayer](https://github.com/melianmiko/ZeppPlayer) and [zmake](https://github.com/melianmiko/zmake) by melianmiko (GPL-3.0), Material Symbols (Apache-2.0) and fonts under the SIL Open Font License (`docs/fonts`). Not connected to Xiaomi. Watch faces belong to their makers.
