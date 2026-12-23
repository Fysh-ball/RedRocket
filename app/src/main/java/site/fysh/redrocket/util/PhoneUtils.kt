package site.fysh.redrocket.util

/**
 * Shared phone number normalization - single source of truth.
 * All phone matching in the app must use this function to prevent divergence.
 *
 * Two overloads:
 *
 *   normalizePhone(number) - region-unaware (legacy behavior, takeLast(10))
 *   normalizePhone(number, regionCode) - region-aware; handles countries with local trunk prefixes
 *
 * The region-aware overload is preferred. Pass RegionSettings.effectiveRegion as the regionCode.
 * Both stored contacts and incoming SMS numbers must be normalized with the same regionCode
 * for matching to succeed - since normalization is applied at comparison time (not storage
 * time), changing the region code automatically fixes existing contacts.
 *
 * Region-specific behavior:
 *   AU (+61), NZ (+64): local numbers use a "0" trunk prefix ("0412345678", 10 digits).
 *     International strips it ("+61412345678", 11 digits). takeLast(10) gives "1412345678"
 *     for the international form - a mismatch. Both are normalized to 9-digit subscriber form.
 *   IN (+91): "+919876543210" (12 digits) → "9876543210" (10 digits). takeLast(10) works
 *     already but the explicit rule is cleaner.
 *   Regions in DIAL_PLANS (most of Europe, Asia, Africa, Latin America): the country code and
 *     the domestic trunk prefix are both removed, so "06 12…" matches "+33 6 12…".
 *   All other regions: digits only.
 *
 * A complete solution for all edge cases requires libphonenumber.
 */
fun normalizePhone(number: String): String {
    val digits = number.filter { it.isDigit() }
    val hasPlus = number.trimStart().startsWith("+")
    // Don't strip international numbers
    if (hasPlus) return digits
    return if (digits.length == 11 && digits.startsWith("1")) digits.drop(1)
    else if (digits.length > 10) digits.takeLast(10)
    else digits
}

/**
 * Region-aware overload. See normalizePhone(String) for full documentation.
 * regionCode is ISO 3166-1 alpha-2 (e.g. "US", "AU", "GB") from RegionSettings.effectiveRegion.
 *
 * Known limitation: AU/NZ subscriber length is hardcoded to 9, which is correct for
 * mobiles (the primary target for emergency SMS) but is wrong for AU landlines whose
 * subscriber portion is 8 digits (e.g. "02 XXXX XXXX"). A proper fix requires libphonenumber.
 * Landlines are out of scope for the SMS-based emergency flow.
 */
fun normalizePhone(number: String, regionCode: String): String {
    val digits = number.filter { it.isDigit() }
    val hasPlus = number.trimStart().startsWith("+")
    return when (regionCode.uppercase()) {
        "AU" -> normalizeWithTrunkPrefix(digits, countryPrefix = "61", subscriberLength = 9)
        "NZ" -> normalizeWithTrunkPrefix(digits, countryPrefix = "64", subscriberLength = 9)
        "IN" -> {
            if (digits.length == 12 && digits.startsWith("91")) digits.drop(2)
            else if (digits.length > 10) digits.takeLast(10)
            else digits
        }
        "US", "CA" -> {
            // NANP: strip leading 1 from 11-digit numbers
            if (digits.length == 11 && digits.startsWith("1")) digits.drop(1)
            else if (digits.length > 10 && !hasPlus) digits.takeLast(10)
            else digits
        }
        "GB" -> normalizeWithTrunkPrefix(digits, countryPrefix = "44", subscriberLength = 10)
        "PR", "VI", "GU", "AS", "MP" -> {
            // NANP territories: same logic as US/CA
            if (digits.length == 11 && digits.startsWith("1")) digits.drop(1)
            else if (digits.length > 10 && !hasPlus) digits.takeLast(10)
            else digits
        }
        else -> normalizeWithDialPlan(digits, hasPlus, DIAL_PLANS[regionCode.uppercase()])
    }
}

/**
 * How a country writes its own numbers. [trunk] is the prefix dialled domestically and dropped
 * internationally ("06 12…" / "+33 6 12…"); null where none exists. [trunkedLength] is set
 * where the trunk digit can also start a real number, so it is only stripped at that length.
 */
private class DialPlan(val countryCode: String, val trunk: String? = "0", val trunkedLength: Int? = null)

