package com.alaminitbd.onecreatorsoft.ui.lyrics

import com.alaminitbd.onecreatorsoft.data.ChordPlacement
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsLineEntity
import java.util.Locale

enum class ChordQuality(
    val suffix: String,
    val displayName: String,
    val intervals: List<Int>
) {
    MAJOR("", "Major", listOf(0, 4, 7)),
    MINOR("m", "Minor", listOf(0, 3, 7)),
    SEVENTH("7", "7th", listOf(0, 4, 7, 10)),
    MAJOR_SEVENTH("maj7", "Major 7", listOf(0, 4, 7, 11)),
    MINOR_SEVENTH("m7", "Minor 7", listOf(0, 3, 7, 10)),
    SUS2("sus2", "Sus2", listOf(0, 2, 7)),
    SUS4("sus4", "Sus4", listOf(0, 5, 7)),
    DIMINISHED("dim", "Dim", listOf(0, 3, 6)),
    AUGMENTED("aug", "Aug", listOf(0, 4, 8))
}

data class ParsedChord(
    val rootNote: String,
    val quality: ChordQuality,
    val slashBass: String? = null
) {
    fun format(): String {
        val base = "$rootNote${quality.suffix}"
        return if (!slashBass.isNullOrBlank()) "$base/$slashBass" else base
    }
}

data class ChordDefinition(
    val symbol: String,
    val root: String,
    val quality: ChordQuality,
    val guitarFrets: String,
    val guitarPositionNote: String,
    val pianoNotes: List<String>
)

object ChordMusicEngine {

    val SHARP_NOTES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    val FLAT_NOTES = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    val ALL_KEYS = listOf(
        "C", "C#", "Db", "D", "Eb", "E", "F", "F#", "Gb", "G", "Ab", "A", "Bb", "B",
        "Am", "Bbm", "Bm", "Cm", "C#m", "Dm", "Ebm", "Em", "Fm", "F#m", "Gm", "G#m"
    )

    private val FLAT_PREFERRING_ROOTS = setOf("F", "Bb", "Eb", "Ab", "Db", "Gb", "Dm", "Gm", "Cm", "Fm", "Bbm", "Ebm")

    private val NOTE_TO_SEMITONE = mapOf(
        "C" to 0, "B#" to 0,
        "C#" to 1, "Db" to 1,
        "D" to 2,
        "D#" to 3, "Eb" to 3,
        "E" to 4, "Fb" to 4,
        "F" to 5, "E#" to 5,
        "F#" to 6, "Gb" to 6,
        "G" to 7,
        "G#" to 8, "Ab" to 8,
        "A" to 9,
        "A#" to 10, "Bb" to 10,
        "B" to 11, "Cb" to 11
    )

