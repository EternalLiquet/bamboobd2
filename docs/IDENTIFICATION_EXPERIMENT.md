# Cayenne part-number experiment

2014 Cayenne S (958) · [#74](https://github.com/EternalLiquet/bamboobd2/issues/74) · [#82](https://github.com/EternalLiquet/bamboobd2/issues/82)

The operator chooses one fixed plan before confirming. The default two-route plan remains available. Changing the selection clears confirmation. No plan runs from a saved report, at startup or as a fallback.

| Selection | Private report ID | Target order | Maximum host vehicle requests |
| --- | --- | --- | --- |
| Both | `two-endpoint-f187-adapter-flow-control-v6` | A, then B only if A permits progress | 2 |
| B only | `single-endpoint-b-f187-adapter-flow-control-v7` | B alone | 1 |
| B only · app flow control | `single-endpoint-b-f187-host-flow-control-v9` | B alone | 1 read and at most 1 conditional continuation |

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

All plans require one recognizable ELM327 version banner after the optional echo. For example, `ELM327 v1.5` passes. The check accepts one or two digits per version component, with an optional single revision letter. Extra lines, alerts, bare acknowledgments and unfamiliar banners stop the attempt at `ATI`, before any vehicle request. A different adapter may use a legitimate format that this check cannot recognize. The rehearsal placeholder is accepted only on the synthetic path.

[Elm Electronics ELM327DSL, p. 19](https://elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf#page=19) describes the product ID response. [Page 92](https://elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf#page=92) documents `LV RESET` as a reset alert. Confidence is high for this reference device. The format check is an app policy. Compatible devices can imitate a banner, and a restart can produce the same text. A version string cannot establish firmware, uninterrupted setup or flow-control behavior.

Setup for v6 and v7, in order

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

**Traffic limit for v6 and v7.** The host sends at most one vehicle request on B only, or two on Both. It never writes a manual continuation. The adapter can generate a `30 02 0A` flow-control response (continue, block size two, 10 ms minimum separation, adapter padding) for **every accepted first frame**, even before the host checks its service, identifier or length. One such response is expected for each normal 14-byte transfer. Repeated or unexpected first frames could elicit more. The host cannot count or cap those transmissions or controller retransmissions. Closing the socket cannot recall a response.

**Protocol basis.** [Elm Electronics ELM327DSL](https://elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf), pp. 14–15, 18 and 62–63, documents independent formatting and flow control, mode 1 header and data configuration, and the response to every first frame. See [Linux ISO-TP](https://docs.kernel.org/networking/iso15765-2.html) for block size and separation. [Veepeak](https://veepeak.com/products/obdcheck-ble) advertises v1.4 compatibility. Its actual implementation of this combination remains unknown, even if the setup returns `OK`. A firmware string alone cannot verify those features.

## B with app flow control (v9)

[Issue #104](https://github.com/EternalLiquet/bamboobd2/issues/104) tests one explanation for the six-byte replies. If the scanner holds its prompt until the configured wait expires, asking for 100 ms instead of 500 ms could let the host request the rest of the part number sooner. Neither the adapter delay nor the ECU deadline is known. The [source comparison](research/cayenne-oil-reset/RESEARCH.md) covers other explanations.

Select **B only · app flow control** separately. This option uses the same preflight and shared setup through `ATAL`, replacing `ATST7D` with `ATST19`. It leaves `ATCFC0` in place and configures `ATSH714`, `ATCRA77E` and `ATBI`. The scanner’s actual behavior is unverified.

1. Attempt the existing `0322F18700000000` once. Require a complete eight-byte first frame from 77E announcing exactly 14 bytes with the matching positive service and identifier. Wait for the prompt.
2. Only then attempt the [v5 continuation](PR65_HANDOFF.md) `30020A0000000000` once, requesting two frames with 10 ms separation. Require 21 then 22 and a clean final prompt. Ignore only final padding.
3. Stop on a mismatch, extra or missing data, rejection, pending without a final reply before the prompt, timeout or cancellation. No polling, retry, fallback or service reads. Each exchange includes the write and has a two-second deadline. The 60-second overall limit, 64 KiB and 256-line limits, closure and power-cycle guard still apply.

A complete transfer gives reported text if printable. Module identity still needs an independent match. Software tests use constructed replies and simulated sockets.

## Offline service record model (v8)

The separate `cluster-service-records-host-flow-control-v8` model runs on a fake transport. It can model four [Panamera counter candidates](research/cayenne-oil-reset/RESEARCH.md) after a complete F187 reply matching the synthetic scenario. The parser handles records up to 128 bytes and skips an out-of-range record (31). Other rejections stop the sequence. The Android picker, connection owner and live entry point exclude this model. No part-number prefix enables service reads.

## Acceptance and stop conditions

These rules apply to v6 and v7.


- Use the expected responder only. A matching first frame must have eight CAN data bytes, announce exactly 14 payload bytes and start with `62 F1 87`. Retain the first six bytes, then seven from `21` and the last byte from `22`. Ignore only final padding. Require the prompt. Reject missing, conflicting, extra, out-of-order, unsolicited or truncated frames. Stop on incomplete transfer and preserve the received count. A positive single-frame response stops the run as an unexpected short reply. Only a full 14-byte transfer can show a part number.
- Keep the two-second exchange deadline including the write. A matching response-pending negative can extend the deadline to five seconds from the original request. Repeated pending messages cannot restart it. Keep the 60-second overall limit, 10-second connection bound, 64 KiB transcript and 256 received lines.
- An initial `NO DATA`, coherent negative 11 or 31, or pending-only reply ending at a prompt can permit route B after A in the two-route plan. There is never another target after B. A first frame followed by silence, a prompt or `NO DATA` without the remaining bytes stops the run. Reject other denials or mismatched services. Never retry, probe another identifier, start a diagnostic session, request security access or send cleanup on cancellation.
- Keep host request times, received chunks and the plan identifier in private reports. Any adapter-generated response is inferred. Synthetic runs exercise the parser and socket lifecycle only. Successful multipart delivery through the actual Veepeak still requires an owner capture.

## Saved evidence

[Identification history](IDENTIFICATION_HISTORY.md) reviews previous attempts offline. Reports for v7 and v9 include B alone. The omitted A is neither a negative reply nor a failed attempt. The archive checks each plan against its own sequence.

## Operation and recovery

The [Porsche capability](VEHICLE_STARTUP.md) requires make evidence or explicit manual selection and a confirmed 92A profile. The owner reviews the exact plan and starts it explicitly under the [live-test conditions](LIVE_TEST_GATE.md). Stop, backgrounding or cancellation closes the socket. Imported recordings cannot run this experiment. Exports remain explicit and private by default.

After any attempted command the persisted power-cycle guard blocks reuse until acknowledgment, including across process death. Only a confirmed zero-write attempt can clear the guard on closure. Normal discovery independently [restores the generic adapter setup](PROTOCOL.md) on reconnection. The guard and successful setup replies do not prove the adapter restored its state.
