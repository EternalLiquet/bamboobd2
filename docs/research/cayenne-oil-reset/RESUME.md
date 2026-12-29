# Resume here

**Where it stands:** candidate reset found (PROTOCOL.md). Two facts still separate it from a safe attempt on the
owner's 92A: that it shares the 970 map, and the date byte order. Both can be settled with reads only.

## App update: the commit before these notes on this branch
Based on BambooBD2 master 2242d89. Adds plan v8: app-sent flow control after a 100 ms scanner wait, F187 on 714/77E,
then reads of 0351-0354 only if the number starts with 7P5920. No reset, write, session change or security access.

Checked here: 57 core experiment tests pass (12 new), using Kotlin 2.0.21 and hand-written stand-ins for the
serialization plugin and coroutine test library. Five deliberate code breakages were each caught.
**Not checked: the Gradle build, Android screen, lint, the other test suites, or any vehicle or adapter.**

## Next actions, in order
1. Run both check commands in docs/BUILD.md on this branch. Fix anything the real build finds.
2. Owner runs "B service records" once: parked, ignition on, engine off, stable power. Save the private report.
3. Decode 0351-0354 against a known past oil date and km with tools/history_decoder.py.
   - Match: supports the shared 970 layout and gives the date order.
   - Rejected (11/31) or no match: the 970 map does not carry over. Do not try the reset.
   - Rejected (7F/7E): needs another session, which is a separate decision.
   - "Pending" or NO DATA: timing is still open. A longer scanner wait trades against the flow-control deadline.
4. Only after a match: owner decides on one oil-only reset attempt, then the four checks in PROTOCOL.md.

Issue #58/#74 comments still need reading.

## Continuation prompt
> Read RESUME.md, PROTOCOL.md and EVIDENCE.md in this folder. Here is the v8 private report and my last oil service
> date and km. Decode 0351-0354, test the shared-layout hypothesis, and say whether a reset attempt is justified.
