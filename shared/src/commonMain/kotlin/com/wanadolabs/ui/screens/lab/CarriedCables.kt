package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.ui.bench.FieldRenderer

/**
 * Cables plugged into a part go where the part goes: a graphics card moved to another slot takes
 * its power and display cables with it, and one lifted out of its slot leaves their plugs lying
 * where its sockets were, so no cable stays drawn plugged into nothing.
 */
internal class CarriedCables(
    private val runner: LabRunner,
    private val renderer: FieldRenderer,
) {
    /** Runs [move] on [partId], then brings the cable ends that were in its sockets along. */
    fun follow(partId: String, move: () -> Boolean): Boolean {
        val part = runner.scene.part(partId) ?: return move()
        val before = renderer.carriedSockets(part)
        if (before.isEmpty()) return move()
        val plugged = pluggedInto(before, partId)
        if (!move()) return false
        val after = if (part.inTray) emptyList() else renderer.carriedSockets(part)
        for ((index, ends) in plugged.withIndex()) {
            val to = after.getOrNull(index)
            for ((cable, pin) in ends) {
                if (to != null && runner.setPin(cable, pin, to)) continue
                val where = runner.field.socketPos(runner.scene.workspace, before[index])
                if (where != null) runner.rest(cable, mapOf(pin to where))
                else runner.setPin(cable, pin, null)
            }
        }
        return true
    }

    /** For each of [sockets], the (part, pin) ends plugged into it, other than [partId]'s own. */
    fun pluggedInto(sockets: List<String>, partId: String): List<List<Pair<String, String>>> =
        sockets.map { socket ->
            runner.scene.parts
                .filter { it.id != partId }
                .flatMap { other ->
                    other.pins.filter { it.value == socket }.keys.map { other.id to it }
                }
        }
}
