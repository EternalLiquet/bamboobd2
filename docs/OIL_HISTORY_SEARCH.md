# Locate last oil-change fields in existing records

Use this when you have a sanitized, already recorded read excerpt **and** an independent record of the last oil change as reported by that cluster. The search does not need a field identifier in advance. It tests which parts of the recorded replies could encode the mileage and date. It never contacts a vehicle or turns a match into a command.

## Run the constructed case

From the repository root, using the existing Gradle setup:

```sh
./gradlew --offline -q -p core offlineDiagnostics -Pmode=oil-history \
  -Pinput="$PWD/core/src/test/resources/fixtures/oil-history-v1.txt"
```

This assumes cached build dependencies. The [input](../core/src/test/resources/fixtures/oil-history-v1.txt) is invented from scratch. Its SHA-256 is `3ddc6f7db986ee4bf6590837cae63506e1b5d274947272fc7fe63e514d4fa785`. The two source hashes inside are placeholders. The [expected report](../core/src/test/resources/fixtures/oil-history-v1.expected) locates a three-byte km value in one response and a three-byte date in another. Their order reverses between samples. Neither the route nor any bytes in this example are a Porsche definition.

## Prepare an offline comparison

Keep originals immutable and private. Work with authorized, sanitized excerpts outside the repository. Do not use VINs, names, private vehicle logs, diagnostic databases or security exchanges. Do not open a write wizard to gather evidence. An existing F187 identification report alone cannot supply oil history.

Copy the example format into one local text file. For each observation in chronological order, include:

1. `sample`, vehicle alias, exact cluster/software alias and SHA-256 of the original recording. Separate tokens with single spaces. Use 1–16 ASCII letters, digits, underscores or hyphens per alias. Use a new alias if the hardware or software is different. Aliases and distinct original hashes are operator assertions which the tool cannot authenticate.
2. Three lines in order, starting with `oil`, `intermediate` and `main`. Each takes the last-service odometer in whole **km** (1–9,999,999) and calendar date `YYYY-MM-DD` (2000–2099). Use exact historical data, never the current odometer, a rounded mile conversion, a configured interval or a countdown. If an inspection record is missing, write `intermediate unknown` or `main unknown`. An oil record is required.
3. Either the CAN excerpt format below or the desktop or Android OWIS v1 header, one configured route and complete read pairs copied from a sanitized excerpt. Use the original space-separated uppercase byte format. Only link 0 with two distinct three-digit 11-bit IDs is modeled. Include only complete, unambiguous single-identifier reads with their single positive answer. Do not remove conflicting replies or incomplete attempts to make an excerpt pass. OWIS provides assembled messages, with no ISO-TP headers.

Supply that file's absolute path as `-Pinput`. Maximum 2 MB, 40,000 lines, 1–8 observations, 1–64 distinct reads per observation, 256 bytes per reply. One line per record without blank separators. The importer rejects mixed identities or routes, repeated original digests, identical repeated read sets, extra replies, mismatched echoes and other services. On the selected route it accepts only the existing modeled shapes for 21 and 22, excluding F1xx identifiers. This does not establish a protocol, a complete bus transfer, or the physical responder. The configured route, read keys, offsets and line numbers in the report are local evidence. Review before sharing.

## Use an existing CAN recording instead of OWIS

An independent recording can come from a different tool. The [second invented input](../core/src/test/resources/fixtures/oil-can-v1.txt) and [golden report](../core/src/test/resources/fixtures/oil-can-v1.expected) exercise this path. Use the same command with `oil-can-v1.txt`. The example input SHA-256 is `2494e3f3c228a8f123af8e0b0e6f64e153c5dcd52bbd2dafc8f5fb4431c158a0`. Its first reply spans lines 8–11, including a recorded flow-control frame and unrelated traffic. The second fits in line 13. Only the assembled response contributes to an offset.

For each already authorized, sanitized excerpt, keep the same sample and history lines. Use `# candump`, then `@ TX RX 0` with the three-digit tester and responder identifiers supplied from independent context. Append the original compact records in order. One sample can use this format and another OWIS. Never count two exports of the same session as separate observations.

