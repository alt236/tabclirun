package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.text.AnnotatedString

internal data class OutputMatch(
    val offset: Int,
    val chunkIndex: Int,
    val chunkOffset: Int,
    val length: Int,
)

internal class OutputSearch {
    fun find(
        text: String,
        chunks: List<AnnotatedString>,
        query: String,
        from: Int,
        forward: Boolean,
    ): OutputMatch? {
        if (query.isEmpty()) return null
        val offset =
            if (forward) {
                text
                    .indexOf(query, from.coerceAtLeast(0), ignoreCase = true)
                    .takeIf { it >= 0 }
                    ?: text.indexOf(query, 0, ignoreCase = true)
            } else {
                text
                    .lastIndexOf(query, from.coerceAtMost(text.length), ignoreCase = true)
                    .takeIf { it >= 0 }
                    ?: text.lastIndexOf(query, text.length, ignoreCase = true)
            }
        if (offset < 0) return null
        var start = 0
        chunks.forEachIndexed { index, chunk ->
            val end = start + chunk.length
            if (offset <= end) {
                return OutputMatch(offset, index, offset - start, query.length.coerceAtMost(end - offset))
            }
            start = end + 1
        }
        return null
    }
}
