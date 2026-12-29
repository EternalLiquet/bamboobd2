package io.github.eternalliquet.bamboobd2.core.manufacturer.porsche

import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationExperiment
import io.github.eternalliquet.bamboobd2.core.manufacturer.CapabilityDefinition
import io.github.eternalliquet.bamboobd2.core.manufacturer.Implementation
import io.github.eternalliquet.bamboobd2.core.manufacturer.ManufacturerEntry
import io.github.eternalliquet.bamboobd2.core.manufacturer.ManufacturerService
import io.github.eternalliquet.bamboobd2.core.manufacturer.Requirement
import io.github.eternalliquet.bamboobd2.core.manufacturer.VehicleProfile

/**
 * Porsche recognition data and service. WMIs WP0 (cars) and WP1 (SUVs) are public
 * ISO 3780 assignments. Profile years are model years for each Cayenne generation.
 */
object Porsche {
    const val MAKE = "Porsche"

    val CAYENNE_9PA = VehicleProfile("porsche.cayenne.9pa", MAKE, "Cayenne (9PA, first generation)", 2003..2010)
    val CAYENNE_92A = VehicleProfile("porsche.cayenne.92a", MAKE, "Cayenne (92A, second generation)", 2011..2018)
    val CAYENNE_9YA = VehicleProfile("porsche.cayenne.9ya", MAKE, "Cayenne (9YA, third generation)", 2019..2099)

    val entry = ManufacturerEntry(MAKE, setOf("WP0", "WP1"), listOf(CAYENNE_9PA, CAYENNE_92A, CAYENNE_9YA)) { PorscheService() }
}

/** Constructing this sends nothing and holds no connection. */
class PorscheService : ManufacturerService {
    override val make = Porsche.MAKE
    override val summary = "No Porsche feature is supported yet. One research experiment exists for the second-generation Cayenne."

    private val cayenne = Requirement.Profile(setOf(Porsche.CAYENNE_92A.id))
    private val cluster = Requirement.Module("the instrument cluster's identity and software variant")
    private val maintenanceEvidence = "Public evidence lead: e-Scan 2026.05 lists Cayenne 958/92A oil reset and an instrument-cluster oil-service display. Porsche's 958 owner manual independently names the cluster's separate service screens as \"Service\", \"Interm. service\" and \"Oil change\". A Porsche-origin 2015 bulletin for the exact Cayenne 92A diagnostic tree explicitly selects Diagnostics > Cayenne > 92A and then Instrument cluster, confirming the candidate module route without publishing service bytes. Indexed owner reports for Cayenne 958 describe separate Oil, Intermediate and Main service counters in the instrument-cluster UI. A Launch/X431 tool-vendor blog further describes the oil page's \"distance indicator threshold\" and last-service due date, with analogous intermediate and major pages; it is an unverified vendor-published UI lead, not an independent owner report or raw field observation. Two separate 6SpeedOnline reports add unverified first-person leads: one says an X431r worked on \"my 958\" without identifying the model/engine, while another says oil service was cleared on a 2012 Cayenne Turbo without identifying the tool. These reports have no raw identifiers and no proof for this 2014 S V8 or Veepeak. A 2014 Porsche Cars North America bulletin (WE02 9) documents a related PIWIS workflow for Boxster/Cayman 981 and 911 991—not Cayenne—and shows separately labelled last-service mileage/date UI values, not independently addressable wire fields. A Cayenne II (2010-2014) diagnostic-procedure page publishes a PIWIS workflow that selects Instrument Cluster, opens Maintenance/Repairs, chooses Reset Service Interval, ticks the maintenance work performed, and selects an engine variant. It is a vendor documentation aggregation, not a wire trace, and does not identify a distinct oil-only selector; its separate maintenance-calculator details are explicitly V6-specific and are not transferred to the owner's S V8. PCM-Forge reports one route accepted an oil reset while the oil counter did not clear and the actual cluster route remained unresolved. The 958 manual and 92A bulletin establish screen/module scope only; they do not establish a protocol, request/response layout, field meaning, adapter behavior or reset path."
    private val maintenanceSource = "Issue #58; https://diagnostdata.com/porsche/cayenne/ii-2010-2014/remont/reset-procedures/maintenance-reminder-light-reset-procedures/maintenance/ (Cayenne II 2010-2014 PIWIS workflow, checked 2026-12-29); https://cayenne.su/img/liter_92a/doc/03_doc_cayenne_958.pdf#page=115 (Porsche Cayenne 958 owner's manual, service interval menu, checked 2026-12-29); https://oemdtc.com/tsb/10058887/ (Porsche Cars North America Technical Information 78/15, Cayenne 92A instrument-cluster route, checked 2026-12-29); https://www.e-iscan.com/public/i3esp/spec/PORSCHE/PORSCHE%20DiagnosticService.html (version 2026.05, checked 2026-12-29); https://github.com/nirvananils/PCM-Forge/blob/c080dd8dd4d4a90179f5ba112aacc8a86795b20a/research/SERVICE_RESET_RESEARCH.md; https://static.oemdtc.com/NHTSA-PDFs/SB-10055657-6984.pdf (Porsche Cars North America Technical Information WE02 9, 2014-04-15); https://abrites.com/media/user_manuals/html/abrites-diagnostics-for-porsche-user-manual/index.html?v=1661372838; https://www.cnautotool.com/blog/porsche-cayenne-958-coding-with-launch-x431-v/ (Launch/X431 tool-vendor blog, checked 2026-12-29); https://rennlist.com/forums/cayenne-958-2011-2018/1160705-cayenne-coding-the-ultimate-guide-and-discussion-22.html; https://www.6speedonline.com/forums/cayenne-958/326831-resetting-oil-change-indicator-2.html#post4430800; https://www.6speedonline.com/forums/cayenne-958/326831-resetting-oil-change-indicator-4.html#post4502328; https://www.6speedonline.com/forums/cayenne-958/326831-resetting-oil-change-indicator.html"
    private val noDefinition = "Not available. $maintenanceEvidence Exact cluster identity, protocol/route, request/response layout, field meaning, Veepeak compatibility, and independent oil-only before/after evidence remain unverified."

