# Cayenne 958 oil-service reset: findings, 2026-12-29

**Result.** The reset is very probably UDS routine 0450 on the instrument cluster at 714/77E, with selector 04 for oil
and a three-byte date. This is published for the Panamera 970. Four sources tie the 970 and 958 clusters together,
and OWIS's coverage table shows the 92A has the same kind of routine. The 92A's own ID was not found in print.

1. **Overlooked source.** BambooBD2's notes say OWIS excludes vehicle data. Its data packs are excluded, but its
   service-function document and test file contain the cluster address, routine, selector and record IDs (E1, E2).
2. **Oil is separate by a selector bit.** This matches the three histories in the 2012 report and the X431 screens,
   and Abrites' "Oil" and "Main and Interim" options (E8).
3. **The PCM-Forge failure is explained.** It addressed 729, the clock. A positive reply there says nothing about the
   cluster. Its published data IDs are not real identifiers (E15).
4. **The Veepeak looks sufficient.** The reset is 8 bytes, one more than an ELM327 sends by itself, but the same adapter
   model has completed a 34-byte write with host-built frames (E10). OWIS's own app refuses this case on plain ELM327s.
5. **The 6-byte replies have a likely cause.** Automatic flow control silently does nothing on some v1.5 clones (E11),
   and the manual attempt waited 517 ms because of the ATST setting (E12).

**Not established:** routine ID, layout and security needs on a 92A; date order; layout of 0351-0354.
**Provenance:** OWIS says its IDs come from Porsche's diagnostic database. Only these few facts are recorded here.

See PROTOCOL.md, EVIDENCE.md, HYPOTHESES.md, DEAD_ENDS.md, RESUME.md.
