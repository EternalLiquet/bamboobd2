# Cayenne counter hypotheses: finite public-source follow-up

> Historical research delivered in [merged PR63](https://github.com/EternalLiquet/bamboobd2/pull/63). Its test counts and authorization statements describe that phase. Later [PR65](PR65_HANDOFF.md) adds a separate live identification attempt, without validating maintenance definitions.

Reviewed 2026-10-30 against repository base `c1a169b3c21aa8278034933a070e1b288c463619`. This supplements the [desktop checkpoint](CAYENNE_OFFLINE_RESEARCH_CHECKPOINT.md) and [maintenance evidence matrix](CAYENNE_MAINTENANCE_READ.md). No applicable maintenance request, response layout or read-only invocation was established. Vendor workflows distinguish prior-service dates and mileages from configured intervals. Their relationship to a displayed countdown still needs an applicable field definition.

## Scope and provenance

This pass inspected public vendor manuals and coverage tables, public schema/source files, a first-person owner discussion and Porsche-origin bulletin search results. No diagnostic database, capture tree, proprietary definitions or upstream implementation was copied. All numerical examples below are newly constructed, not observations from a car. Source links use the exact inspected URL; the review date above identifies when moving pages were inspected. The desktop note separately records its inspected Git blob identifiers.

Repository instructions, `PROJECT_STATUS.md`, `docs/SAFETY_AND_EVIDENCE.md`, `docs/WORKFLOW.md`, `docs/RESEARCH.md`, `docs/BUILD.md` and issue [#58](https://github.com/EternalLiquet/bamboobd2/issues/58) were inspected. The existing broad library survey was not repeated. The owner subsequently approved publication of this scoped research, code and status follow-up in [#62](https://github.com/EternalLiquet/bamboobd2/issues/62), resolving the earlier publication blocker. No merge or vehicle operation is authorized. No vehicle/adapter operation, new capture, write/reset, security access, VIN collection or address/identifier sweep occurred.

## Newly inspected primary evidence

| Source and locator | Observation and confidence | Limit or competing explanation |
| --- | --- | --- |
| [Abrites official Porsche manual](https://abrites.com/media/user_manuals/html/abrites-diagnostics-for-porsche-user-manual/index.html?v=1661372838), section 3.4.1.2, printed pp34 to 39 | For Cayenne 2011+, the vendor distinguishes oil, intermediate and main service. Its workflow displays prior-service mileage/date separately from configured distance/day intervals; country and distance units are selected. High confidence in the documented UI claim. | These screens belong to write/reset workflows. They do not establish a safe viewing sequence, raw encoding, direct countdown field, exact cluster variant or whether displayed quantities are reconstructed by the tool. Do not enter the wizard to obtain evidence. |
| [PoCOM exact 2014 Cayenne coverage](https://www.obdtester.com/pocom-diagnostic-coverage/porsche/cayenne/2014_958_e2), KOMBI and ENGINE rows | The page names VDO Instrument cluster 970/958 and reports 21 live-data and 407 configuration entries. It lists SDI8 (4.8l V8) and SDI8 (UDS) separately. High confidence in what the coverage table says. | Counts are not field definitions. The broad table includes several module families; it neither identifies this car's cluster nor selects its protocol. No public per-field link was exposed by the inspected cluster row. |
| [OBDb Cayenne catalog](https://raw.githubusercontent.com/OBDb/Porsche-Cayenne/main/signalsets/v3/default.json), inspected complete 124-line file | Contains oil-sensor quantities, but no service/inspection interval definition. Its oil-temperature entry explicitly leaves scaling unvalidated. High confidence for this inspected file only. | Oil level/temperature is not maintenance state. A repository model name or year filter cannot establish engine, market or cluster applicability. The desktop support-file findings remain separate upstream assertions, not an owner observation. |
| [OBDb public schema](https://raw.githubusercontent.com/OBDb/.schemas/main/signals.json), `commands`, `fmt`, `suggestedMetricEnum` | Separates request/receive metadata, diagnostic-level requirements, field width, byte order, signedness, scaling and null thresholds. It defines UI metrics for remaining days/distance. High confidence for schema structure. | A schema permits describing a field; it supplies no missing Cayenne definition. `dbgfilter` refers to the year-filter structure but lacks a sufficient behavioral explanation here; this pass does not infer support from it. No schema or code is imported. |
| [Ross-Tech Touareg 7P cluster documentation](https://wiki.ross-tech.com/wiki/index.php/VW_Touareg_(7P)_Instrument_Cluster), Service Reminder sections | Separates the oil reminder from inspection channels named for elapsed distance and elapsed time. High confidence for this vendor's Touareg documentation. | Related-platform evidence only. It does not validate a Porsche identifier, address, service, unit, payload or session. The article is a reset procedure, not an authorized read plan. |
| [Ross-Tech SRI documentation](https://wiki.ross-tech.com/wiki/index.php/SRI_Reset_Procedure), Special Notes | Describes regional fixed/flexible distinctions and separate inspection handling on some VW/Audi models. High confidence for the documented scope. | This suggests testing competing fixed/dynamic models, not applying either to the owner's Cayenne. Regional metadata and an applicable definition remain necessary. |
| [Original 2013 Cayenne V6 discussion](https://www.6speedonline.com/forums/cayenne-958/330525-reset-oil-indicator-without-diagnostic-tool.html), 2014-03-01 post 5 | A participant reports buying a generic VAG reset tool that did not work on their Porsche. Medium confidence as an unverified first-person report. | Tool model, target variant and failure details are absent. It rebuts automatic brand/platform compatibility assumptions, not manufacturer reads or ELM feasibility. It is not the target V8. |

The existing [Durametric matrix](https://www.durametric.com/modelfeaturematrixv6.aspx), 2011 to 2015 Cayenne section, was rechecked: it continues to support the cluster as a candidate access point and lists reset separately. This is vendor coverage, not an exact module identity. The VDO 970/958 cluster family is a candidate for further research, pending non-VIN part/HW/SW identification.

The finite OEM search found no applicable byte-level definition. The Porsche-origin [2019 bulletin index](https://static.nhtsa.gov/odi/tsbs/2019/MC-10168693-0001.pdf) includes an older 9PA premature-service-light title; that is neither a 958 definition nor the underlying bulletin. Results about 981/991, Macan or later Cayenne generations were not transferred. The model-specific [Rennlist Durametric thread](https://rennlist.com/forums/cayenne-958-2011-2018/894595-resetting-oil-service-interval-using-durametric.html) returned HTTP 403; search excerpts were treated only as a lead. No access bypass was attempted. Some Ross-Tech forum URLs rendered the forum index; their indexed excerpts were not promoted into technical evidence.

## Competing hypotheses and falsification

These hypotheses concern the meaning of a particular future field. Several representations could coexist in one module. Failing to locate a field does not falsify its existence.

| Hypothesis | Evidence for; evidence against or missing | Falsification using lawful existing evidence |
| --- | --- | --- |
| H1: a field directly encodes remaining distance/time | The desired display and public schema support this representation; no Cayenne field has been identified. | With fixed conditions and a documented unit/scale, a candidate increasing by the known elapsed amount contradicts a simple countdown. An applicable field definition can settle it directly. |
| H2: a field encodes elapsed distance/time; remaining is derived from a separate interval | The Touareg documentation makes this a concrete related-platform alternative. No Porsche transfer is established. | A candidate that decreases rather than increases with elapsed distance/time contradicts this simple model. The applicable interval must also be sourced; a nominal service schedule is not enough. |
| H3: a field is an absolute due-at odometer/time value | Constant anchors can produce changing countdowns. This is an analytical alternative, without direct target-field evidence. | A raw value changing with every unit of driving contradicts a constant anchor over that window. Date epoch, calendar conventions and rounding must be documented before applying the time case. |
| H4: a field is last-service mileage/date, combined with a configured interval | The Abrites distinction makes this a useful target-specific vendor-supported possibility. Its wire realization remains unknown. | Existing labelled prior-service data or an exact definition can distinguish this from H3. Constant bytes alone cannot: both hypotheses predict a stationary anchor. |
| H5: oil countdowns are adjusted dynamically while inspection uses fixed counters | Regional VW/Audi strategies show why fixed subtraction is not universal. No dynamic algorithm is established for this Cayenne. | An exact fixed-field definition can reject this hypothesis for that field. Short observations matching a straight line cannot prove fixed behavior or disprove dynamic behavior. |
| H6: the cluster is accessible through a read service supported by the owned adapter | Vendor cluster coverage and the desktop transmission fixture make further documentary research reasonable. Different modules/protocols, prerequisites and adapter features remain competing explanations. | An applicable route requiring unavailable adapter behavior or state-changing prerequisites defeats this route within current scope. A transmission fixture or another adapter's success cannot resolve it. |

Confidence in H1 through H5 as possible interpretations is distinct from confidence in target applicability: target applicability is unknown for all of them. H4 now has stronger vendor-level support than an entirely invented counter model. H6 remains conditional.

## Selected offline experiment and alternatives

The recommended deliverable is a small Kotlin/JUnit counter-hypothesis experiment confined to test sources. It evaluates a finite declared list of candidate interpretations against newly constructed observations. It returns every mathematical fit and explicit rejection reasons. It never ranks a plausible-looking fit, identifies an ECU, or emits a supported vehicle definition.

This choice follows the desktop proposal and uses existing dependencies. A prose-only ledger is cheaper but cannot execute the ambiguity examples. A new generic transport/identifier matcher would add scope while repeating framing work already delivered in #61. Importing a public schema or adding an ODX parser adds dependencies/data concerns without providing the missing field.

The experiment must demonstrate:

- A single observation cannot choose byte order, sign, scale or semantics merely because one number looks reasonable.
- A second observation can reject some hypotheses using declared changes in distance/time; constant anchors still leave due-at versus last-service ambiguous.
- Missing units, field width/category, inconsistent field identity, incorrect payload length or invalid byte values produce no interval result.
- All-ones bytes remain unresolved unless the synthetic candidate explicitly declares numeric versus unavailable meaning. Negative values are not automatically evidence of an overdue counter.
- Distance and time, and oil/intermediate/main categories, cannot be silently mixed. Unknown or related-platform-only applicability is preserved even when only one mathematical fit remains.

Example, entirely synthetic: at odometers 48,300 then 48,350, a prior-service anchor of 41,500 and configured distance of 15,000 yield 8,200 then 8,150 remaining. An absolute due anchor of 56,500 yields the same outputs. Matching these displayed numbers cannot distinguish the raw fields. These values are not a Porsche schedule. Time examples use an abstract day coordinate, never an inferred epoch or the host clock.

## Handoff and further evidence

This finite pass hands off the [small offline plan](superpowers/plans/2026-10-30-counter-hypotheses.md) for implementation and review. Remaining public documentary avenues can continue independently; exact model coverage, field labels, an applicable public definition or existing lawful non-VIN module identity can narrow them. That research does not require a new vehicle connection or a whole private export.

Before any production reader, the existing evidence matrix still requires exact variant applicability, route, service/session prerequisites, read-only sequence, field layout, units, unavailable/overdue behavior and separately authorized adapter validation. Mathematical agreement supplies none of those permissions or facts.

## Narrow transport follow-up, 2026-10-30

This additional pass examined the 958/970 cluster-family lead and specific public read-response parsers. It found a concrete reason to preserve KWP2000/UDS ambiguity, but no source binding the owner's cluster to either family. No original record inspected here linked an exact non-VIN target cluster identity to its diagnostic transport. No capture collection or database was acquired. The source files below were read, not executed or copied; moving-branch observations are dated to this pass.

| Primary source and locator | Finding and limit |
| --- | --- |
| [Abrites manual](https://abrites.com/media/user_manuals/html/abrites-diagnostics-for-porsche-user-manual/index.html?v=1661372838), sections 3.1.1 and 3.2, printed pp13 to 15 | The tool distinguishes CAN ISO TP, CAN UDS TP and KWP-over-TP variants, and describes a protocol column for connected units. It does not map the VDO 970/958 family to a particular choice. These are vendor UI labels, not a verified protocol stack or authorization to connect. |
| Scapy [KWP parser](https://raw.githubusercontent.com/secdev/scapy/master/scapy/contrib/automotive/kwp.py), `KWP_RDBI`, `KWP_RDBIPR`, `KWP_NR`; [UDS parser](https://raw.githubusercontent.com/secdev/scapy/master/scapy/contrib/automotive/uds.py), corresponding `UDS_` classes | Both parsers represent read service `0x22`, positive service `0x62` and a 16-bit echoed identifier. KWP models a single identifier; UDS models a list in the request. Both recognize the negative-response envelope and pending response, while some error labels differ: code `0x12` combines subfunction/format meanings in the KWP table but means subfunction-not-supported in the UDS table. This is primary implementation evidence, not a Porsche protocol identification or a complete standards comparison. |
| `ecu_diagnostics` [KWP read helper](https://raw.githubusercontent.com/rnd-ash/ecu_diagnostics/main/src/kwp2000/read_data_by_identifier.rs), `kwp_read_data_by_identifier`; [UDS read helper](https://raw.githubusercontent.com/rnd-ash/ecu_diagnostics/main/src/uds/read_write_data.rs), `uds_read_data_by_identifier` | The inspected KWP helper checks length and the echoed identifier before returning data. The inspected UDS helper checks length and strips the service/identifier prefix without comparing the identifier in that method. This difference is in those implementations, not proof that UDS permits mismatches or that the entire library lacks another check. The [KWP module documentation](https://raw.githubusercontent.com/rnd-ash/ecu_diagnostics/main/src/kwp2000/mod.rs) names other tested manufacturers and treats remaining manufacturers as untested. |
| `udsoncan` [ReadDataByIdentifier implementation](https://raw.githubusercontent.com/pylessard/python-udsoncan/master/udsoncan/services/ReadDataByIdentifier.py), `interpret_response` | Decoding relies on supplied identifier codec definitions and lengths; missing definitions and incomplete values are errors. Thus a recognized service and identifier prefix still do not define the remaining payload. This supplies no Cayenne codec or route. |

Confidence is high in these inspected source-code distinctions and remains unknown for the target protocol. Scapy's files carry GPL-2.0-only notices; `ecu_diagnostics`' [manifest](https://raw.githubusercontent.com/rnd-ash/ecu_diagnostics/main/Cargo.toml) declares GPL-3.0-only and version 0.107.5. No reuse or new dependency is proposed. Public snippets involving other modules, unspecific programming coverage or different generations were not used to identify the cluster.

The parser comparison supports this inference: a positive envelope compatible with both families cannot select one, even if its framing and identifier echo are correct. A decoder library's chosen class can supply a name that the bytes alone do not establish. An error label can likewise depend on the assumed family; retain the raw code and family uncertainty. Neither fact warrants a live protocol-discovery request.

No additional implementation is recommended during the current counter experiment. The repository already tests generic service/PID echo matching, incorrect lengths and malformed negative replies in `MalformedAndStatusTest`; the new experiment addresses counter semantics. A standalone protocol classifier without target evidence would add no vehicle knowledge. If a future bounded parser experiment is useful, its distinct assertions should be exact matching of both identifier bytes, definition-dependent payload length, and retention of both compatible protocol interpretations. It should use constructed payloads with symbolic field identities, without a vehicle address list, request generator or automatic protocol selection. That is a possible independent research experiment, not an extension silently added to the current plan.

The cluster route/read-service question remains open. Public documentary research can continue independently, especially where an exact module/software description or original sanitized record can distinguish tool configuration from observed protocol. This result introduces no new source-search stop condition.

## Local experiment result

The two test-source files, `CounterHypotheses.kt` and `CounterHypothesesTest.kt`, were implemented in local commit `7b891ba9a36be18021d8102638a035718a1fea32`. Twelve constructed cases pass; the full core check passes 157 tests, plus the existing core-purity, API compatibility/negative-control and transport-registry checks. Independent GPT-6.1 Sol extra-high review of that exact code commit found no changes required. Final branch validation is recorded separately in the cloud handoff.

The experiment preserves multiple fits for byte order, sign and scale, distinguishes declared changing-counter models, and retains constant-anchor ambiguity. It rejects missing metadata and undeclared all-ones interpretation. Its output cannot promote unknown applicability into Porsche support. No production source, Android behavior, request policy, dependency or CI configuration changed. No APK or vehicle result is claimed.


## New exact-92A lead checked 2026-12-29

The current [e-Scan Porsche coverage page](https://www.e-iscan.com/public/i3esp/spec/PORSCHE/PORSCHE%20DiagnosticService.html), version 2026.05, lists **Cayenne 958/92A (after 2011)** with an Oil Reset quick service. Its 958/92A section also lists the instrument cluster's **Service interval display - oil service**. This is useful exact-generation vendor coverage. It still supplies no request bytes, response layout, cluster software identity, field units, reset preconditions or proof that an ordinary ELM adapter can carry the exchange. It is a maintainer/vendor capability claim.

The public [PCM-Forge service-reset research](https://github.com/nirvananils/PCM-Forge/blob/c080dd8dd4d4a90179f5ba112aacc8a86795b20a/research/SERVICE_RESET_RESEARCH.md) reports a different, unverified experiment on a Cayenne 958. It says one route accepted an oil-reset routine while the oil counter did not clear, and says the actual cluster route remained unresolved. It identifies a candidate cluster role and a head-unit route, but does not provide a verified 2014 S V8 trace or a safe BambooBD2 request. I treated this as a route-exclusion warning, not a definition.

The [Ross-Tech UDS service-reset page](https://ross-tech.de/sri/) documents IDE00342 oil service and IDE03351/IDE03352 inspection channels for ASAM/UDS instrument clusters from roughly model year 2011/2012. That is related VW-family evidence. It does not establish that the Cayenne uses those channels, their values, or the same address. No related-platform identifier is promoted to BambooBD2.

The resulting capability gate records the exact 958/92A lead while retaining unavailable status until a non-VIN module identity, protocol and route, exact oil field definition, adapter behavior and an independent oil-only before/after observation are available.


## New related-Porsche PIWIS workflow lead checked 2026-12-29

A [Porsche Cars North America Technical Information bulletin](https://static.oemdtc.com/NHTSA-PDFs/SB-10055657-6984.pdf#page=7), dated April 15, 2014 (WE02 9), documents a PIWIS workflow that selects **Instrument cluster**, opens **Maintenance/repairs**, chooses **Write service interval**, and records separately labelled **Mileage of last customer service** and **Date of last customer service** values under **Major maintenance**, **Intermediate maintenance**, and **Oil change service**. However, the bulletin's applicability is **Boxster (981), Cayman (981), and 911 (991), model years 2012–2014**, not Cayenne 958/92A.

This is therefore related-Porsche workflow evidence only. It is a useful naming/shape lead for what a future Cayenne source might expose, but it does **not** establish that the 958/92A cluster stores these fields, that the same PIWIS path applies, or that any identifier/transport/session/payload is shared. It also documents a write/reset workflow, so BambooBD2 adds no request, write, or reset based on it. The exact Cayenne oil-only field, route, adapter behavior, and independent before/after proof remain unknown.

The next evidence target remains a same-variant 958/92A source or lawful sanitized trace that identifies the instrument-cluster route and independently maps oil-only last-service mileage/date, without transferring related-platform identifiers or conflating configured intervals with intermediate/main fields.



## New same-generation owner/forum cluster lead checked 2026-12-29

Two indexed public owner discussions add same-generation context without exposing a wire definition:

- [Rennlist Cayenne Coding, page 22](https://rennlist.com/forums/cayenne-958-2011-2018/1160705-cayenne-coding-the-ultimate-guide-and-discussion-22.html) is an owner report for the Cayenne 958 generation describing the **Instrument Cluster** service-interval pages. The indexed excerpt names an annual oil indicator with a distance threshold and a due date, then shows analogous Intermediate and Major pages. It is useful same-cluster UI evidence, but it provides no module identity, request/response, raw field, software version, or proof for the owner's V8.
- [6SpeedOnline Resetting Oil Change Indicator, page 2, post 4430800](https://www.6speedonline.com/forums/cayenne-958/326831-resetting-oil-change-indicator-2.html#post4430800) contains a first-person report that an X431r worked on “my 958,” but does not identify the model or engine. A separate [same thread, page 4, post 4502328](https://www.6speedonline.com/forums/cayenne-958/326831-resetting-oil-change-indicator-4.html#post4502328) says oil service was cleared on a 2012 Cayenne Turbo, but does not identify the tool as X431r. These are separate unverified reports, not a combined vehicle/tool observation.

Neither report discloses raw identifiers, module software, transport, request/response, or Veepeak behavior. The useful advance is narrower than “a reset works”: same-generation owners independently describe separate oil/intermediate/main cluster pages and report tool success in separate contexts. The next direct lead is a sanitized report/export containing cluster identification and oil-only service values, not another generic ELM survey. Until that exists, the app must keep the oil read and reset unavailable.


## New exact-958 UI and 92A cluster-route evidence checked 2026-12-29

Two new Porsche-origin sources tighten the target scope without inventing a wire definition:

- The [Cayenne 958 owner's manual (WKD 948 021 11 / 03/10)](https://cayenne.su/img/liter_92a/doc/03_doc_cayenne_958.pdf#page=115) says the multi-purpose display's **Vehicle > Info > Service intervals** menu exposes three separate entries: **Service**, **Interm. service**, and **Oil change**. This is exact-generation evidence that oil is a distinct displayed category, not proof of an ECU field or a reset exchange.
- Porsche Cars North America's public [Technical Information 78/15](https://oemdtc.com/tsb/10058887/) explicitly selects **Diagnostics > Cayenne > 92A**, then **Instrument cluster**, in a Porsche diagnostic workflow. This independently corroborates the candidate cluster route for the 92A generation. The bulletin is a recoding campaign, not a service-interval definition; it publishes no address, transport, session, identifier, payload or adapter behavior.

Together with the e-Scan exact-generation coverage and the owner/forum UI reports, this raises confidence in the display/module scope only. It does not unlock BambooBD2's read or reset capability: the target cluster software variant, protocol/route details, oil-only field layout and independent before/after evidence remain missing. The next useful artifact is still a sanitized same-variant report/export that includes non-VIN cluster identity plus oil-only values, while leaving intermediate and main values visible for comparison.


## New oil-page threshold lead checked 2026-12-29

A public [Launch/X431 tool-vendor blog](https://www.cnautotool.com/blog/porsche-cayenne-958-coding-with-launch-x431-v/) describes the **Instrument Cluster** oil page as having a \"distance indicator threshold\" and a last-service due month/day/year, and says the Intermediate and Major pages are separate. This is useful same-generation, oil-specific UI evidence: it supports a candidate model with an oil-specific threshold plus due-date display rather than an undifferentiated service lamp.

The page is an unverified vendor-published UI lead, not an independent owner report or Porsche protocol document or a report from the owner's 2014 S V8. It exposes no module software identity, address, request/response bytes, field encoding, session requirements, Veepeak behavior or oil-only before/after trace. The UI wording is therefore recorded as a research lead only; it does not unlock a reader or reset.


## New exact-generation PIWIS workflow lead checked 2026-12-29

A [Cayenne II (2010–2014) diagnostic-procedure page](https://diagnostdata.com/porsche/cayenne/ii-2010-2014/remont/reset-procedures/maintenance-reminder-light-reset-procedures/maintenance/) publishes a concrete maintenance-light workflow: select **Instrument Cluster**, open **Maintenance/Repairs**, choose **Reset Service Interval**, tick the maintenance work performed, and select the engine variant. This is a useful exact-generation workflow lead for the maintenance-work selection relevant to an oil reset and for cluster routing; it does not explicitly identify an oil-only selector.

The page is a vendor documentation aggregation, not a Porsche wire trace or a report from the owner's 2014 S V8. Its nearby maintenance-calculator discussion is explicitly V6-specific and is not transferred to the V8. No request bytes, protocol, identifier, session, adapter behavior or independent oil-only before/after proof is exposed, so BambooBD2 still adds no reset implementation or live request.


## Correction: OWIS publishes Panamera 970 cluster identifiers, 2026-12-29

Earlier notes treated OWIS as having no usable definitions because its vehicle data packs are excluded. Its documentation and tests at [ed27a98](https://github.com/brstic/owis/tree/ed27a98875f1ab39a393dd842907dea39724332e) do contain some:

| Source | Statement | Limit |
| --- | --- | --- |
| [SERVICE_FUNCTIONS_970.md, line 30](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/SERVICE_FUNCTIONS_970.md#L30) | The 970 cluster is 714/77E. Service counters are 0351 to 0354. A service-interval routine is also named. | Panamera 970. The author says the functions still need checking on a car. |
| [COVERAGE.md](https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/COVERAGE.md) | An oil reset exists for E2, "Cayenne (92A) 2011-2017". | No identifier or layout is printed for E2. |
| [PoCOM 2014 Cayenne](https://www.obdtester.com/pocom-diagnostic-coverage/porsche/cayenne/2014_958_e2) | One entry covers "VDO Instrument cluster 970/958". | Shared coverage, not proof of identical records. |

This supports testing the four records with reads ([v8](IDENTIFICATION_EXPERIMENT.md#v8-cluster-records-with-host-flow-control)). It does not establish a reset for the 92A, and none is implemented. OWIS states that its identifiers come from Porsche's diagnostic database. Only the few facts above are recorded here.

PCM-Forge's identifiers 0156, 0D17 and 0D18 came from converting VCDS label numbers to hexadecimal ([commit ceb6cdb](https://github.com/nirvananils/PCM-Forge/commit/ceb6cdb)). They have no protocol basis.
