# Cayenne part-number experiment

2014 Cayenne S (958) · [#74](https://github.com/EternalLiquet/bamboobd2/issues/74) · [#82](https://github.com/EternalLiquet/bamboobd2/issues/82)

The operator chooses one fixed plan before confirming. The default two-route plan remains available. Changing the selection clears confirmation. Neither plan runs from a saved report, at startup or as a fallback.

| Selection | Private report ID | Target order | Maximum host vehicle requests |
| --- | --- | --- | --- |
| Both | `two-endpoint-f187-adapter-flow-control-v6` | A, then B only if A permits progress | 2 |
| B only | `single-endpoint-b-f187-adapter-flow-control-v7` | B alone | 1 |
| B service records | `cluster-service-records-host-flow-control-v8` | B alone | 5 reads, plus the frames under [v8](#v8-cluster-records-with-host-flow-control) |

The B-only plan narrows the existing experiment to the [stronger research lead](IDENTIFICATION_HISTORY.md#why-offer-route-b-alone). No route is assigned to a physical module.

## What changed

The owner’s v4 recordings showed two matching F187 first frames declaring 14 bytes. A v5 attempt received six payload bytes, waited for the adapter prompt, then issued a manual flow-control request and received `NO DATA`. Two runs described in #74 put the delay between first-frame reception and host continuation near 0.5 seconds. The earlier [handoff](PR65_HANDOFF.md) records the v5 timing and the pending response seen in v4.

The ECU may have stopped waiting. Adapter behavior, routing and receive filtering remain possible causes. Host timestamps establish neither the ECU deadline nor CAN delivery. Version 6 configures the adapter to respond directly, so the host can collect the reply in **one exchange** without interrupting a busy interpreter. A rejected setup ends the attempt. There is no fallback to manual flow control.

| Route | Request and FC header | Reply filter | Evidence |
| --- | --- | --- | --- |
| A | `729` | `793` | Partial positive reply. A clock is one unverified alternative. |
| B | `714` | `77E` | Partial positive reply. Related Porsche evidence supports a cluster hypothesis only. |

The [historical route source](https://github.com/dspl1236/PCM-Forge/blob/main/research/SERVICE_RESET_RESEARCH.md) was inspected at blob `989a3871a4df2307b492d9d29416f791499c4a2f`. An [independent parts listing](https://www.laglobalparts.com/Catalog/Details/34574?categoryID=773&product=2011-2018-Porsche-Cayenne-Stopwatch-Clock-Watch-7P5919204H-OEM-A1) identifies the cited `7P5919204H` as a dashboard clock. Neither that reference nor matching part numbers would establish module identity, a maintenance read or a service reset.

## Exact review contract

Assume normal 11-bit ISO-TP at 500 kbit/s. On a separate, exclusively owned live connection, drain startup data for at most two seconds. Require a standalone prompt or 250 ms of quiet after complete lines. Stop on a partial line, malformed input or disconnect. Write each command with a carriage return, one at a time. Require an `OK` and prompt for every setup command except `ATI`, which must return an identification string and prompt.

Both plans require one recognizable ELM327 version banner after the optional echo. For example, `ELM327 v1.5` passes. The check accepts one or two digits per version component, with an optional single revision letter. Extra lines, alerts, bare acknowledgments and unfamiliar banners stop the attempt at `ATI`, before any vehicle request. A different adapter may use a legitimate format that this check cannot recognize. The rehearsal placeholder is accepted only on the synthetic path.

[Elm Electronics ELM327DSL, p. 19](https://elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf#page=19) describes the product ID response. [Page 92](https://elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf#page=92) documents `LV RESET` as a reset alert. Confidence is high for this reference device. The format check is an app policy. Compatible devices can imitate a banner, and a restart can produce the same text. A version string cannot establish firmware, uninterrupted setup or flow-control behavior.

Shared setup, in order

```text
ATPC
ATD
ATM0
ATI
ATE0
ATL0
ATS1
ATH1
ATD0
ATR1
ATAT0
ATST7D
ATTP6
ATCAF0
ATCFC0
ATCEA
ATAL
```

For **B only**, run the shared setup, then the B column starting at **Set header**. Omit A and the transition row entirely. That gives 17 shared setup commands, seven B configuration commands and one read at most. For **Both**, use A and then the B transition and configuration if allowed.

| Step | A | B |
| --- | --- | --- |
| Before changing routes | Shared setup above | Wait at least 1 second after A finishes, then `ATCFC0`, `ATPC`, `ATCAF0`, `ATCEA`, `ATAL` |
| Set header, then receive filter | `ATSH729`, `ATCRA793` | `ATSH714`, `ATCRA77E` |
| Set flow-control header, data and mode | `ATFCSH729`, `ATFCSD30020A`, `ATFCSM1` | `ATFCSH714`, `ATFCSD30020A`, `ATFCSM1` |
| Enable automatic flow control and bypass protocol validation | `ATCFC1`, `ATBI` | `ATCFC1`, `ATBI` |
| Read F187 once | `0322F18700000000` | `0322F18700000000` |

**Traffic limit.** The host sends at most one vehicle request on B only, or two on Both. It never writes a manual continuation. The adapter can generate a `30 02 0A` flow-control response (continue, block size two, 10 ms minimum separation, adapter padding) for **every accepted first frame**, even before the host checks its service, identifier or length. One such response is expected for each normal 14-byte transfer. Repeated or unexpected first frames could elicit more. The host cannot count or cap those transmissions or controller retransmissions. Closing the socket cannot recall a response.

**Protocol basis.** [Elm Electronics ELM327DSL](https://elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf), pp. 14–15, 18 and 62–63, documents independent formatting and flow control, mode 1 header and data configuration, and the response to every first frame. See [Linux ISO-TP](https://docs.kernel.org/networking/iso15765-2.html) for block size and separation. [Veepeak](https://veepeak.com/products/obdcheck-ble) advertises v1.4 compatibility. Its actual implementation of this combination remains unknown, even if the setup returns `OK`. A firmware string alone cannot verify those features.

## v8: cluster records with host flow control

Added 2026-12-29. Everything outside this section describes v6 and v7. Not yet run on a vehicle.

**Why host flow control.** Two explanations fit the six-byte replies:

- The scanner holds each reply until `ATST` expires. At `ATST7D` (500 ms) that matches the roughly 517 ms before v5 sent its continuation. v8 uses `ATST19` (100 ms).
- Some v1.5 clones accept `ATFCSM1` and then send no flow control, which leaves exactly the first six bytes ([owis-android 2793d9f, elm_bus.h](https://github.com/brstic/owis-android/blob/2793d9f45acd8cb2b34812193397c596a6fcc78d/app/src/main/cpp/elm_bus.h)). v8 sends no `ATFC*` command.

A Veepeak OBDCheck BLE has carried host-built multi-frame messages on a Toyota ([tpms-relearn d8c9741](https://github.com/roosht3/tpms-relearn/blob/d8c9741e9319d03403c02e66b789f9a0814f54ad/docs/protocol.md)). High confidence for that report. The owner's firmware and this car may differ.

**What it sends.** Shared setup with `ATST19`, then `ATSH714`, `ATCRA77E`, `ATBI`, then only these frames:

| Frame | When | Limit |
| --- | --- | --- |
| `0322F18700000000` | First | Once |
| `0322035100000000` to `0322035400000000` | Only after a complete part number starting with `7P5920` | Once each |
| `30000A0000000000` (flow control, 10 ms separation) | After a valid first frame | Once per read |
| `023E800000000000` (Tester Present, reply suppressed) | After "response pending", to keep the scanner listening | 20 per run, none once 5 s have passed since the read |

No session change, security access, write, routine, retry or identifier search exists in this plan. `ClusterReadSession` is the only source of its vehicle frames.

**Why these records.** [OWIS ed27a98, line 30](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/SERVICE_FUNCTIONS_970.md#L30) lists `0351` to `0354` as service counters of the Panamera 970 cluster at 714/77E. High confidence for that statement, unverified for the 92A. Competing explanations for any reply: another meaning, another layout, or an unrelated record with the same number.

**Stop rules.** NO DATA, an unexpected responder, a broken sequence, an announced length outside 8 to 128 bytes or an incomplete transfer ends the run. Rejections 11 and 31 are recorded and the next record follows. Any other rejection ends the run. A short scanner wait can miss a late reply. The run then stops as inconclusive.

**Using the result.** Compare the bytes with the date and mileage of a known past oil service. A match in one record would support a shared layout and show the date order. It would not verify a reset.

## Acceptance and stop conditions

These rules apply to v6 and v7.


- Use the expected responder only. A matching first frame must have eight CAN data bytes, announce exactly 14 payload bytes and start with `62 F1 87`. Retain the first six bytes, then seven from `21` and the last byte from `22`. Ignore only final padding. Require the prompt. Reject missing, conflicting, extra, out-of-order, unsolicited or truncated frames. Stop on incomplete transfer and preserve the received count. A positive single-frame response stops the run as an unexpected short reply. Only a full 14-byte transfer can show a part number.
- Keep the two-second exchange deadline including the write. A matching response-pending negative can extend the deadline to five seconds from the original request. Repeated pending messages cannot restart it. Keep the 60-second overall limit, 10-second connection bound, 64 KiB transcript and 256 received lines.
- An initial `NO DATA`, coherent negative 11 or 31, or pending-only reply ending at a prompt can permit route B after A in the two-route plan. There is never another target after B. A first frame followed by silence, a prompt or `NO DATA` without the remaining bytes stops the run. Reject other denials or mismatched services. Never retry, probe another identifier, start a diagnostic session, request security access or send cleanup on cancellation.
- Keep host request times, received chunks and the plan identifier in private reports. Any adapter-generated response is inferred. Synthetic runs exercise the parser and socket lifecycle only. Successful multipart delivery through the actual Veepeak still requires an owner capture.

## Saved evidence

[Identification history](IDENTIFICATION_HISTORY.md) reviews previous attempts offline. A v7 report includes B alone. The omitted A is neither a negative reply nor a failed attempt. The same strict response checks apply to both plans.

## Operation and recovery

The [Porsche capability](VEHICLE_STARTUP.md) requires make evidence or explicit manual selection and a confirmed 92A profile. The owner reviews the exact plan and starts it explicitly under the [live-test conditions](LIVE_TEST_GATE.md). Stop, backgrounding or cancellation closes the socket. Imported recordings cannot run this experiment. Exports remain explicit and private by default.

After any attempted command the persisted power-cycle guard blocks reuse until acknowledgment, including across process death. Only a confirmed zero-write attempt can clear the guard on closure. Normal discovery independently [restores the generic adapter setup](PROTOCOL.md) on reconnection. The guard and successful setup replies do not prove the adapter restored its state.
