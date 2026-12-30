# JustGoUp

A free, open-source bouldering session tracker for Android (iOS release planned), built with Kotlin Multiplatform and Compose Multiplatform.

**Beta:** JustGoUp is still under active development. Expect bugs, breaking changes, and evolving features. If you encounter bugs or have feature requests, feel free to open an issue.

## Features

- Log climbing sessions with gym name, date, and boulders
- Track grade (French or V-scale), attempts, sent/flash/repeated, and hold color per boulder
- Browse your session history
- Back up and restore your data as a JSON file

## Data

All your data stays on your device. Sessions and boulders are stored in a local database, with no account, sign-in, or server involved. Backups (export/import) are plain files you save and control yourself.

## License

Copyright (C) 2026 Yvonne Marneth and Dominik Falkner

The scoring engine (`org.clc.justgoup.scoring`) was developed by Dominik Falkner.

Licensed under the GNU General Public License v3.0. See [LICENSE](./LICENSE) for details.
