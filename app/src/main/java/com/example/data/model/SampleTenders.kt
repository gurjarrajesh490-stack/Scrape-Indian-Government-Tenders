package com.example.data.model

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Curated realistic Indian government sample tenders used ONLY when the live
 * Firestore `tenders` collection is empty. Dates are anchored relative to the
 * device's current date so urgent badges and date filters stay realistic.
 */
object SampleTenders {
    private fun datePlusDays(days: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, days)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun timestampMinusHours(hours: Int): Timestamp {
        val millis = System.currentTimeMillis() - hours * 3_600_000L
        return Timestamp(Date(millis))
    }

    val quickCities = listOf("Jaipur", "Kotputli", "Alwar", "Delhi", "Jodhpur", "Mumbai", "Lucknow")

    fun build(): List<Tender> = listOf(
        Tender(
            docId = "RJ-PWD-2026-KTP-101",
            tenderId = "RJ-PWD-2026-KTP-101",
            title = "Construction of 4-Lane CC Arterial Road and Stormwater Drainage near NH-48 Bypass, Kotputli",
            department = "PWD Rajasthan",
            sourcePortal = "eProc Rajasthan",
            city = "kotputli",
            state = "rajasthan",
            category = "Construction",
            estimatedValue = 42_500_000.0, // ₹4.25 Cr
            emdAmount = 850_000.0, // ₹8.50 L
            closingDate = datePlusDays(2),
            pdfUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
            updatedAt = timestampMinusHours(2)
        ),
        Tender(
            docId = "RJ-MUN-2026-JPR-204",
            tenderId = "RJ-MUN-2026-JPR-204",
            title = "Door-to-Door Municipal Solid Waste Segregation, Recycling & Bio-CNG Plant Operations",
            department = "Jaipur Municipal Corp (Greater)",
            sourcePortal = "eProc Rajasthan",
            city = "jaipur",
            state = "rajasthan",
            category = "Recycling",
            estimatedValue = 185_000_000.0, // ₹18.50 Cr
            emdAmount = 3_700_000.0, // ₹37.00 L
            closingDate = datePlusDays(1),
            pdfUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
            updatedAt = timestampMinusHours(1)
        ),
        Tender(
            docId = "GEM-2026-B-5541209",
            tenderId = "GEM-2026-B-5541209",
            title = "Supply & Installation of Smart LED High-Mast Solar Street Lighting across Industrial Zones",
            department = "RIICO / GeM",
            sourcePortal = "GeM",
            city = "alwar",
            state = "rajasthan",
            category = "Supply",
            estimatedValue = 16_800_000.0, // ₹1.68 Cr
            emdAmount = 336_000.0, // ₹3.36 L
            closingDate = datePlusDays(5),
            pdfUrl = "https://bidplus.gem.gov.in/all-bids",
            updatedAt = timestampMinusHours(4)
        ),
        Tender(
            docId = "CPPP-NWR-2026-883",
            tenderId = "CPPP-NWR-2026-883",
            title = "Hiring of Commercial CNG Transport Fleet for North Western Railway Station Feeder Services",
            department = "Indian Railways (NWR)",
            sourcePortal = "CPPP",
            city = "jaipur",
            state = "rajasthan",
            category = "Transport",
            estimatedValue = 28_400_000.0, // ₹2.84 Cr
            emdAmount = 568_000.0, // ₹5.68 L
            closingDate = datePlusDays(0),
            pdfUrl = "https://etenders.gov.in/eprocure/app",
            updatedAt = timestampMinusHours(3)
        ),
        Tender(
            docId = "GEM-2026-B-5619044",
            tenderId = "GEM-2026-B-5619044",
            title = "Cloud-Native Cyber Security Operations Center (SOC) & Enterprise Server AMC for Civic Portal",
            department = "NIC / GeM",
            sourcePortal = "GeM",
            city = "delhi",
            state = "delhi",
            category = "IT",
            estimatedValue = 94_000_000.0, // ₹9.40 Cr
            emdAmount = 1_880_000.0, // ₹18.80 L
            closingDate = datePlusDays(3),
            pdfUrl = "https://bidplus.gem.gov.in/all-bids",
            updatedAt = timestampMinusHours(5)
        ),
        Tender(
            docId = "RJ-PHED-2026-ALW-077",
            tenderId = "RJ-PHED-2026-ALW-077",
            title = "Augmentation of Jal Jeevan Mission Overhead Water Tanks and HDPE Pipeline Network in Alwar Rural",
            department = "PHED Rajasthan",
            sourcePortal = "eProc Rajasthan",
            city = "alwar",
            state = "rajasthan",
            category = "Construction",
            estimatedValue = 67_500_000.0, // ₹6.75 Cr
            emdAmount = 1_350_000.0, // ₹13.50 L
            closingDate = datePlusDays(11),
            pdfUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
            updatedAt = timestampMinusHours(9)
        ),
        Tender(
            docId = "RJ-MUN-2026-KTP-019",
            tenderId = "RJ-MUN-2026-KTP-019",
            title = "Supply of Hydraulic Garbage Compactors, E-Cart Tippers & GPS Tracking Hardware for Kotputli Nagar Parishad",
            department = "Municipal Corp Kotputli",
            sourcePortal = "eProc Rajasthan",
            city = "kotputli",
            state = "rajasthan",
            category = "Transport",
            estimatedValue = 8_950_000.0, // ₹89.50 L
            emdAmount = 179_000.0, // ₹1.79 L
            closingDate = datePlusDays(6),
            pdfUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
            updatedAt = timestampMinusHours(6)
        ),
        Tender(
            docId = "CPPP-DMRC-2026-412",
            tenderId = "CPPP-DMRC-2026-412",
            title = "Rehabilitation of Viaduct Expansion Joints and Structural Painting on Yellow Line Corridor",
            department = "Delhi Metro (DMRC)",
            sourcePortal = "CPPP",
            city = "delhi",
            state = "delhi",
            category = "Construction",
            estimatedValue = 123_000_000.0, // ₹12.30 Cr
            emdAmount = 2_460_000.0, // ₹24.60 L
            closingDate = datePlusDays(14),
            pdfUrl = "https://etenders.gov.in/eprocure/app",
            updatedAt = timestampMinusHours(12)
        ),
        Tender(
            docId = "CPPP-MH-2026-MUM-908",
            tenderId = "CPPP-MH-2026-MUM-908",
            title = "E-Waste Collection, Authorized Dismantling & Scientific Recycling Across Government Secretariats",
            department = "BMC Mumbai",
            sourcePortal = "CPPP",
            city = "mumbai",
            state = "maharashtra",
            category = "Recycling",
            estimatedValue = 21_500_000.0, // ₹2.15 Cr
            emdAmount = 430_000.0, // ₹4.30 L
            closingDate = datePlusDays(2),
            pdfUrl = "https://etenders.gov.in/eprocure/app",
            updatedAt = timestampMinusHours(7)
        ),
        Tender(
            docId = "GEM-2026-B-5701122",
            tenderId = "GEM-2026-B-5701122",
            title = "Procurement of Rugged Tablets, Biometric Scanners & District Health Information Software Rollout",
            department = "UP Health Dept / GeM",
            sourcePortal = "GeM",
            city = "lucknow",
            state = "uttar pradesh",
            category = "IT",
            estimatedValue = 54_200_000.0, // ₹5.42 Cr
            emdAmount = 1_084_000.0, // ₹10.84 L
            closingDate = datePlusDays(9),
            pdfUrl = "https://bidplus.gem.gov.in/all-bids",
            updatedAt = timestampMinusHours(15)
        ),
        Tender(
            docId = "RJ-JDA-2026-JDH-315",
            tenderId = "RJ-JDA-2026-JDH-315",
            title = "Development of Smart Parking Bays, ANPR Cameras & Digital Signage at Jodhpur Heritage Zone",
            department = "Jodhpur Development Auth",
            sourcePortal = "eProc Rajasthan",
            city = "jodhpur",
            state = "rajasthan",
            category = "IT",
            estimatedValue = 31_000_000.0, // ₹3.10 Cr
            emdAmount = 620_000.0, // ₹6.20 L
            closingDate = datePlusDays(4),
            pdfUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
            updatedAt = timestampMinusHours(8)
        ),
        Tender(
            docId = "CPPP-UP-2026-LKO-519",
            tenderId = "CPPP-UP-2026-LKO-519",
            title = "Annual Rate Contract for Supply of Construction Aggregate, Bitumen Emulsion & Road Safety Signage",
            department = "PWD Uttar Pradesh",
            sourcePortal = "CPPP",
            city = "lucknow",
            state = "uttar pradesh",
            category = "Supply",
            estimatedValue = 7_600_000.0, // ₹76.00 L
            emdAmount = 152_000.0, // ₹1.52 L
            closingDate = datePlusDays(18),
            pdfUrl = "https://etenders.gov.in/eprocure/app",
            updatedAt = timestampMinusHours(20)
        ),
        Tender(
            docId = "RJ-PWD-2026-KTP-088",
            tenderId = "RJ-PWD-2026-KTP-088",
            title = "Repair of Rural Approach Culverts & Road Shoulder Patchwork in Kotputli Block",
            department = "PWD Rajasthan",
            sourcePortal = "eProc Rajasthan",
            city = "kotputli",
            state = "rajasthan",
            category = "Construction",
            estimatedValue = 850_000.0, // ₹8.50 L
            emdAmount = 17_000.0, // ₹17,000
            closingDate = datePlusDays(3),
            pdfUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
            updatedAt = timestampMinusHours(2)
        ),
        Tender(
            docId = "GEM-2026-B-5812031",
            tenderId = "GEM-2026-B-5812031",
            title = "Supply of Office Computers, Laser Printers & UPS Units for District Collectorate, Jaipur",
            department = "District Admin Jaipur / GeM",
            sourcePortal = "GeM",
            city = "jaipur",
            state = "rajasthan",
            category = "IT",
            estimatedValue = 2_240_000.0, // ₹22.40 L
            emdAmount = 44_800.0, // ₹44,800
            closingDate = datePlusDays(5),
            pdfUrl = "https://bidplus.gem.gov.in/all-bids",
            updatedAt = timestampMinusHours(4)
        ),
        Tender(
            docId = "CPPP-DL-2026-SDMC-114",
            tenderId = "CPPP-DL-2026-SDMC-114",
            title = "Horticulture Maintenance, Drip Irrigation & Solar Pathway Lights for Public Parks, South Delhi",
            department = "MCD Delhi",
            sourcePortal = "CPPP",
            city = "delhi",
            state = "delhi",
            category = "Supply",
            estimatedValue = 4_450_000.0, // ₹44.50 L
            emdAmount = 89_000.0, // ₹89,000
            closingDate = datePlusDays(7),
            pdfUrl = "https://etenders.gov.in/eprocure/app",
            updatedAt = timestampMinusHours(6)
        )
    )
}
