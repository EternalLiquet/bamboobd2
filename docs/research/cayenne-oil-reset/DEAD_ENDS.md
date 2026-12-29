# Dead ends

- Data IDs 0156, 0D17, 0D18 (PCM-Forge): decimal label numbers turned into hex. Do not use.
- Routines 0203, 0400, 0402, 0404 on 729/793: addressed to the clock. Do not use.
- Head-unit route (BAP/CDEF, CAN 490/491): internal bus, Porsche unit lacks the function.
- VCDS channels IDE00342 / 03351 / 03352: Touareg labels, not wire IDs.
- Public code search for `31 01 04 50`, 7P5920 and the German labels: only OWIS and one fork match.
- Generic web search for the routine ID or a 958 trace: nothing beyond vendor instructions.
- OBDb Cayenne: no cluster commands for 2011-2017.
- OWIS vehicle data packs: not distributed, not sought. Building one needs a PIWIS installation.
- Offline ELM/ISO-TP reset simulation and the OWIS emulator tests: **not run**, blocked by the session's safety check.
  No simulated result is claimed anywhere in these files.
