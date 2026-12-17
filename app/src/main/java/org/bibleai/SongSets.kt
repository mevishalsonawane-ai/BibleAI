package org.bibleai

/*
 * Song sets: every song in a service, presented back to back in one presentation. The service plan is the set,
 * so its order (and any change to it) is what the congregation sees.
 */

/** One slide of a set: the song it belongs to ([song], an index into the set), its text, and where it sits in that song. */
data class SetSlide(val song: Int, val text: String, val number: Int, val count: Int)

/** The slides of every song in turn. A song with no lyric lines still gets one slide, its title. */
fun setSlides(songs: List<WorshipSong>, mode: String): List<SetSlide> = songs.flatMapIndexed { i, song ->
    val slides = worshipSlides(song, mode).ifEmpty { listOf(song.title) }
    slides.mapIndexed { n, text -> SetSlide(i, text, n, slides.size) }
}

/**
 * The songs a service lists, in order. Songs are found by id; older services (and the starting service) list a
 * bundled song by its title. A song deleted from this phone is left out.
 */
fun serviceSongs(items: List<ServiceItem>, catalog: Map<String, WorshipSong>): List<WorshipSong> =
    items.filter { it.target == "Lyrics" }.mapNotNull { item -> catalog[item.key] ?: catalog.values.firstOrNull { it.title == item.key } }

/** The service whose songs are presented: the published order when there is one, otherwise the draft being planned. */
fun serviceToPresent(published: List<ServiceItem>?, draft: List<ServiceItem>): List<ServiceItem> =
    published?.takeIf { it.isNotEmpty() } ?: draft

/** The first slide of the next song, or [index] itself when this is the last song. */
fun nextSongStart(slides: List<SetSlide>, index: Int): Int {
    val song = slides.getOrNull(index)?.song ?: return index
    val next = slides.indexOfFirst { it.song > song }
    return if (next < 0) index else next
}

/** The next song's index in the set when [index] is the last slide of a song that has one after it; otherwise null. */
fun upNext(slides: List<SetSlide>, index: Int): Int? {
    val slide = slides.getOrNull(index) ?: return null
    return if (slide.number == slide.count - 1 && index < slides.lastIndex) slides[index + 1].song else null
}

/** The credit (writer, source or licence) shown under a song's first slide; empty on its other slides or when it has none. */
fun slideCredit(slide: SetSlide, song: WorshipSong): String =
    if (slide.number == 0) song.credit.trim() else ""
