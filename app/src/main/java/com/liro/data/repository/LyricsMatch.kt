package com.liro.data.repository

import com.liro.data.remote.lrclib.LrcLibEntry
import com.liro.model.INSTRUMENTAL
import com.liro.model.LyricLine
import com.liro.model.Song
import java.text.Normalizer
import kotlin.math.abs

/** Sin tildes, signos ni lo que va entre paréntesis («(Official Video)», «[Remastered]»). */
internal fun normalize(text: String): String {
    val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()
    val short = plain.replace(BRACKETS, " ").replace(NOT_WORD, " ").trim()
    // Un título entero entre paréntesis se queda como está.
    return short.ifEmpty { plain.replace(NOT_WORD, " ").trim() }
}

private val MARKS = Regex("""\p{M}+""")
private val BRACKETS = Regex("""\([^)]*\)|\[[^]]*]""")
private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")
private val DASH = Regex("""\s[-–—]\s""")
private val FEATURING = Regex("""\s(feat|ft|featuring)\b.*""", RegexOption.IGNORE_CASE)

private fun words(text: String): Set<String> = normalize(text).split(' ').filterTo(mutableSetOf()) { it.isNotEmpty() }

/** «Karol G y Shakira», «Bad Bunny & Bomba Estéreo»: cada uno por su lado. */
private fun artists(credit: String): List<Set<String>> =
    credit.split(ARTIST_SEPARATOR).map(::words).filter { it.isNotEmpty() }

private val ARTIST_SEPARATOR = Regex("""\s*(?:,|&|/|;|\sy\s|\sand\s|\sx\s|\sfeat\.?\s|\sft\.?\s)\s*""", RegexOption.IGNORE_CASE)

/** El primer artista, para buscar: LRCLIB no siempre apunta a los invitados. */
internal fun mainArtist(credit: String): String = credit.split(ARTIST_SEPARATOR).firstOrNull { it.isNotBlank() }.orEmpty().trim()

/** Lo que una subida añade al título sin cambiar la canción. */
private val NOISE = setOf(
    "official", "oficial", "video", "videoclip", "clip", "music", "musical", "audio", "lyric", "lyrics", "letra", "letras", "hd", "hq",
    "4k", "remaster", "remastered", "remasterizado", "visualizer", "sub", "subtitulado", "subtitulada", "espanol", "ingles", "version",
    "album", "con", "y", "and", "x", "the",
)

/**
 * El primer filtro: ¿[title] de [artist] es la misma canción que [song]? Todo el título tiene que estar en el de la canción, al
 * menos uno de los artistas también (en los videos va muchas veces en el título), y no puede sobrar nada con significado:
 * «Perfect» no es «Perfect Strangers».
 */
internal fun sameSong(song: Song, title: String, artist: String): Boolean {
    val songTitle = words(song.title.replace(FEATURING, ""))
    val have = songTitle + words(song.artist)
    val wanted = words(title.replace(FEATURING, ""))
    val credits = artists(artist)
    if (wanted.isEmpty() || !have.containsAll(wanted) || credits.none { have.containsAll(it) }) return false
    // Tras «|» van el disco o el canal; en «A, B - Canción», quienes la cantan, aunque el crédito solo nombre a uno.
    val own = song.title.substringBefore('|')
    val singers = words(own.split(DASH, limit = 2).takeIf { it.size == 2 }?.first().orEmpty())
        .takeIf { named -> credits.any { named.containsAll(it) } }.orEmpty()
    val extra = words(own.replace(FEATURING, "")) - wanted - singers - credits.flatten().toSet() - words(song.artist) - NOISE - VERSION_WORDS
    return extra.isEmpty() && ("remix" in versions(song.title)) == ("remix" in versions(title))
}

/** En vivo, cover, ralentizada…: la letra es la misma, pero sus tiempos no. */
internal fun sameVersion(a: String, b: String): Boolean = versions(a) == versions(b)

/** Ralentizada o acelerada respecto a la otra: no hay un desfase que valga. */
internal fun sameTempo(a: String, b: String): Boolean = (versions(a) intersect TEMPO) == (versions(b) intersect TEMPO)

private val TEMPO = setOf("slow", "fast")

private fun versions(title: String): Set<String> =
    Normalizer.normalize(title, Normalizer.Form.NFD).replace(MARKS, "").lowercase().let { plain ->
        VERSIONS.filterValues { it.containsMatchIn(plain) }.keys
    }

private val VERSIONS = mapOf(
    "live" to Regex("""\b(live|en vivo|en directo|concierto|concert|unplugged)\b"""),
    "slow" to Regex("""\b(slowed|reverb)\b"""),
    "fast" to Regex("""\b(sped up|speed up|nightcore)\b"""),
    "cover" to Regex("""\bcover\b"""),
    "remix" to Regex("""\bremix\b"""),
    "karaoke" to Regex("""\b(karaoke|instrumental)\b"""),
    "acoustic" to Regex("""\b(acoustic|acustic[oa])\b"""),
)

private val VERSION_WORDS = setOf(
    "live", "en", "vivo", "directo", "concierto", "concert", "unplugged", "slowed", "reverb", "sped", "speed", "up", "nightcore", "cover",
    "remix", "karaoke", "instrumental", "acoustic", "acustico", "acustica",
)

