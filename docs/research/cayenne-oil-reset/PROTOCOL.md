# Protocol: 958 / 92A instrument cluster, oil-service reset

Status 2026-12-29: **strong candidate, not verified on any 92A.** Nothing here was sent to a vehicle.
Labels: [PUB] stated in a public source for the platform named. [INF] inferred. [OPEN] unknown.

## Addressing and transport
| Item | Value | Status |
|---|---|---|
| Cluster request / response | 714 / 77E, 11-bit, 500 kbit/s, ISO-TP, UDS | [PUB] for 970 (OWIS), 981 (Flat Six, named "Kom" by F197) and Audi B9. [INF] for 92A; the owner's car answers there |
| Dashboard clock | 729 / 793 | [INF] F197 = "SU" on 981 (Stoppuhr, stopwatch); PCM-Forge read clock part 7P5919204H there |
| Rule | response ID = request ID + 6A | [PUB] 981, Audi B9, 970 |

## Reset routine (published for Panamera 970, platform G1)
```
10 03                          extended session -> 50 03 ...
31 01 04 50 SS D1 D2 D3        start routine 0450, 8 bytes in total -> 71 01 04 50 ...
31 03 04 50                    read routine result -> 71 03 04 50 ...
```
| Field | Value | Status |
|---|---|---|
| SS bit 2 (04) | oil service only | [PUB] OWIS test: "oil service = bit 2, reserved bits 0" |
| SS bits 0+1 (03) | the two other services together | [PUB] same test. Which bit is main and which is intermediate: [OPEN] |
| D1..D3 | service date, one byte each | [INF] total is 8 bytes [PUB], and the job fills only selectors and today's date |
| Order of D1..D3 | YY MM DD or DD MM YY | **[OPEN] settle by reading, below** |
| Mileage | not in the request, so the cluster must use its own odometer | [INF] |
| Session | OWIS retries in 10 03 when the default session refuses; its simulator requires 10 03 | [INF] |
| Security access | cluster defines level 27 03/04; need for this routine unconfirmed | **[OPEN]** a reply of 7F 31 33 means it is needed: stop |

ISO-TP for oil, padding 00: `10 08 31 01 04 50 04 D1`, wait for `30 ..` from 77E, then `21 D2 D3 00 00 00 00 00`.

## Service records (970)
`22 0351`, `22 0352`, `22 0353`, `22 0354` read; `2E` on the same IDs writes them. [PUB] as "counters".
[INF] Four IDs, four known PIWIS record names: SIA Oelservice, SIA Hauptwartung, SIA Zwischenwartung, SIA Ruecksetzdaten.
Which ID is which, and the byte layout: [OPEN].
**Never use 2E here.** Those records may hold intervals and warning thresholds. The reset is the routine, not a write.

## What each operation changes
| Operation | Changes | Use |
|---|---|---|
| 31 01 0450 | last-service date (and presumably km) for the selected service | the reset |
| 2E 0351..0354 | probably interval, threshold or history records | avoid |
| BAP / CDEF InspectionReset (Audi head unit) | cluster counters over internal bus | not reachable at the OBD port |

## Negative replies
| Reply | Meaning | Action |
|---|---|---|
| 7F 31 78 | pending | wait, never resend |
| 7F 31 7F / 7E | wrong session | session missing or timed out |
| 7F 31 13 | wrong length | layout differs on 92A: stop |
| 7F 31 31 or 12 | routine or value not accepted | stop; do not scan for others |
| 7F 31 22 | conditions not correct | ignition on, engine off, voltage |
| 7F 31 33 | security access required | stop; outside this project's limits |

## Verification after a reset
1. Oil record shows the new date and current odometer. 2. Main and intermediate records are byte-identical to before.
3. The dash shows a full oil interval. A 71 reply alone is not proof (PCM-Forge got one from the wrong module).
4. If the display lags, Durametric's Cayenne page advises pulling the cluster fuse for 10 s with the key out.
