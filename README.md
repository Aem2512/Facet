# Facet

Run Xiaomi band watch faces on your Android phone, on a 3D band, before (or without) installing them on the real one.

![Facet](docs/screens.png)

## Features
- **Opens `.bin` and `.face` files**, and faces inside zip or rpk files. Use +, "Open with" or Share.
- **Runs both kinds of face**: native ones (digits, rings, hands, complications) and Lua ones (LVGL, animations, touch, timers).
- **3D band**: drag beside the screen to turn it, pinch to zoom, tilt the phone and it leans with you. Six cases, eight straps, or a flat view.
- **Always-on display**, waking up, long-press editing of a face's parts, and vibration.
- **Data**: set the time, date and speed, health values, weather, battery and more.
- **One button** on the Band page. Hold it to choose what it does.
- **Inspect**: load, Lua console, packed files and scripts, for people who make faces.

Faces run in a sandbox and the app has no internet permission.

## Limits
Fonts, speed and rare functions can differ from the real band. The numbers under Inspect are measured on the phone.

## Building
CI builds Facet as a module of [COUI17](https://github.com/TIANLI0/COUI17) (pinned by commit), signs it in a separate job and publishes it to Releases. `node tools/serve.mjs` runs the band alone in a browser.

## License
GPL-3.0. Uses COUI17 (Apache-2.0), three.js, wasmoon, Lua and parts of band-face-viewer (MIT). Not connected to Xiaomi. Watch faces belong to their makers.
