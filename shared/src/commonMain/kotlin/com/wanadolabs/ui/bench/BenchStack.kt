package com.wanadolabs.ui.bench

import com.wanadolabs.core.scene.Part

/**
 * The order parts lie on the bench, bottom to top. A part the learner moves or uses goes on top of
 * everything in its layer, as on a real desk where the last thing put down lies over the others.
 * Parts nobody has touched yet keep the field's settled order (leads under the parts plugged in
 * beside them). The bench draws in this order and hit-tests in the reverse, so a touch always takes
 * the part drawn on top.
 */
class BenchStack {
    /** When each part was last moved or used, in moves; parts never touched have none. */
    private val raisedAt = HashMap<String, Int>()
    private var moves = 0

    /** Puts [partId] on top of its layer. */
    fun raise(partId: String) {
        raisedAt[partId] = ++moves
    }

    /** Forgets every move, as when the lab starts again. */
    fun clear() {
        raisedAt.clear()
        moves = 0
    }

    /**
     * [items] bottom to top: by the renderer's fixed layer, then parts never touched in their
     * settled order, then touched parts in the order they were last moved.
     */
    fun <T> order(
        items: List<T>,
        renderer: FieldRenderer,
        partOf: (T) -> Part,
    ): List<T> {
        val index = HashMap<String, Int>()
        items.forEachIndexed { i, item -> index[partOf(item).id] = i }
        return items.sortedWith(
            compareBy<T>(
                { renderer.partRenderLayer(partOf(it)) },
                { raisedAt[partOf(it).id] ?: UNTOUCHED },
                { renderer.settledDepth(partOf(it)) },
                { index[partOf(it).id] ?: 0 },
            )
        )
    }

    private companion object {
        /** Sorts parts nobody has touched below every touched part of the same layer. */
        const val UNTOUCHED = 0
    }
}
