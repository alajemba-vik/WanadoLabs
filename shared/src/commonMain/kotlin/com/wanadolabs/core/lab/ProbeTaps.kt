package com.wanadolabs.core.lab

/** The holes tapped so far in a lab's probe steps, split by what each tap found. */
internal class ProbeTaps {
    private val live = LinkedHashSet<String>()
    private val dead = LinkedHashSet<String>()

    val liveCount: Int
        get() = live.size

    val deadCount: Int
        get() = dead.size

    /** Every hole tapped, live or dead. */
    val tested: Set<String>
        get() = live + dead

    /** The holes that turned out to be live. */
    val liveSockets: Set<String>
        get() = live

    fun record(socket: String, isLive: Boolean) {
        if (isLive) live.add(socket) else dead.add(socket)
    }

    /** Whether [step]'s "need" is met: enough live and dead holes found. */
    fun satisfy(step: StepSpec): Boolean = live.size >= step.needLive && dead.size >= step.needDead

    fun clear() {
        live.clear()
        dead.clear()
    }
}
