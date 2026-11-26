package com.maxim.jarvis.core.updates

import java.util.Locale

/**
 * Release channel derived from semantic version pre-release tags or release flags.
 */
enum class UpdateChannel(val displayName: String) {
    Stable("Stable"),
    Beta("Beta"),
    Experimental("Experimental"),
}

/**
 * Full Semantic Versioning (SemVer 2.0.0) parser and comparator supporting optional `v`/`V`
 * prefixes, numeric/alphanumeric pre-release identifiers (e.g., `1.0.0-beta.1`), and build metadata.
 */
object VersionComparator {

    private data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val extraParts: List<Int>,
        val preRelease: List<String>,
    )

    fun compare(versionA: String, versionB: String): Int {
        val a = parse(versionA)
        val b = parse(versionB)

        val coreA = listOf(a.major, a.minor, a.patch) + a.extraParts
        val coreB = listOf(b.major, b.minor, b.patch) + b.extraParts
        val maxCore = maxOf(coreA.size, coreB.size)

        for (i in 0 until maxCore) {
            val partA = coreA.getOrElse(i) { 0 }
            val partB = coreB.getOrElse(i) { 0 }
            if (partA != partB) return partA.compareTo(partB)
        }

        // A normal version has higher precedence than a pre-release version: 1.0.0 > 1.0.0-beta.1
        return when {
            a.preRelease.isEmpty() && b.preRelease.isEmpty() -> 0
            a.preRelease.isEmpty() -> 1
            b.preRelease.isEmpty() -> -1
            else -> comparePreRelease(a.preRelease, b.preRelease)
        }
    }

    fun isNewer(
        candidateVersion: String,
        currentVersion: String,
        candidateVersionCode: Int = 0,
        currentVersionCode: Int = 0,
    ): Boolean {
        val cmp = compare(candidateVersion, currentVersion)
        if (cmp != 0) return cmp > 0
        return candidateVersionCode > 0 && currentVersionCode > 0 && candidateVersionCode > currentVersionCode
    }

    fun detectChannel(version: String, isPreReleaseFlag: Boolean = false): UpdateChannel {
        val pre = parse(version).preRelease.joinToString(".").lowercase(Locale.ROOT)
        return when {
            pre.contains("alpha") || pre.contains("exp") || pre.contains("dev") || pre.contains("nightly") ->
                UpdateChannel.Experimental
            pre.contains("beta") || pre.contains("rc") ->
                UpdateChannel.Beta
            isPreReleaseFlag ->
                UpdateChannel.Beta
            else ->
                UpdateChannel.Stable
        }
    }

    private fun parse(raw: String): ParsedVersion {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val withoutBuild = cleaned.substringBefore("+")
        val corePart = withoutBuild.substringBefore("-")
        val prePart = withoutBuild.substringAfter("-", "")

        val numericSegments = corePart.split(".").map { segment ->
            segment.filter(Char::isDigit).toIntOrNull() ?: 0
        }
        val preSegments = if (prePart.isBlank()) {
            emptyList()
        } else {
            prePart.split(".").filter { it.isNotBlank() }
        }

        return ParsedVersion(
            major = numericSegments.getOrElse(0) { 0 },
            minor = numericSegments.getOrElse(1) { 0 },
            patch = numericSegments.getOrElse(2) { 0 },
            extraParts = if (numericSegments.size > 3) numericSegments.drop(3) else emptyList(),
            preRelease = preSegments,
        )
    }

    private fun comparePreRelease(a: List<String>, b: List<String>): Int {
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) {
            val partA = a.getOrNull(i) ?: return -1
            val partB = b.getOrNull(i) ?: return 1
            val numA = partA.toIntOrNull()
            val numB = partB.toIntOrNull()

            val cmp = when {
                numA != null && numB != null -> numA.compareTo(numB)
                numA != null -> -1 // Numeric identifiers have lower precedence than non-numeric
                numB != null -> 1
                else -> partA.compareTo(partB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}
