package de.familiennetz.core.fritz

/** A device known to the FRITZ!Box (from its host list). */
data class Host(
    val mac: String,
    val ip: String?,
    val name: String,
    val active: Boolean,
    val connection: Connection,
    /** Whether internet access is blocked, or null if the box did not report it. */
    val internetBlocked: Boolean?,
) {
    enum class Connection { WLAN, LAN, OTHER }

    /** Blocking works by IP address, so a device without one cannot be switched. */
    val canBeBlocked: Boolean get() = !ip.isNullOrBlank()
}

/** Normalises a MAC address so that devices can be matched across host list refreshes. */
fun normalizeMac(mac: String): String = mac.trim().uppercase().replace('-', ':')
