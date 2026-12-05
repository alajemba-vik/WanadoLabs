package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin

/** Disjoint sets of names: [union] joins two sets, [find] names the set one belongs to. */
class UnionFind {
    private val parent = HashMap<String, String>()

    fun find(name: String): String {
        var root = name
        while (true) {
            val up = parent[root] ?: break
            if (up == root) break
            root = up
        }
        // Point everything on the way straight at the root, so the next lookup is quick.
        var node = name
        while (node != root) {
            val next = parent[node] ?: break
            parent[node] = root
            node = next
        }
        return root
    }

    fun union(first: String, second: String) {
        val rootA = find(first)
        val rootB = find(second)
        if (rootA != rootB) parent[rootA] = rootB
    }
}

/** The net a board hole (or battery terminal) belongs to: the set its metal strip is in. */
fun UnionFind.netOf(socket: String): String = find(Breadboard.group(socket))

/** Works out which breadboard strips are joined by wires, leads and closed contacts. */
object Nets {
    /** Whether the snap connector is on the battery, so the circuit is powered. */
    fun connectorOn(scene: Scene): Boolean = scene.parts.any(::snapped)

    private fun snapped(part: Part): Boolean =
        part.type == Type.CONNECTOR && part.pins[Pin.CAP] == Breadboard.BATTERY

    fun build(scene: Scene): UnionFind {
        val nets = UnionFind()
        fun strip(part: Part, pin: String): String? = part.pins[pin]?.let { Breadboard.group(it) }
        // Switch and button contacts are only joined once every pin is in the board.
        fun join(
            part: Part,
            from: String,
            to: String,
        ) = nets.union(checkNotNull(strip(part, from)), checkNotNull(strip(part, to)))
        for (part in scene.parts) {
            if (part.inTray) continue
            when (part.type) {
                Type.CONNECTOR ->
                    if (snapped(part)) {
                        strip(part, Pin.RED)?.let { nets.union(Breadboard.BATTERY_PLUS, it) }
                        strip(part, Pin.BLACK)?.let { nets.union(Breadboard.BATTERY_MINUS, it) }
                    }
                Type.JUMPER -> {
                    val from = strip(part, Pin.A)
                    val to = strip(part, Pin.B)
                    if (from != null && to != null) nets.union(from, to)
                }
                Type.SWITCH ->
                    if (part.allPinsSet()) {
                        if (part.flag(PartKey.SWITCH_SIDE)) join(part, Pin.P2, Pin.P3)
                        else join(part, Pin.P1, Pin.P2)
                    }
                Type.BUTTON ->
                    if (part.allPinsSet()) {
                        join(part, Pin.A1, Pin.A2)
                        join(part, Pin.B1, Pin.B2)
                        if (part.flag(PartKey.PRESSED)) join(part, Pin.A1, Pin.B1)
                    }
            }
        }
        return nets
    }
}
