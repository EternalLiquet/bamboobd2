# Hypotheses

| # | Claim | Verdict | Why / what would falsify it |
|---|---|---|---|
| H1 | 714/77E is the cluster | Very likely | E1, E13, E14, E7. Falsified by a full F187 that is not a 7P5 920 number |
| H2 | 729/793 is the clock, so PCM-Forge reset the wrong module | Very likely | E14, E7, part 7P5919204H. Its other "successful" resets there are also doubtful |
| H3 | PCM-Forge missed the cluster by confusing VCDS address 17 with a CAN offset | Likely | It lists module 0x10 as 710 and 0x29 as 729, so "module 0x17" would be 717, not 714 |
| H4 | 92A uses the same routine 0450 and selectors as 970 | Likely, unproven | E5-E8. Falsified by 7F 31 31/12/13, or by 0351..0354 not holding service data |
| H5 | Oil reset uses a different mechanism from inspections | Rejected for 970 | One routine with a selector (E2) |
| H6 | History is stored in coding records | Partly supported | 0351..0354 are writable records (E1), but the reset is a routine |
| H7 | Request carries the odometer | Unlikely | 8 bytes leave no room (E3) |
| H8 | The owner's 6-byte replies are an adapter or timing fault, not ECU refusal | Very likely | E11, E12. Falsified if fast manual flow control also yields nothing |
| H9 | Veepeak can send an 8-byte request | Very likely | E10 |
| H10 | Date order is YY MM DD | Open | Decide from a stored date with tools/history_decoder.py |
| H11 | "Serviceintervall rücksetzen neu" applies to 92A | Open, less likely | The job for 92A excludes "neu" and still found a match (E4, E5) |

Cost of guessing H10 wrong: 2026-12-29 sent YMD but read DMY is stored as 2029-12-26 and may be accepted without error.
