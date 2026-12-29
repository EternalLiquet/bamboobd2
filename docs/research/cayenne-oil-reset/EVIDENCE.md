# Evidence (checked 2026-12-29)

| # | Source | Observation | Confidence |
|---|---|---|---|
| E1 | github.com/brstic/owis @ ed27a98, docs/SERVICE_FUNCTIONS_970.md line 30 | 970 cluster 0x714/0x77E: service interval reset `31 01 0450`, counters `22/2E 0351..0354`, SA 27 03/04. Header says IDs come from the car line's diagnostic database, option bytes not yet decoded, not checked on a car | High that it is stated; high for 970 |
| E2 | same, tests/test_engine.cpp lines 127-136 | Oil job must send `31 01 04 50 04 ...`; selecting the other two sends `... 03 ...`. Runs against a simulated car | High for 970 data pack |
| E3 | brstic/owis-android @ 2793d9f, README lines 215-217 | Service reset is an "8-byte request" | High |
| E4 | owis tools/jobs.py lines 26-41 | Oil job accepted only if the cluster function is RoutineControl (31), named "Serviceintervall ruecksetzen", and has an oil input; date filled in | High |
| E5 | owis docs/COVERAGE.md, column E2 = "Cayenne (92A) 2011-2017" | Oil reset and selectable reset both "yes" for 92A, generated from its database | High that 92A has a UDS routine with an oil selector. **ID and layout for 92A not printed** |
| E6 | owis ROADMAP.md line 60-61 | 970, 918 and 92A clusters share one algorithm name, unlike the 991 cluster | Medium-high for shared software family |
| E7 | obdtester.com PoCOM 2014 Cayenne 958 page | Single entry "VDO Instrument cluster 970/958"; separate "Chronometer" entry | High |
| E8 | Abrites Porsche manual 3.4.1.2 | One shared procedure for Panamera 2010-12 and Cayenne 2011+; resets: Oil / Interim / Main and Interim | High. Matches selector values 04 and 03 |
| E9 | tools/label_hash_check.py on owis tools/i18n/mt_en.json | Hashes match exact German labels: "Serviceintervall rücksetzen", "Serviceintervall rücksetzen neu", "SIA - Ölservice", "SIA - Hauptwartung", "Rücksetzdatum Zwischenwartung", "Rücksetz-Kilometerstand Zwischenwartung" | High that the labels exist across Porsche lines; line not identified |
| E10 | roosht3/tpms-relearn @ d8c9741, docs/protocol.md | **Veepeak OBDCheck BLE** (reports v1.5) on a Toyota: 34-byte segmented write in 6 frames accepted, using ATAL, ATCAF0, ATCFC0, ATST64 and host-built frames | High for the adapter model; other car |
| E11 | owis-android app/src/main/cpp/elm_bus.h header | Some v1.5 clones say OK to ATFCSM1 yet send no flow control; the reply stops at 6 bytes | High as a report; explains the owner's symptom |
| E12 | bamboobd2 docs/PR65_HANDOFF.md | v5 sent manual flow control about 517 ms after the first frame, then NO DATA. Setup uses ATST7D (500 ms) | High |
| E13 | owis tests/fixtures/car_970_scan.ptrace | Real 970: 714/77E answered UDS 19 02; 729/793 silent | High |
| E14 | dmitry-grechko/flat-six @ 46995c6 | 981: 714 = "Kom", 729 = "SU" | High for 981 |
| E15 | nirvananils/PCM-Forge commit ceb6cdb | IDs 0156, 0D17, 0D18 were made by converting VCDS label numbers from decimal to hex | High that they have **no** protocol basis |
| E16 | COBB wiki, Service Reset for Porsche | Another vendor's reset takes only a service date and also sets the mileage start | Medium; Macan and others, not 958 |
| E17 | Durametric Cayenne troubleshooting page | Cluster fuse out 10 s if the reminder does not clear | High |

Not read: GitHub issues #58 and #74 (page fetches rate-limited twice; API not enabled). Supplied by the owner and not
re-inspected here: the 2012 Scribd report, X431 screenshots, WC49.
