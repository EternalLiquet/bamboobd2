# Repository instructions

Read `PROJECT_STATUS.md` first, then `docs/SAFETY_AND_EVIDENCE.md`, `docs/WORKFLOW.md`, and the relevant issue or PR before planning changes. Verify the live repository state; the dated status summary may lag. `CLAUDE.md` adds Claude-specific roles. The code and verified behavior live here.

Update the public status summary when a milestone or blocker materially changes. Keep it short and link live issues or PRs; do not copy private project-file details or personal information into public artifacts.

Optional context for people with access: [`gpt-projects-files/bamboobd2`](https://github.com/EternalLiquet/gpt-projects-files/tree/master/bamboobd2). Access is not required; this public repository and its Issues and PRs must be sufficient for contributors. Do not copy private material into public artifacts without approval.

## Engineering priorities

Work autonomously and be aggressive about solving the owner’s actual problem. Before each substantial task, ask yourself, **“What is the most consequential thing I can accomplish toward that goal right now?”** Do that first.

- Measure progress by what works for the user and which uncertainties you resolve. Commit counts, test counts and pages of notes are poor substitutes.
- Make reasonable, reversible engineering decisions yourself. State your assumptions briefly and test them. Challenge earlier conclusions, including your own.
- When a promising idea is uncertain, build the smallest experiment that could prove it wrong. For diagnostics, try a prototype against simulated replies or sanitized recordings. Label experimental behavior and say what the tests actually establish.
- Follow a useful finding through implementation and verification within scope. If one approach stalls, try another route to the same goal. If all viable routes are blocked, identify the smallest missing piece of evidence or access.
- Skip speculative abstractions, premature infrastructure and unrelated cleanup. Keep documentation with the change unless the documentation itself is the requested outcome. Do not invent approval steps or restrictions.

## Software changes

Inspect the current code and issues, then implement the requested software changes and their tests directly. The owner’s request covers routine edits and review fixes within scope. No file-by-file preapproval or separate “go” is required. Hardware use and sharing private data still require explicit authorization.

**PR review and merge.** Follow [the review workflow](docs/WORKFLOW.md) for every PR. Review the diff, fix material issues, run the relevant checks and repeat until no material issues remain. Then have a fresh independent agent compare the entire PR with the linked issues and review the exact final commit. If the head changes, repeat the review and checks. Once the final review and checks pass and branch rules allow, merge without a separate owner approval unless the owner has asked to hold the PR.

For behavioral changes, prefer a failing regression test, sanitized golden traces, offline replay, structural properties, and independent diff review. Report the exact commit and checks actually run. Do not invent a working integration, protocol fact, test command, or validation result.

## Vehicle access and evidence

The prior handoffs for [#27](https://github.com/EternalLiquet/bamboobd2/issues/27), [#41](https://github.com/EternalLiquet/bamboobd2/issues/41), [#44](https://github.com/EternalLiquet/bamboobd2/issues/44) and [#58](https://github.com/EternalLiquet/bamboobd2/issues/58) covered those deliveries only. They grant no continuing hardware, security, permission or dependency exceptions.

Keep diagnostic experiments offline by default. Permission to read vehicle data never authorizes writes. Never transmit to a vehicle, reset service state, clear DTCs, perform routines or actuator tests, request security access, code an ECU, or flash firmware as an ordinary software task. Do not store raw VINs, private details, credentials, keys, proprietary diagnostic datasets, or unapproved raw vehicle captures in Git. Do not infer Porsche support from generic OBD-II or VAG support.

Separate observation, hypothesis, and verified interpretation. Every protocol or signal claim needs a source, capture offset or timestamp when applicable, confidence, and a competing explanation. Unknown ECU or transport means unknown capability. Use deterministic code for bytes, bounds, permissions, retries, and timing; model outputs never grant safety permission.

## Current architecture

Delivered by [epic #66](https://github.com/EternalLiquet/bamboobd2/issues/66) (#67–#70) on top of [PR65](https://github.com/EternalLiquet/bamboobd2/pull/65). See [VEHICLE_STARTUP.md](docs/VEHICLE_STARTUP.md) for implementation and test coverage. Follow the software workflow above when changing these paths.

- **Generic OBD** (`core/src/main/kotlin/io/github/eternalliquet/bamboobd2/core/`, portable Kotlin/JVM). `protocol/` owns the deny-by-default `RequestPolicy`, framing, catalog and transport interface; `reader/`, `session/` and `live/` own generic reads and bounded serial recording; `model/`, `storage/` and `report/` preserve provenance, sessions and comparisons. No manufacturer knowledge belongs here.
- **Generic vehicle evidence** (`core/.../vehicle/`). `VehicleIdentifier` runs the bounded identification on a fresh connection through `ElmObdReader`: setup and discovery, `0900` once, `0902` once if advertised, 11-bit CAN only, 120 s limit. `Vin` is masked in `toString`, never saved or logged. A VIN supplies a manufacturer code; model year stays unknown because year-rule applicability is not established. It never establishes model, trim, market, modules or command support.
- **Manufacturer services** (`core/.../manufacturer/`). `ManufacturerRegistry.BUNDLED` holds lightweight entries (make, WMIs, `VehicleProfile`s, factory). `resolve` builds a `VehicleContext` from one connection's evidence plus an optional user-confirmed profile, creating the matching service lazily, once per connection. Services hold no transport, and constructing one sends nothing. `CapabilityDefinition` requirements (`Make`, `Profile`, `Module`) and `CapabilityEvaluator` give research-only, needs-confirmation or unavailable, each with a reason. `Module` is never satisfied yet, and manual choice cannot unlock it. Makes live in `manufacturer/porsche/` and `manufacturer/subaru/`.
- **Experiment and offline research.** `core/.../experiment/IdentificationExperiment.kt` keeps the fixed Cayenne F187 experiment and its FAKE/LIVE entry points; its requests stay out of `RequestPolicy` and `ElmObdReader`. It is reachable only from the Porsche capability when the current connection has VIN-derived Porsche evidence or an explicit manual Porsche choice, and the user confirmed the 92A. `core/.../offline/` analyzes inert recordings and contains no supported Porsche maintenance definitions.
- **Connection owner** (`app/src/main/kotlin/io/github/eternalliquet/bamboobd2/app/connection/VehicleConnection.kt`). Owns the saved scanner (app-private `saved-adapter` preferences), the single `BluetoothClassicTransport`, identification and teardown. Every connect, loss, disconnect, cancel, re-identify or background close starts a new generation; results from an older generation are discarded with its identity, model confirmation and services. One startup attempt per ViewModel; no automatic reconnect or background polling.
- **Diagnostic log** (`core/.../storage/DiagnosticLog.kt`, `core/.../diagnostics/`). One bounded, redacted JSON-lines session per Bluetooth connection, fed by the transport (`TrafficSink`) and by operation boundaries in `VehicleConnection`, `AppViewModel` and `BluetoothBench`. Transport callbacks admit bounded work without waiting for disk or adding a request. Distinguish attempted, started and completed host writes; completion does not prove ECU receipt. Keep `traffic` (receive data and I/O boundaries), `app` (actions) and `interpretation` (explanations) separate. Persist loss markers and privacy-safe pending checkpoints, keep export/rotation on the logging worker, and redact VINs and Bluetooth addresses before disk. See `docs/DIAGNOSTIC_LOG.md`.
- **App wiring and UI.** `AppViewModel.kt` coordinates mutually exclusive operations. Scans and recording borrow the shared transport through a `Lease`; the bench check and experiment close it and open their own connections. Incomplete identification, cancelled/failed scans and every recording finish close the socket before another operation; reconnect is explicit. Preserve cancellation, socket closure, pending-result guards and the persisted experiment power-cycle guard (it blocks reconnecting until acknowledged). `bluetooth/BluetoothClassic.kt` is the paired-device transport. Screens are in `ui/` (`HomeScreen`, `VehicleCard`, `ScannerSetupScreen`, `LiveReadScreen`); app-private storage/export remains explicit.

### Adding a manufacturer or capability

1. Create `core/.../manufacturer/<make>/` with the make, WMIs, profiles, a `ManufacturerEntry` and a `ManufacturerService`; add the entry to `ManufacturerRegistry.BUNDLED`.
2. Declare each feature as a `CapabilityDefinition` with honest requirements and source. Use `Requirement.Module` for anything that depends on a specific module or software variant, and `Implementation.None` with a reason until a definition is verified. Keep categories distinct (for example oil service, intermediate inspection and main inspection).
3. Never put manufacturer requests in `RequestPolicy`, `ElmObdReader`, discovery or scans. A future supported operation needs its own reviewed policy, must run through a `VehicleConnection` lease and check its generation, and needs an explicit user start. Loading a service never authorizes a command.
4. The home screen lists services and capabilities automatically; add a route only for a capability with its own screen.
5. Keep tests lean: `ManufacturerRegistryTest` for selection and gating, `VehicleStartupFlowTest` when the flow or UI changes. Run the core and app checks in `docs/WORKFLOW.md`. Constructed replies and host tests do not establish that any car or module supports a feature.

Unknown identity always falls back to generic scanning. Hardware validation of this flow is still pending; record owner-operated results separately and never present software checks as vehicle validation. Preserve the approval, privacy and safety rules above.
