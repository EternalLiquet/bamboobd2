# Project status

Updated 2026-12-29 against [master at 86077b3](https://github.com/EternalLiquet/bamboobd2/commit/86077b3d3e4706f0da0601d8d2115fa11e72a4ac). Check [issues](https://github.com/EternalLiquet/bamboobd2/issues) and [pull requests](https://github.com/EternalLiquet/bamboobd2/pulls) for integration status.

## Reliability changes

| Issue | Software behavior | Remaining evidence |
| --- | --- | --- |
| [#73](https://github.com/EternalLiquet/bamboobd2/issues/73) | [Live startup](docs/VEHICLE_STARTUP.md) checks protocol close and adapter defaults before the first generic vehicle query. A failed setup blocks the read. | Retained experimental settings are a plausible explanation. Real recovery after switching modes is unverified. |
| [#74](https://github.com/EternalLiquet/bamboobd2/issues/74) | The [v6 experiment](docs/IDENTIFICATION_EXPERIMENT.md) uses adapter-managed flow control on the original two routes. | Both routes previously returned a partial positive reply. The v5 manual continuation stopped at six of 14 bytes on A. The Veepeak's v6 behavior and full part numbers remain unknown. |
| [#75](https://github.com/EternalLiquet/bamboobd2/issues/75) | Scans distinguish no usable reply, partial results and valid empty code lists. Incomplete part-number results report the retained byte count. | Test inputs are constructed. Keep owner captures private. |

## Earlier milestones

- [#7](https://github.com/EternalLiquet/bamboobd2/issues/7) records owner-observed generic codes, load, coolant, RPM and speed on the BRZ and Cayenne. [#44](https://github.com/EternalLiquet/bamboobd2/issues/44) added a 27-reading catalog, per-responder discovery, snapshots, serial polling of up to four readings and saved history. Those additions still need separate vehicle validation.
- [PR #72](https://github.com/EternalLiquet/bamboobd2/pull/72) merged November 1. It added remembered scanner selection, connection-bound identification, gated manufacturer services and [diagnostic log export](docs/DIAGNOSTIC_LOG.md). [Build checks](docs/BUILD.md) cover software only.
- [#58](https://github.com/EternalLiquet/bamboobd2/issues/58) remains open. No exact cluster identity, verified oil or inspection interval definition, or service-reset procedure is available. Brake signals [#52](https://github.com/EternalLiquet/bamboobd2/issues/52) and styling [#20](https://github.com/EternalLiquet/bamboobd2/issues/20) remain separate.
