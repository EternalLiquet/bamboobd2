# Cayenne 92A oil history and cluster identification

Review of the December 29, 2026 research in 4bf20d0. The key distinction is between identifying the responding module, interpreting a stored service record and proving that an operation affects only oil. Each needs its own evidence.

## What can be tested now

- **Route B.** The [prior captures](../../PR65_HANDOFF.md) and [independent catalog references](../../IDENTIFICATION_HISTORY.md) make B worth investigating. The full response might identify another module. Compare the entire reported number with an independent identification of the same unit. A prefix alone is insufficient.
- **Timing.** [Issue #74](https://github.com/EternalLiquet/bamboobd2/issues/74) records a host delay of 510–523 ms on A. The [B experiment](../../IDENTIFICATION_EXPERIMENT.md#b-with-app-flow-control-v9) changes the requested scanner wait. A constructed test assumes a 400 ms deadline to distinguish 100 ms and 500 ms. The actual deadline is unknown and the routes may behave differently.
- **Record interpretation.** [OWIS’s 970 table](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/SERVICE_FUNCTIONS_970.md#L30) identifies four possible counter records, 0351–0354, on the Panamera. That publication is unverified on a vehicle. [PoCOM](https://www.obdtester.com/pocom-diagnostic-coverage/porsche/cayenne/2014_958_e2) groups the 970 and 958 clusters, but software variants can use different records. These numbers are hypotheses in a simulation. None is assigned to oil, intermediate inspection or main inspection.
- **Oil selection.** The [OWIS test](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/tests/test_engine.cpp#L126-L136) distinguishes oil from the paired inspections in its simulated Panamera job. The [coverage table](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/COVERAGE.md) and [job selection](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/tools/jobs.py#L26-L41) indicate a matching Cayenne job. They do not provide a 92A wire layout. The [Android emulator example](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/README.md#L213-L217) cannot establish the request length here either.

## Adapter alternatives

[OWIS Android](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/app/src/main/cpp/elm_bus.h#L6-L10) reports a clone accepting automatic flow control without completing the transfer. [TPMS relearn](https://github.com/roosht3/tpms-relearn/blob/d8c9741e9319d03403c02e66b789f9a0814f54ad/docs/protocol.md#L23-L45) reports host-built framing on a Veepeak OBDCheck BLE on a Toyota using different addressing. Both are plausible leads with low confidence for this specific combination. Filtering, routing or scanner firmware can also explain incomplete responses.

The referenced OWIS, OWIS Android and TPMS code repositories use MIT licenses at the linked revisions. No third-party implementation or vehicle pack is bundled.

## Comparing existing evidence

Run `python3 docs/research/cayenne-oil-reset/tools/history_decoder.py` for a synthetic example. With private, authorized record data only, the optional arguments are quoted data hex, a known date in YYYY-MM-DD form and the odometer in km. Offsets start at zero after the service and identifier. The lists show independent candidates, which can overlap or match by coincidence. A date in a stored record cannot establish the date order in a separate command.

Use the [oil history search](../../OIL_HISTORY_SEARCH.md) for trace comparisons. An independent oil-only before/after observation on the same cluster must show the expected oil change with both inspections unchanged. A positive acknowledgment, a missing record or one matching date cannot establish that.