private val DIAL_PLANS: Map<String, DialPlan> = buildMap {
    // Countries with a "0" trunk prefix
    mapOf(
        "FR" to "33", "DE" to "49", "AT" to "43", "CH" to "41", "BE" to "32", "NL" to "31", "SE" to "46",
        "FI" to "358", "IE" to "353", "TR" to "90", "UA" to "380", "RO" to "40", "BG" to "359", "RS" to "381",
        "HR" to "385", "SI" to "386", "SK" to "421", "AL" to "355", "BA" to "387", "MK" to "389", "ME" to "382",
        "MD" to "373", "IL" to "972", "ZA" to "27", "EG" to "20", "MA" to "212", "DZ" to "213", "KE" to "254",
        "NG" to "234", "GH" to "233", "TZ" to "255", "UG" to "256", "JP" to "81", "KR" to "82", "TW" to "886",
        "CN" to "86", "TH" to "66", "VN" to "84", "MY" to "60", "ID" to "62", "PH" to "63", "PK" to "92",
        "BD" to "880", "LK" to "94", "NP" to "977", "KH" to "855", "MM" to "95", "AE" to "971", "SA" to "966",
        "JO" to "962", "IQ" to "964", "IR" to "98", "LB" to "961", "AM" to "374", "AZ" to "994", "BR" to "55",
        "PE" to "51", "VE" to "58", "EC" to "593", "PY" to "595", "UY" to "598"
    ).forEach { (region, code) -> put(region, DialPlan(code)) }
    // Countries where the full number is always dialled
    mapOf(
        "ES" to "34", "PT" to "351", "IT" to "39", "GR" to "30", "DK" to "45", "NO" to "47", "PL" to "48",
        "CZ" to "420", "EE" to "372", "LV" to "371", "IS" to "354", "LU" to "352", "MT" to "356", "CY" to "357",
        "MX" to "52", "CL" to "56", "CO" to "57", "CR" to "506", "PA" to "507", "GT" to "502", "SV" to "503",
        "HN" to "504", "NI" to "505", "HK" to "852", "SG" to "65", "QA" to "974", "KW" to "965", "BH" to "973",
        "OM" to "968"
    ).forEach { (region, code) -> put(region, DialPlan(code, trunk = null)) }
    put("HU", DialPlan("36", trunk = "06"))
    put("LT", DialPlan("370", trunk = "8", trunkedLength = 9))
    put("RU", DialPlan("7", trunk = "8", trunkedLength = 11))
    put("KZ", DialPlan("7", trunk = "8", trunkedLength = 11))
    put("BY", DialPlan("375", trunk = "80", trunkedLength = 11))
}

/** Reduces both the domestic and the "+CC" / "00CC" spelling of a number to its national digits. */
private fun normalizeWithDialPlan(digits: String, hasPlus: Boolean, plan: DialPlan?): String {
    if (plan == null) return digits
    val international = when {
        hasPlus -> digits
        digits.startsWith("00") -> digits.drop(2)
        else -> null
    }
    if (international != null) {
        if (!international.startsWith(plan.countryCode)) return international
        val national = international.drop(plan.countryCode.length)
        // "+33 (0)6 12…" - the bracketed trunk 0 is common in saved contacts
        return if (plan.trunk == "0") national.removePrefix("0") else national
    }
    val trunk = plan.trunk ?: return digits
    val hasTrunk = digits.startsWith(trunk) && (plan.trunkedLength == null || digits.length == plan.trunkedLength)
    return if (hasTrunk) digits.drop(trunk.length) else digits
}

/** Masks a phone number for safe logging: "+1555****67" */
fun maskPhone(phone: String): String {
    if (phone.length < 4) return "***"
    return phone.take(2) + "*".repeat((phone.length - 4).coerceAtLeast(1)) + phone.takeLast(2)
}

/**
 * Normalizes numbers for countries whose local format includes a trunk prefix "0".
 * Collapses both local ("0XXXXXXXXX") and international ("+CCxxxxxxxxx") to the raw
 * subscriber number so they match each other.
 */
private fun normalizeWithTrunkPrefix(
    digits: String,
    countryPrefix: String,
    subscriberLength: Int
): String = when {
    // International: "61412345678" (countryPrefix + subscriberLength digits) → strip prefix
    digits.startsWith(countryPrefix) && digits.length == countryPrefix.length + subscriberLength ->
        digits.drop(countryPrefix.length)
    // Local with trunk "0": "0412345678" (1 + subscriberLength) → strip "0"
    digits.startsWith("0") && digits.length == subscriberLength + 1 ->
        digits.drop(1)
    // Already subscriber-length
    digits.length == subscriberLength -> digits
    // Fallback
    digits.length > 10 -> digits.takeLast(10)
    else -> digits
}
