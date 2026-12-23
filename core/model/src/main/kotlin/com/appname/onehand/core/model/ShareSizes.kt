package com.appname.onehand.core.model

/** The picture sizes offered when sharing, as lengths of the longer side. */
object ShareSizes {
    private val common = listOf(2560, 2048, 1600, 1280, 1024, 800, 640, 480)

    /** The original first, then smaller ones. A small picture gets fractions of itself instead. */
    fun longEdges(original: Int): List<Int> {
        val smaller = common.filter { it <= original * 0.85f }.take(5)
        val extra = if (smaller.size >= 2) emptyList() else listOf(original * 3 / 4, original / 2).filter { it >= 64 }
        return listOf(original) + (smaller + extra).distinct().sortedDescending()
    }
}