    private val GUITAR_FRET_OVERRIDES = mapOf(
        "C" to ("x32010" to "Open C"),
        "Cm" to ("x35543" to "3rd fret barre"),
        "C7" to ("x32310" to "Open C7"),
        "Cmaj7" to ("x32000" to "Open Cmaj7"),
        "Cm7" to ("x35343" to "3rd fret barre"),
        "Csus2" to ("x30013" to "Open Csus2"),
        "Csus4" to ("x33011" to "Open Csus4"),
        "D" to ("xx0232" to "Open D"),
        "Dm" to ("xx0231" to "Open Dm"),
        "D7" to ("xx0212" to "Open D7"),
        "Dmaj7" to ("xx0222" to "Open Dmaj7"),
        "Dm7" to ("xx0211" to "Open Dm7"),
        "Dsus2" to ("xx0230" to "Open Dsus2"),
        "Dsus4" to ("xx0233" to "Open Dsus4"),
        "E" to ("022100" to "Open E"),
        "Em" to ("022000" to "Open Em"),
        "E7" to ("020100" to "Open E7"),
        "Emaj7" to ("021100" to "Open Emaj7"),
        "Em7" to ("022030" to "Open Em7"),
        "Esus2" to ("024400" to "Open Esus2"),
        "Esus4" to ("022200" to "Open Esus4"),
        "F" to ("133211" to "1st fret barre"),
        "Fm" to ("133111" to "1st fret barre"),
        "F7" to ("131211" to "1st fret barre"),
        "Fmaj7" to ("xx3210" to "Open Fmaj7"),
        "Fm7" to ("131111" to "1st fret barre"),
        "Fsus2" to ("xx3011" to "1st pos Fsus2"),
        "Fsus4" to ("133311" to "1st fret barre"),
        "G" to ("320003" to "Open G"),
        "Gm" to ("355333" to "3rd fret barre"),
        "G7" to ("320001" to "Open G7"),
        "Gmaj7" to ("320002" to "Open Gmaj7"),
        "Gm7" to ("353333" to "3rd fret barre"),
        "Gsus2" to ("300033" to "Open Gsus2"),
        "Gsus4" to ("330013" to "Open Gsus4"),
        "A" to ("x02220" to "Open A"),
        "Am" to ("x02210" to "Open Am"),
        "A7" to ("x02020" to "Open A7"),
        "Amaj7" to ("x02120" to "Open Amaj7"),
        "Am7" to ("x02010" to "Open Am7"),
        "Asus2" to ("x02200" to "Open Asus2"),
        "Asus4" to ("x02230" to "Open Asus4"),
        "Bb" to ("x13331" to "1st fret barre"),
        "Bbm" to ("x13321" to "1st fret barre"),
        "B" to ("x24442" to "2nd fret barre"),
        "Bm" to ("x24432" to "2nd fret barre"),
        "B7" to ("x21202" to "Open B7"),
        "Bmaj7" to ("x24342" to "2nd fret barre"),
        "Bm7" to ("x24232" to "2nd fret barre"),
        "Bsus2" to ("x24422" to "2nd fret barre"),
        "Bsus4" to ("x24452" to "2nd fret barre")
    )

    val CHORD_LIBRARY: List<ChordDefinition> by lazy {
        val displayRoots = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        buildList {
            for (root in displayRoots) {
                for (quality in ChordQuality.entries) {
                    val symbol = "$root${quality.suffix}"
                    val piano = computePianoNotes(root, quality)
                    val (frets, pos) = GUITAR_FRET_OVERRIDES[symbol] ?: estimateMovableGuitarShape(root, quality)
                    add(
                        ChordDefinition(
                            symbol = symbol,
                            root = root,
                            quality = quality,
                            guitarFrets = frets,
                            guitarPositionNote = pos,
                            pianoNotes = piano
                        )
                    )
                }
            }
        }
    }

    fun searchChordLibrary(query: String, qualityFilter: ChordQuality? = null): List<ChordDefinition> {
        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        return CHORD_LIBRARY.filter { def ->
            val matchesQuality = qualityFilter == null || def.quality == qualityFilter
            val matchesText = normalizedQuery.isBlank() ||
                def.symbol.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                def.quality.displayName.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                def.pianoNotes.joinToString(" ").lowercase(Locale.ROOT).contains(normalizedQuery)
            matchesQuality && matchesText
        }
    }

    fun parseChord(rawSymbol: String): ParsedChord? {
        val trimmed = rawSymbol.trim()
        if (trimmed.isBlank()) return null

        val slashParts = trimmed.split('/', limit = 2)
        val mainPart = slashParts[0].trim()
        val bassPart = slashParts.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }

        if (mainPart.isEmpty()) return null
        val rootChar = mainPart[0].uppercaseChar()
        if (rootChar !in 'A'..'G') return null

        val accidental = when (mainPart.getOrNull(1)) {
            '#', '♯' -> "#"
            'b', '♭' -> "b"
            else -> ""
        }
        val root = "$rootChar$accidental"
        val rest = mainPart.substring(root.length)

