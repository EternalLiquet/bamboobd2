# Review a saved Cayenne attempt

Open **On this device → Identification history** without a scanner. Select a saved time to inspect an attempt. This reads an existing private file. It cannot open a socket, replay commands, alter the reuse guard, associate the report with a current vehicle or unlock a service. No new permission is needed.

## Reading the evidence

- **Setup** checks the recorded command order against [the v6 plan](IDENTIFICATION_EXPERIMENT.md) and parses each acknowledgment. A missing or rejected setup reply stops interpretation at that step. An acknowledgment alone cannot establish automatic flow control.
- **Reply** is per route. A is 729 → 793. B is 714 → 77E. The read uses the same frame validation as the live experiment. Six bytes identify a first fragment. Thirteen are still incomplete. A number is shown only after the matching 14 bytes arrive in order, the prompt settles and the value is printable. The route’s byte toggle reveals the assembled private payload in hex, including partial results. A missing prompt can leave all 14 bytes recorded without a usable number. A negative response or NO DATA is distinct from a route never attempted.
- **Time** runs from the host recording its attempt until the last chunk recorded for that read. It includes host and adapter work. It cannot establish on-bus timing or the number of adapter-generated messages.
- **Reference** compares one manually entered number with the complete reported text. Case and common separators (spaces, periods and hyphens) are ignored. The comparison does not persist input, infer a variant or treat prefixes as matches. Use the same identifier type from a lawful independent source. Parts interchange, replacements, software revisions and different naming systems can all explain discrepancies.
- **Older attempts** retain the narrow v5 manual-continuation interpretation when the first frame, NO DATA and both prompts are recorded. Other legacy attempts do not gain a v6 interpretation.

The archive reads only UUID-named attempts. The latest-report copy does not add a second row. The index shows up to 50 entries from at most 4,096 directory entries, using file modification times. A selected file is limited to 2 MB and the exchange transcript to 64 KiB. Corrupt or unrecognized records remain untouched. The archive does not authenticate a file. Keep raw reports private.

## Research record · 2026-12-29

The following public references informed the interpretation. No third-party source code, diagnostic database or vehicle capture is bundled.

| Evidence | What it supports | What remains open |
| --- | --- | --- |
| [Flat Six, 46995c6, lines 53–71](https://github.com/dmitry-grechko/flat-six/blob/46995c6ea21076fc6504c031e9275cccb6ea0553/lib/obd/uds-modules.ts#L53-L71), [MIT for code](https://github.com/dmitry-grechko/flat-six/blob/46995c6ea21076fc6504c031e9275cccb6ea0553/LICENSE) | The author reports cluster evidence on 714 → 77E on a Porsche **981**, with the function at 729 → 793 unresolved. This is a second reason to investigate B alongside the prior Golf analogy. | Low confidence for the 92A. A different gateway or module assignment could explain either route. No other request is added. |
| [python-udsoncan, 2af93f3, lines 30–46](https://github.com/pylessard/python-udsoncan/blob/2af93f373c44cd78cc62f7e7488d240bc0128729/udsoncan/common/dids.py#L30-L46), [MIT](https://github.com/pylessard/python-udsoncan/blob/2af93f373c44cd78cc62f7e7488d240bc0128729/LICENSE.txt) | The UDS library distinguishes the manufacturer's spare part number from hardware number, software version and system name. High confidence for this library's interpretation. | The response shape alone does not establish which protocol this ECU uses or what its part number represents. |
| [Wolf Auto Parts, PS116159](https://wolfautoparts.com/parts/instrument-cluster-speedometer-7p5920901be-ps116159/) and [das77auto, 2013–14 cluster](https://das77auto.com/products/2013-2014-porsche-cayenne-958-speedometer-instrument-cluster-gauge-7p5920901bb), public catalog listings | A 2014 4.8 L cluster listing pairs 7P5920901BE and 95864123627. Another lists 7P5920901BB. Medium confidence as assembly references only. | Catalog or interchange numbers may differ from an installed unit's diagnostic response. Neither is a lookup rule. A shared prefix is insufficient. |
| [owis-android, 2793d9f, lines 6–10](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/app/src/main/cpp/elm_bus.h#L6-L10), [MIT](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/LICENSE) | The author describes mode 1 acknowledgment without multipart delivery on another platform. This is a useful failure hypothesis. | Low confidence for the Veepeak. Filtering, timing and routing are competing explanations. Even a full reply proves only the observed transfer. |

The next discriminating evidence is a complete reply paired with an independent cluster identification for the **same** module and variant. A separate, documented service field and comparison against the displayed value are still needed. No oil or inspection definition is inferred.