/** Dos grabaciones de la misma duración (los servicios redondean distinto). */
internal fun sameDuration(a: Double, b: Double): Boolean = a > 0 && b > 0 && abs(a - b) <= 2.0

/** Lee LRC: `[mm:ss.cc]frase`, con varios tiempos por frase si se repite. Lo que no tenga esa forma se ignora. */
internal fun parseLrc(lrc: String): List<LyricLine> {
    val lines = lrc.lineSequence().flatMap { raw ->
        val stamps = STAMP_PREFIX.find(raw.trim())?.value ?: return@flatMap emptySequence()
        val text = raw.trim().removePrefix(stamps).trim().ifEmpty { INSTRUMENTAL }
        STAMP.findAll(stamps).map { LyricLine((it.groupValues[1].toLong() * 60_000) + (it.groupValues[2].toDouble() * 1000).toLong(), text) }
    }.sortedBy { it.startMs }.toList()
    // Una línea vacía cierra la frase anterior; solo es un tramo sin voz si dura.
    return lines.filterIndexed { i, line ->
        line.text != INSTRUMENTAL || (i < lines.lastIndex && lines[i + 1].startMs - line.startMs >= INSTRUMENTAL_MIN_MS)
    }
}

private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2}(?:\.\d{1,3})?)]""")
private val STAMP_PREFIX = Regex("""^(?:\[\d{1,3}:\d{1,2}(?:\.\d{1,3})?]\s*)+""")
private const val INSTRUMENTAL_MIN_MS = 4_000L

/** Sin tiempos: una frase por línea. */
internal fun parsePlain(text: String): List<LyricLine> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(0, it) }

/** Lo contrario de [parseLrc]: así se guarda. */
internal fun toLrc(lines: List<LyricLine>): String = lines.joinToString("\n") {
    "[%02d:%02d.%03d]%s".format(java.util.Locale.ROOT, it.startMs / 60_000, it.startMs / 1000 % 60, it.startMs % 1000, it.text)
}

/**
 * Cuánto más tarde va [candidate] que [reference], comparando las frases que son la misma; null si no son la misma letra o si el desfase
 * cambia por el camino (el video corta o alarga la canción).
 */
internal fun offsetMs(candidate: List<LyricLine>, reference: List<LyricLine>): Long? {
    val texts = reference.map { phrase(it.text) }
    val offsets = mutableListOf<Long>()
    var from = 0
    for (line in candidate) {
        val text = phrase(line.text)
        val match = (from until minOf(from + LOOK_AHEAD, texts.size)).firstOrNull { samePhrase(text, texts[it]) } ?: continue
        offsets += line.startMs - reference[match].startMs
        from = match + 1
    }
    if (offsets.size < MIN_MATCHES || offsets.size * 2 < minOf(candidate.size, reference.size)) return null
    val median = offsets.sorted()[offsets.size / 2]
    val steady = offsets.count { abs(it - median) <= OFFSET_TOLERANCE_MS }
    return median.takeIf { steady >= offsets.size * 0.8 }
}

/** Cada quien transcribe a su manera («mucha' novia'», «muchas novias»): sin las eses finales y con que coincidan casi todas las palabras. */
private fun phrase(text: String): Set<String> = words(text).mapTo(mutableSetOf()) { it.removeSuffix("s") }

private fun samePhrase(a: Set<String>, b: Set<String>): Boolean =
    a.isNotEmpty() && b.isNotEmpty() && a.count { it in b } >= maxOf(a.size, b.size) * 0.6

private const val LOOK_AHEAD = 6
private const val MIN_MATCHES = 5
private const val OFFSET_TOLERANCE_MS = 2_000L
/** Menos que esto es la misma sincronización. */
private const val COPY_MS = 1_500L

/**
 * Los tiempos de un video que dura distinto que la canción ([reference]). En LRCLIB la mayoría de esas entradas son copias de los de
 * la canción y van mal (Imitadora: 63 s de adelanto): por eso no se vota. Solo cuentan las desplazadas respecto a la canción; de
 * ellas, el grupo que más coincide.
 */
internal fun pickShifted(candidates: List<List<LyricLine>>, reference: List<LyricLine>): List<LyricLine>? {
    val shifted = candidates.mapNotNull { c -> offsetMs(c, reference)?.takeIf { abs(it) > COPY_MS }?.let { c to it } }
    return shifted.maxByOrNull { (_, offset) -> shifted.count { abs(it.second - offset) <= OFFSET_TOLERANCE_MS } }?.first
}

/** Sin canción con la que comparar, solo si todas dicen lo mismo. */
internal fun pickAgreed(candidates: List<List<LyricLine>>): List<LyricLine>? {
    val first = candidates.firstOrNull() ?: return null
    return first.takeIf { candidates.drop(1).all { c -> offsetMs(c, first)?.let { abs(it) <= COPY_MS } == true } }
}

/** Las entradas de LRCLIB que son [song]. */
internal fun List<LrcLibEntry>.of(song: Song): List<LrcLibEntry> = filter { sameSong(song, it.title, it.artist) }