        val quality = when {
            rest.isEmpty() || rest.equals("maj", ignoreCase = true) -> ChordQuality.MAJOR
            rest == "m" || rest.equals("min", ignoreCase = true) -> ChordQuality.MINOR
            rest == "7" || rest == "dom7" -> ChordQuality.SEVENTH
            rest.equals("maj7", ignoreCase = true) || rest == "M7" -> ChordQuality.MAJOR_SEVENTH
            rest == "m7" || rest.equals("min7", ignoreCase = true) -> ChordQuality.MINOR_SEVENTH
            rest.equals("sus2", ignoreCase = true) -> ChordQuality.SUS2
            rest.equals("sus4", ignoreCase = true) || rest.equals("sus", ignoreCase = true) -> ChordQuality.SUS4
            rest.equals("dim", ignoreCase = true) || rest == "°" -> ChordQuality.DIMINISHED
            rest.equals("aug", ignoreCase = true) || rest == "+" -> ChordQuality.AUGMENTED
            else -> return null
        }

        val normalizedBass = bassPart?.let { b ->
            val bRoot = b.firstOrNull()?.uppercaseChar() ?: return null
            if (bRoot !in 'A'..'G') return null
            val bAcc = when (b.getOrNull(1)) {
                '#', '♯' -> "#"
                'b', '♭' -> "b"
                else -> ""
            }
            val parsedBass = "$bRoot$bAcc"
            if (b.length > parsedBass.length) return null
            parsedBass
        }

