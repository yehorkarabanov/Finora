package com.yehor.finora.domain.update

/** A release version `MAJOR.MINOR.PATCH`, as tagged on GitHub (`v1.3.0`) and built by CI. */
data class AppVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, AppVersion::major, AppVersion::minor, AppVersion::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""^v?(\d{1,4})\.(\d{1,4})\.(\d{1,4})$""")

        /** `1.3.0` or `v1.3.0`; null for anything else, such as a dev build's `0.0.0-dev`. */
        fun parse(text: String): AppVersion? {
            val m = PATTERN.matchEntire(text.trim()) ?: return null
            val (major, minor, patch) = m.destructured
            return AppVersion(major.toInt(), minor.toInt(), patch.toInt())
        }

        /** True only when both parse and [latest] is a later release than [current]. */
        fun isNewer(latest: String?, current: String): Boolean {
            val l = latest?.let(::parse) ?: return false
            val c = parse(current) ?: return false
            return l > c
        }
    }
}