    override val capabilities = listOf(
        CapabilityDefinition(
            id = "porsche.cayenne92a.part-number-experiment",
            title = "Module part-number experiment",
            requirements = listOf(Requirement.Make(Porsche.MAKE), cayenne),
            implementation = Implementation.ResearchExperiment(
                IdentificationExperiment.PLAN_ID,
                "Research only. Choose A then B, B alone, or B with four candidate service records. All plans only read. " +
                    "Results don't confirm which modules answered or any maintenance support.",
            ),
            source = "Issue #64 / PR #65. Both routes are hypotheses for the 2014 Cayenne S. " +
                "Issue #74 covers scanner flow control. Issue #82 adds B alone based on a Porsche 981 comparison. The record numbers are published for the Panamera 970 " +
                "(https://github.com/brstic/owis/blob/ed27a98875f1ab39a393dd842907dea39724332e/docs/SERVICE_FUNCTIONS_970.md#L30). The 92A may differ.",
        ),
        CapabilityDefinition("porsche.cayenne92a.oil-service-read", "Oil service counter",
            listOf(Requirement.Make(Porsche.MAKE), cayenne, cluster), Implementation.None(noDefinition), maintenanceSource),
        CapabilityDefinition("porsche.cayenne92a.intermediate-inspection-read", "Intermediate inspection counter",
            listOf(Requirement.Make(Porsche.MAKE), cayenne, cluster), Implementation.None(
                "$maintenanceEvidence The public sources do not expose an independent intermediate field or a safe read sequence. Exact cluster identity, protocol/route, adapter behavior and independent oil-only before/after evidence remain unverified."
            ), maintenanceSource),
        CapabilityDefinition("porsche.cayenne92a.main-inspection-read", "Main inspection counter",
            listOf(Requirement.Make(Porsche.MAKE), cayenne, cluster), Implementation.None(
                "$maintenanceEvidence The public sources do not expose an independent main-inspection field or a safe read sequence. Exact cluster identity, protocol/route, adapter behavior and independent oil-only before/after evidence remain unverified."
            ), maintenanceSource),
        CapabilityDefinition("porsche.service-reset", "Service resets",
            listOf(Requirement.Make(Porsche.MAKE)), Implementation.None("Not supported. This app never resets or writes to the car."),
            "Repository safety rules"),
    )
}