        return ParsedChord(rootNote = root, quality = quality, slashBass = normalizedBass)
    }

    fun transposeNote(note: String, semitones: Int, preferFlats: Boolean): String {
        val semitone = NOTE_TO_SEMITONE[note] ?: return note
        val target = ((semitone + semitones) % 12 + 12) % 12
        return if (preferFlats) FLAT_NOTES[target] else SHARP_NOTES[target]
    }

    fun transposeChord(chordSymbol: String, semitones: Int, preferFlats: Boolean? = null): String {
        val normalizedShift = ((semitones % 12) + 12) % 12
        if (normalizedShift == 0) return chordSymbol.trim()
        val parsed = parseChord(chordSymbol) ?: return chordSymbol.trim()
        val useFlats = preferFlats ?: (parsed.rootNote.endsWith("b") || parsed.rootNote in FLAT_PREFERRING_ROOTS)
        val newRoot = transposeNote(parsed.rootNote, normalizedShift, useFlats)
        val newBass = parsed.slashBass?.let { transposeNote(it, normalizedShift, useFlats) }
        return ParsedChord(rootNote = newRoot, quality = parsed.quality, slashBass = newBass).format()
    }

    fun transposeKey(key: String, semitones: Int): String {
        val trimmed = key.trim()
        if (trimmed.isBlank()) return key
        val parsed = parseChord(trimmed) ?: return key
        val preferFlats = parsed.rootNote.endsWith("b") || parsed.rootNote in FLAT_PREFERRING_ROOTS
        val newRoot = transposeNote(parsed.rootNote, semitones, preferFlats)
        return if (parsed.quality == ChordQuality.MINOR) "${newRoot}m" else newRoot
    }

    /**
     * Transposes all chord placements and songKey cleanly WITHOUT mutating any lyric text.
     */
    fun transposeAggregateChords(aggregate: LyricsDocumentAggregate, semitones: Int): LyricsDocumentAggregate {
        val shift = semitones % 12
        if (shift == 0) return aggregate

        val newKey = transposeKey(aggregate.document.songKey, shift)
        val preferFlats = newKey.contains('b') || newKey in FLAT_PREFERRING_ROOTS

        val updatedSections = aggregate.sections.map { swl ->
            val updatedLines = swl.lines.map { line ->
                val decoded = ChordPlacementCodec.decode(line.chordsJson)
                if (decoded.isEmpty()) {
                    line
                } else {
                    val transposed = decoded.map { cp ->
                        cp.copy(chordSymbol = transposeChord(cp.chordSymbol, shift, preferFlats))
                    }
                    line.copy(chordsJson = ChordPlacementCodec.encode(transposed))
                }
            }
            swl.copy(lines = updatedLines)
        }

        return aggregate.copy(
            document = aggregate.document.copy(
                songKey = newKey,
                updatedAt = System.currentTimeMillis()
            ),
            sections = updatedSections
        )
    }

    fun formatChordOverlayLine(lineText: String, chords: List<ChordPlacement>): String {
        if (chords.isEmpty()) return ""
        val sorted = chords.sortedBy { it.charOffset }
        val sb = StringBuilder()
        for (chord in sorted) {
            val targetPos = chord.charOffset.coerceIn(0, maxOf(lineText.length + 12, chord.charOffset))
            while (sb.length < targetPos) {
                sb.append(' ')
            }
            if (sb.isNotEmpty() && sb.last() != ' ') {
                sb.append(' ')
            }
            sb.append(chord.chordSymbol)
        }
        return sb.toString().trimEnd()
    }

    fun formatLineInlineBracketed(line: LyricsLineEntity): String {
        val chords = ChordPlacementCodec.decode(line.chordsJson)
        if (chords.isEmpty()) return line.text
        val text = line.text
        val sorted = chords.sortedByDescending { it.charOffset }
        val sb = StringBuilder(text)
        for (chord in sorted) {
            val insertAt = chord.charOffset.coerceIn(0, sb.length)
            sb.insert(insertAt, "[${chord.chordSymbol}]")
        }
        return sb.toString()
    }

    fun computePianoNotes(root: String, quality: ChordQuality): List<String> {
        val rootSemitone = NOTE_TO_SEMITONE[root] ?: 0
        val preferFlats = root.endsWith("b") || root in FLAT_PREFERRING_ROOTS
        return quality.intervals.map { interval ->
            val noteIndex = (rootSemitone + interval) % 12
            if (preferFlats) FLAT_NOTES[noteIndex] else SHARP_NOTES[noteIndex]
        }
    }

    private fun estimateMovableGuitarShape(root: String, quality: ChordQuality): Pair<String, String> {
        val rootSemitone = NOTE_TO_SEMITONE[root] ?: 0
        val eFret = ((rootSemitone - 4) + 12) % 12
        val base = if (eFret == 0) 12 else eFret
        val shape = when (quality) {
            ChordQuality.MAJOR -> "${base}-${base + 2}-${base + 2}-${base + 1}-${base}-${base}"
            ChordQuality.MINOR -> "${base}-${base + 2}-${base + 2}-${base}-${base}-${base}"
            ChordQuality.SEVENTH -> "${base}-${base + 2}-${base}-${base + 1}-${base}-${base}"
            ChordQuality.MAJOR_SEVENTH -> "${base}-x-${base + 1}-${base + 1}-${base}-x"
            ChordQuality.MINOR_SEVENTH -> "${base}-x-${base}-${base}-${base}-x"
            ChordQuality.SUS2 -> "x-${((rootSemitone - 9) + 12) % 12}-${((rootSemitone - 9) + 12) % 12 + 2}-${((rootSemitone - 9) + 12) % 12 + 2}-x-x"
            ChordQuality.SUS4 -> "${base}-${base + 2}-${base + 2}-${base + 2}-${base}-${base}"
            ChordQuality.DIMINISHED -> "x-${((rootSemitone - 9) + 12) % 12}-${((rootSemitone - 9) + 12) % 12 + 1}-${((rootSemitone - 9) + 12) % 12 - 1}-${((rootSemitone - 9) + 12) % 12 + 1}-x"
            ChordQuality.AUGMENTED -> "x-${base + 1}-${base + 1}-${base}-${base + 1}-x"
        }
        return shape to "Fret $base movable shape"
    }
}
