package com.morezageek.swiftsms.updater

object SemVerComparator {

    data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: String?
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            // Stable release > pre-release (e.g., 1.0.0 > 1.0.0-beta.1)
            return when {
                preRelease == null && other.preRelease == null -> 0
                preRelease == null -> 1
                other.preRelease == null -> -1
                else -> preRelease.compareTo(other.preRelease, ignoreCase = true)
            }
        }
    }

    fun parse(version: String): ParsedVersion {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        val mainAndPre = cleaned.split("-", limit = 2)
        val numericParts = mainAndPre[0].split(".")
        val major = numericParts.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        val minor = numericParts.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        val patch = numericParts.getOrNull(2)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        val pre = mainAndPre.getOrNull(1)?.takeIf { it.isNotBlank() }
        return ParsedVersion(major, minor, patch, pre)
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        return parse(remoteVersion) > parse(currentVersion)
    }

    fun isSame(v1: String, v2: String): Boolean {
        return parse(v1) == parse(v2)
    }
}