- Use one interface, nondecreasing timestamps in seconds with six fractional digits, uppercase three-digit classic CAN IDs, a single # and zero to eight data bytes in compact uppercase hex. No optional direction suffixes, CAN FD, remote requests, extended IDs, drop notices or blank lines. Valid traffic outside the selected pair is ignored. An unexpected frame on either selected ID stops the search.
- Only single-frame reads are accepted. For multi-frame replies the excerpt must include the first frame, a continue-to-send frame from the tester ID, all numbered segments and another control at each finite block boundary. No waiting, negative or incomplete exchanges. The shared framing parser strips padding and verifies segmentation. Do not omit dropped traffic, failures or intervening operations to construct a match.
- A line range spans the first and last response frames in the supplied file. A valid sequence does not authenticate a sender or prove there was no loss. Timestamp order is checked, not compliance with separation times, timeout limits or bus speed. No inference is made about the ability to send a longer request.

Format checked 2026-12-29 against can-utils [timestamp](https://github.com/linux-can/can-utils/blob/29a478bf414dc04a4b1ef6ef932cd27be7684f66/candump.c#L232-L246), [log writer](https://github.com/linux-can/can-utils/blob/29a478bf414dc04a4b1ef6ef932cd27be7684f66/candump.c#L861-L873) and [frame formatter](https://github.com/linux-can/can-utils/blob/29a478bf414dc04a4b1ef6ef932cd27be7684f66/lib.c#L362-L425) at 29a478b (GPL-2.0-only OR BSD-3-Clause). See [Linux ISO-TP transport and flow control](https://docs.kernel.org/networking/iso15765-2.html) and the existing [framing sources](PROTOCOL.md). High confidence in the supported log subset and generic framing rules. This is an independent implementation with no imported code or real captures. Interleaved unrelated diagnostics and incorrect route selection remain competing explanations.

## Interpret the results

- The search considers every data offset after the echo. It requires the same identifier, response length, offset and encoding throughout. Mileage hypotheses use unsigned 2–4 byte integers in both byte orders with 1, 10 or 100 km per count, excluding all-ones values. Dates try three-byte YMD or DMY with year since 2000 in binary or packed decimal, plus binary YMD with a big-endian full year and its reverse. These are deliberately limited hypotheses. More than 256 hits for either field stops the search.
- Offsets start at zero in the assembled response including service and echoed identifier. Line numbers start at one in the supplied text. Fields in one reply must not overlap. Combinations across replies are possible, without proof the values were sampled at the same instant. Multiple combinations remain ambiguous. Zero can mean a different representation, a different route, a missing read or a value calculated inside the tool.
- The change summary describes the independent observations only. It requires date and mileage to advance together, permitting identical intervening observations. It reports missing inspection history and changes to either inspection separately. Even one match across several files could be an odometer or another coincident field. An unchanged pair of reported inspection records does not prove unchanged settings. No result verifies an oil reset.

## Source comparison, 2026-12-29

[Abrites Diagnostics for Porsche v3.1 §3.4.1.2](https://abrites.com/media/user_manuals/html/abrites-diagnostics-for-porsche-user-manual/index.html?v=1661372838), [history](https://wiki.abrites.com/_files/assets/porsche-p37-1.png) and [settings](https://wiki.abrites.com/_files/assets/porsche-p38-1.png) show last-service mileage/date separately from configured distance/days. High confidence about the vendor display for the shared Cayenne 2011+ and Panamera section. The screens occur in write workflows. Their origin, wire encoding and applicability to an exact 2014 S are unknown. No screenshots, definitions or data copied.

OWIS desktop at [ed27a98](https://github.com/brstic/owis/tree/ed27a98875f1ab39a393dd842907dea39724332e) is MIT-licensed software. Its [coverage](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/COVERAGE.md#L23-L31) lists oil and service jobs for E2. The [rules](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/tools/jobs.py#L28-L41) match function names at data build time. The public distribution [excludes vehicle data](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/README.md#L197-L203). The parser is a new implementation of the [writer's text format](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/src/trace.h#L1-L30). High confidence about the format. The [bus tap](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/src/bus.h#L22-L32) records transmit intent before delivery and received payloads after processing (lines 55–63). It lacks independent wire timing and adapter flow-control evidence.

The maintained [Android recorder](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/app/src/main/cpp/owis_jni.cpp#L563-L570) uses the [same v1 writer](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/app/src/main/cpp/engine/trace.h#L1-L30) at 2793d9f (MIT). Its [plain ELM path](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/README.md#L103-L109) limits outgoing requests to seven bytes. A longer reply alone tells us nothing about longer requests. [Veepeak](https://veepeak.com/products/obdcheck-ble) excludes maintenance resets from advertised support. Neither fact establishes the exact E2 oil job length or proves what this adapter can deliver.

The next discriminating evidence is an independent, same-variant excerpt where oil history differs from both inspection histories and current odometer. Test surviving offsets against a held-out observation with known values. No vehicle routine, live read or diagnostic request is authorized by this search.
