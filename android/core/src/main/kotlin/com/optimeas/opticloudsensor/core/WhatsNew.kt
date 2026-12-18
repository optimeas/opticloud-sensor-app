package com.optimeas.opticloudsensor.core

/** Which screen appears at start and which versions "What is new" shows (see `docs/spec/whats-new.md`). */
object WhatsNew {
    enum class Screen { WELCOME, WHATS_NEW }

    /**
     * The screen at start. [lastSeen] is the last seen version or null, [version] the app's version, [hasDevice] whether
     * a device is chosen, [hasHighlights] whether there are highlights to show (see [versions]).
     */
    fun startScreen(lastSeen: String?, version: String, hasDevice: Boolean, hasHighlights: Boolean): Screen? = when {
        lastSeen != null && compare(lastSeen, version) == 0 -> null
        lastSeen == null && !hasDevice -> Screen.WELCOME
        hasHighlights -> Screen.WHATS_NEW
        else -> null
    }

    /** The versions out of [withHighlights] that the screen shows, newest first. */
    fun versions(lastSeen: String?, version: String, withHighlights: Collection<String>): List<String> {
        if (lastSeen != null && compare(lastSeen, version) > 0) {
            return withHighlights.filter { compare(it, version) == 0 }.take(1)
        }
        return withHighlights
            .filter { compare(it, version) <= 0 && (lastSeen == null || compare(it, lastSeen) > 0) }
            .sortedWith { a, b -> compare(b, a) }
    }

    /** Compares two versions number by number, so that 0.10.0 comes after 0.9.0. A missing number counts as 0. */
    fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}