package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString

private const val MAX_CHUNK_LINES = 5_000

internal class OutputChunkSplitter {
    fun split(text: AnnotatedString): List<AnnotatedString> {
        val chunks = mutableListOf<AnnotatedString>()
        val spans = text.spanStyles
        var spanIndex = 0
        var start = 0
        var separator = text.text.indexOf("\n\n")
        while (true) {
            val sectionEnd = if (separator >= 0 && separator + 2 < text.length) separator + 1 else text.length
            var newline = start - 1
            var lineCount = 0
            while (lineCount < MAX_CHUNK_LINES && newline < sectionEnd) {
                val next = text.text.indexOf('\n', newline + 1)
                newline = if (next < 0 || next >= sectionEnd) sectionEnd else next
                lineCount++
            }
            val end =
                if (newline < sectionEnd && newline + 1 < sectionEnd) {
                    newline
                } else {
                    sectionEnd
                }
            if (start == 0 && end == text.length) return listOf(text)
            val chunk =
                buildAnnotatedString {
                    append(text.text, start, end)
                    while (spanIndex < spans.size && spans[spanIndex].end <= start) spanIndex++
                    var index = spanIndex
                    while (index < spans.size && spans[index].start < end) {
                        val span = spans[index]
                        addStyle(span.item, maxOf(span.start, start) - start, minOf(span.end, end) - start)
                        index++
                    }
                }
            chunks.add(chunk)
            if (end == text.length) break
            // SelectionContainer inserts a newline when copying between Text components.
            start = end + 1
            if (end == sectionEnd) separator = text.text.indexOf("\n\n", start)
        }
        return chunks
    }
}
