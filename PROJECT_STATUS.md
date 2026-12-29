# Project status

Updated 2026-12-29 against [master at ae0a70b](https://github.com/EternalLiquet/bamboobd2/commit/ae0a70b65e6637309e01c24f641a8efe9cb12bb0). Check [issues](https://github.com/EternalLiquet/bamboobd2/issues) and [pull requests](https://github.com/EternalLiquet/bamboobd2/pulls) for integration status.

## Android interface

[0.7 development · #20](https://github.com/EternalLiquet/bamboobd2/issues/20) applies [Bamboo Night](docs/DESIGN.md) to the dashboard, manufacturer features, active results and saved sessions. The system theme controls light and dark surfaces. Host coverage is separate from the pending device pass. The development version does not certify automatic service reads.

## Identification and service work

- [#83](https://github.com/EternalLiquet/bamboobd2/issues/83) is delivered by [PR #85](https://github.com/EternalLiquet/bamboobd2/pull/85), hardening [offline service comparisons](docs/OFFLINE_DIAGNOSTICS.md). Response headers cannot supply counter values. Two sanitized files citing the same original cannot establish change.
- [#82](https://github.com/EternalLiquet/bamboobd2/issues/82) is delivered by [PR #84](https://github.com/EternalLiquet/bamboobd2/pull/84), adding a [B-only selection](docs/IDENTIFICATION_EXPERIMENT.md) so an incomplete A reply need not block a separate investigation of the stronger cluster candidate. Both routes remain unconfirmed. Actual Veepeak delivery still requires independent evidence.
- [0.6 development · #79](https://github.com/EternalLiquet/bamboobd2/issues/79) is delivered by [PR #80](https://github.com/EternalLiquet/bamboobd2/pull/80), adding a private [service journal](docs/SERVICE_JOURNAL.md) for manual dashboard readings, like-for-like comparisons and the outstanding evidence for automatic reads.
- [0.5 development · #77](https://github.com/EternalLiquet/bamboobd2/issues/77) is delivered by [PR #78](https://github.com/EternalLiquet/bamboobd2/pull/78), adding [offline identification history](docs/IDENTIFICATION_HISTORY.md), including setup outcomes, per-route transfer evidence and comparison with an independent part number. A related Porsche model supports investigating route B. Neither route has a verified 92A module identity.
- [#92](https://github.com/EternalLiquet/bamboobd2/pull/92) and [#94](https://github.com/EternalLiquet/bamboobd2/pull/94) add bounded offline oil-history matching for sanitized OWIS and classic CAN recordings. They do not establish a Porsche field.
- [#95](https://github.com/EternalLiquet/bamboobd2/issues/95) records an exact-generation vendor lead for 958/92A oil reset and instrument-cluster oil-service display. The capability remains unavailable because the wire definition, exact cluster, adapter behavior and oil-only observation are unresolved.
- [#104](https://github.com/EternalLiquet/bamboobd2/issues/104) adds [B-only app flow control](docs/IDENTIFICATION_EXPERIMENT.md#b-with-app-flow-control-v9) for the same F187 read. The four Panamera record candidates stay in an offline simulation. No hardware result is claimed.
- Oil and inspection readings still require a verified module and field mapping [#58](https://github.com/EternalLiquet/bamboobd2/issues/58). Service reset remains unavailable.

## Reliability changes · [PR #76](https://github.com/EternalLiquet/bamboobd2/pull/76)

| Issue | Software behavior | Remaining evidence |
| --- | --- | --- |
| [#73](https://github.com/EternalLiquet/bamboobd2/issues/73) | [Live startup](docs/VEHICLE_STARTUP.md) checks protocol close and adapter defaults before the first generic vehicle query. A failed setup blocks the read. | Retained experimental settings are a plausible explanation. Real recovery after switching modes is unverified. |
| [#74](https://github.com/EternalLiquet/bamboobd2/issues/74) | The [v6 experiment](docs/IDENTIFICATION_EXPERIMENT.md) uses adapter-managed flow control on the original two routes. | Both routes previously returned a partial positive reply. The v5 manual continuation stopped at six of 14 bytes on A. The Veepeak's v6 behavior and full part numbers remain unknown. |
| [#75](https://github.com/EternalLiquet/bamboobd2/issues/75) | Scans distinguish no usable reply, partial results and valid empty code lists. Incomplete part-number results report the retained byte count. | Test inputs are constructed. Keep owner captures private. |

## Earlier milestones

- [#7](https://github.com/EternalLiquet/bamboobd2/issues/7) records owner-observed generic codes, load, coolant, RPM and speed on the BRZ and Cayenne. [#44](https://github.com/EternalLiquet/bamboobd2/issues/44) added a 27-reading catalog, per-responder discovery, snapshots, serial polling of up to four readings and saved history. Those additions still need separate vehicle validation.
- [PR #72](https://github.com/EternalLiquet/bamboobd2/pull/72) merged November 1. It added remembered scanner selection, connection-bound identification, gated manufacturer services and [diagnostic log export](docs/DIAGNOSTIC_LOG.md). [Build checks](docs/BUILD.md) cover software only.
- [#58](https://github.com/EternalLiquet/bamboobd2/issues/58) remains open. No exact cluster identity, verified oil or inspection interval definition, or service-reset procedure is available. Brake signals [#52](https://github.com/EternalLiquet/bamboobd2/issues/52) and styling [#20](https://github.com/EternalLiquet/bamboobd2/issues/20) remain separate.
