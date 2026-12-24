package com.mks.hackerspaces.ui.map

import com.mks.hackerspaces.data.model.Space
import com.mks.hackerspaces.ui.MarkerState
import com.mks.hackerspaces.ui.detail.webImage
import okio.BufferedSource
import java.security.MessageDigest
import java.util.Locale

/*
 * Which logos the map shows and asks for. Logo URLs are published by third parties, hence the
 * limits. No Android here.
 */

/** A published logo bigger than this is not downloaded. */
const val MAX_LOGO_BYTES = 5L * 1024 * 1024

/** Nor is an image with more pixels than this decoded. */
const val MAX_LOGO_PIXELS = 16_000_000L

/** How many logos are downloaded at once. */
const val LOGOS_AT_ONCE = 4

/**
 * The logo to show on a space's marker: the `logo` it publishes through SpaceAPI, unless it has
 * its own icon for its current state (see `stateIconUrl`). A fablab only listed keeps its hexagon, and
 * the avatar fablabs.io may have filled in is never fetched for the map.
 */
fun mapLogo(space: Space): String? {
    if (!space.publishesStatus) return null
    val logo = space.data?.logo?.takeUnless { it == space.lab?.avatar }
    return webImage(logo)
}

/** The name in the map style of the marker of a space with this logo in this state. */
fun logoImage(logo: String, state: MarkerState) = "logo-" + state.name.lowercase(Locale.ROOT) + "-" + logoKey(logo)

/** The same for the marker that shows the space's own [icon] of its state. */
fun stateIconImage(icon: String, state: MarkerState) = "state-" + state.name.lowercase(Locale.ROOT) + "-" + logoKey(icon)

fun logoKey(logo: String): String =
    MessageDigest.getInstance("SHA-1").digest(logo.toByteArray()).joinToString("") { "%02x".format(it) }

/**
 * The whole of [source], or null if it is longer than [limit]: whether it says so in [declared]
 * (-1 if it says nothing) or not. No more than one byte over the limit is read.
 */
fun readAtMost(source: BufferedSource, declared: Long, limit: Long = MAX_LOGO_BYTES): ByteArray? =
    if (declared > limit || source.request(limit + 1)) null else source.readByteArray()

/** Whether an image that says it has this size may be decoded. Vector images say none. */
fun decodableSize(width: Int, height: Int) =
    width <= 0 || height <= 0 || width.toLong() * height <= MAX_LOGO_PIXELS

/** What to draw a logo on, from its ARGB pixels. Null if nothing of it can be seen. */
enum class Plate { LIGHT, DARK }

fun plateFor(pixels: IntArray): Plate? {
    var visible = 0
    var light = 0
    for (pixel in pixels) {
        if (pixel ushr 24 < 128) continue
        visible++
        val luminance = 0.2126 * (pixel shr 16 and 0xff) + 0.7152 * (pixel shr 8 and 0xff) + 0.0722 * (pixel and 0xff)
        if (luminance > 200) light++
    }
    if (visible == 0) return null
    // A light drawing on nothing needs a dark plate; a picture with its own white background doesn't
    val seeThrough = visible < pixels.size * 0.95
    return if (seeThrough && light > visible * 0.7) Plate.DARK else Plate.LIGHT
}

/**
 * Decides which downloads to start: only for logos in view, a few at a time, and not again those
 * that failed until [retry]. What was waiting and is no longer in view is forgotten.
 */
class LogoQueue(private val atOnce: Int = LOGOS_AT_ONCE) {
    private var inView = emptyList<String>()
    private val running = HashSet<String>()
    private val done = HashSet<String>()
    private val failed = HashSet<String>()

    /** The logos of the markers in view now. Returns those to download. */
    fun show(logos: List<String>): List<String> {
        inView = logos.distinct()
        return next()
    }

    /** Returns those to download now that there is room. */
    fun finished(logo: String, ok: Boolean): List<String> {
        running -= logo
        if (ok) done += logo else failed += logo
        return next()
    }

    /** Whether the last attempt at this one failed and it is waiting for [retry]. */
    fun hasFailed(logo: String) = logo in failed

    fun retry(): List<String> {
        failed.clear()
        return next()
    }

    private fun next(): List<String> {
        val start = inView.asSequence()
            .filterNot { it in running || it in done || it in failed }
            .take((atOnce - running.size).coerceAtLeast(0))
            .toList()
        running += start
        return start
    }
}
