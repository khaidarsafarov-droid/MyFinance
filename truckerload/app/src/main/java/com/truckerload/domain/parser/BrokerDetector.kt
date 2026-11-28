package com.truckerload.domain.parser

/** Names the broker of a rate confirmation from a list of well-known brokers and their usual spellings. */
internal object BrokerDetector {

    private val brokers: List<Pair<String, Regex>> = listOf(
        "Amazon Relay" to """amazon\s*relay|relay\.amazon""",
        "C.H. Robinson" to """c\.?\s?h\.?\s?robinson|\bchrw\b""",
        "Total Quality Logistics (TQL)" to """total\s+quality\s+logistics|\btql\b""",
        "Coyote Logistics" to """coyote""",
        "Echo Global Logistics" to """echo\s+global|\becho\s+logistics""",
        "J.B. Hunt" to """j\.?\s?b\.?\s?hunt""",
        "XPO Logistics" to """\bxpo""",
        "RXO" to """\brxo\b""",
        "Landstar" to """landstar""",
        "Uber Freight" to """uber\s*freight""",
        "Schneider" to """schneider""",
        "Arrive Logistics" to """arrive\s+logistics""",
        "Hub Group" to """hub\s+group""",
        "Sunteck" to """sunteck""",
        "GlobalTranz" to """globaltranz""",
        "Mode Transportation" to """mode\s+transportation""",
        "Allen Lund" to """allen\s+lund""",
        "Nolan Transportation Group" to """nolan\s+transportation|\bntg\b""",
        "BlueGrace Logistics" to """bluegrace""",
        "Werner" to """werner""",
        "Knight-Swift" to """knight[\s-]swift""",
        "Armstrong Transport" to """armstrong\s+transport""",
        "Kirsch Transportation Services" to """kirsch\s+transportation""",
        "Epes Logistics" to """epes\s+logistics""",
        "Integrity Express Logistics" to """integrity\s+express""",
        "Logistic Dynamics" to """logistic\s+dynamics""",
        "American Diamond Logistics" to """american\s+diamond""",
        "Drake Trans" to """drake\s+trans""",
        "England Logistics" to """england\s+logistics""",
        "Redwood Logistics" to """redwood\s+logistics""",
        "Worldwide Express" to """worldwide\s+express""",
        "Transplace" to """transplace""",
    ).map { (name, pattern) -> name to Regex(pattern, RegexOption.IGNORE_CASE) }

    /** Amazon Relay trip texts carry no brand name, only a `T-…` trip id and `Loaded`/`Empty` stop markers. */
    private val relayTrip = Regex("""\bT-[0-9A-Z]{8,}\b""")
    private val relayStop = Regex("""(?m)^\s*(?:Loaded|Empty)\s*-\s*(?:Preloaded|Drop|Live)""", RegexOption.IGNORE_CASE)

    /** The broker whose name appears first in the text (letterheads come first), or null. */
    fun detect(text: String): String? = brokers
        .mapNotNull { (name, re) -> re.find(text)?.let { it.range.first to name } }
        .minByOrNull { it.first }
        ?.second
        ?: AMAZON_RELAY.takeIf { relayTrip.containsMatchIn(text) && relayStop.containsMatchIn(text) }

    private const val AMAZON_RELAY = "Amazon Relay"
}
