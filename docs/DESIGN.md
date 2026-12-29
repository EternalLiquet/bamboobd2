# BambooBD2 on Android

[Direction #21](https://github.com/EternalLiquet/bamboobd2/issues/21) and [contrast #22](https://github.com/EternalLiquet/bamboobd2/issues/22) guide [home #23](https://github.com/EternalLiquet/bamboobd2/issues/23) and [results #24](https://github.com/EternalLiquet/bamboobd2/issues/24). Use the system theme at launch and on configuration changes. Keep all readings on solid surfaces.

| Role | Light | Dark |
| --- | --- | --- |
| Background / text | #EDF3EF / #10271D | #091511 / #ECF6F0 |
| Panel / supporting text | #FFFFFF / #40594D | #142923 / #B6CBC1 |
| Primary action / label | #00633A / #FFFFFF | #7DE4AB / #022F1C |
| Provenance / label | #D0E6DE / #1B4237 | #203A34 / #C1E5D8 |
| Research or caution | #774B0E | #F0C586 |
| Error | #A7222A | #FFADA8 |

Use Android system type. The 24sp bold wordmark has a small, front-facing panda in a green mechanic cap with a wrench on its right. Only the header has faint graphite mechanical contours. Both drawings are original Compose geometry, decorative and silent. Use 21sp screen titles, 17sp panel headings, 15 to 16sp body and 13 to 14sp for supporting text. Allow text to wrap and panels to grow. Give interactive targets at least 48dp in each dimension. Use no custom motion. Retain Material interaction feedback and respect system motion settings.

Keep 16dp screen margins, 12dp between groups, 14dp panel corners and padding, and 8dp between related items. Each section has a clear heading. Use filled primary actions and outlined alternatives. Disabled actions retain readable muted labels and disabled semantics.

- **Home.** Put scanner state and its next available action first. Keep saved sessions easy to find. Group practice choices by SIMULATED and REPLAY with persistent radio selection, a selected surface and an explicit source. Keep the read-only notice above the scroll area.
- **Results.** Keep the source and its explanation visible while scrolling. Show completion and any failure reason before the available codes and readings. Keep each reading with its unit. Spell out unavailable, unknown, not read, failed and no-data cases. Use error color with explicit text for failures.
- **Saved sessions.** Keep source, session identity, outcome and time together. Use existing actions and data only.

## Implementation and checks

`MainActivity` uses the AndroidX edge-to-edge call, which derives system icon appearance from night mode. The light and night window resources also set the background before the first frame. The earlier bare Compose theme supplied light surfaces even at night. That mismatch could leave light icons against a pale background. Device-specific bar behavior needs a separate check. `BambooTheme` follows the same system mode and supplies a continuous background behind the bars. The shared scaffold applies the safe drawing insets once to all slots, including the safety notice and bottom controls.

`ThemeTest` checks 4.5:1 for normal text and 3:1 for essential boundaries in both palettes. `DashboardLayoutTest` uses native font measurement in Robolectric. It checks home, radio selection, the persistent source and synthetic partial results at 360dp light and 320dp dark with larger text. It also exercises a long replay label and saved navigation at 1.5×. Saved views describe their source without asserting that a scanner is disconnected. The privacy review dialog scrolls to keep the confirmation reachable. The CI preview artifact holds only these constructed app screens. Existing replay and saved-session tests cover complete and partial records, missing readings, save and reopen, failures, filters, comparison and back navigation.

Run the [standard checks](WORKFLOW.md). For just the layout snapshots, set `BAMBOOBD2_PREVIEW_DIR` to an empty scratch directory and run `./gradlew :app:testDebugUnitTest --tests '*DashboardLayoutTest' --rerun-tasks`. The native renderer is a host test. A compact emulator and S24 Ultra pass with gesture and three-button navigation, cutouts, TalkBack and live system theme changes is still pending. Keep device data and system status contents out of published evidence.
