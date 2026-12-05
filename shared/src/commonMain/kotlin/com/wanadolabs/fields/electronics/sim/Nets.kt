package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene

class UnionFind {
    private val parent = HashMap<String, String>()

    fun find(x: String): String {
        var r = x
        while (true) {
            val p = parent[r] ?: break
            if (p == r) break
            r = p
        }
        var c = x
        while (c != r) {
            val n = parent[c] ?: break
            parent[c] = r
            c = n
        }
        return r
    }

    fun union(a: String, b: String) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) parent[ra] = rb
    }
}

/** Works out which breadboard strips are joined by wires, leads and closed contacts. */
object Nets {
    fun connectorOn(scene: Scene): Boolean =
        scene.parts.any { it.type == "connector" && it.pins["cap"] == "BAT" }

    fun hasConnector(scene: Scene): Boolean = scene.parts.any { it.type == "connector" }

    fun build(scene: Scene): UnionFind {
        val uf = UnionFind()
        fun g(p: Part, pin: String): String? = p.pins[pin]?.let { Breadboard.group(it) }
        for (p in scene.parts) {
            if (p.inTray) continue
            when (p.type) {
                "connector" ->
                    if (p.pins["cap"] == "BAT") {
                        g(p, "red")?.let { uf.union("BAT+", it) }
                        g(p, "black")?.let { uf.union("BAT-", it) }
                    }
                "jumper" -> {
                    val a = g(p, "a")
                    val b = g(p, "b")
                    if (a != null && b != null) uf.union(a, b)
                }
                "switch" ->
                    if (p.allPinsSet()) {
                        if (p.flag("pos")) uf.union(g(p, "p2")!!, g(p, "p3")!!)
                        else uf.union(g(p, "p1")!!, g(p, "p2")!!)
                    }
                "button" ->
                    if (p.allPinsSet()) {
                        uf.union(g(p, "a1")!!, g(p, "a2")!!)
                        uf.union(g(p, "b1")!!, g(p, "b2")!!)
                        if (p.flag("pressed")) uf.union(g(p, "a1")!!, g(p, "b1")!!)
                    }
            }
        }
        return uf
    }
}
