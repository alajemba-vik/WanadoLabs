package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.scene.PointMm
import kotlin.random.Random

/** One puff of smoke over a part that burned, in bench millimetres and seconds. */
class Puff(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    var life: Float,
    val max: Float,
)

/** The ring a hole gives when the learner taps it with the tester: [live] if it has power. */
class Flash(
    val socket: String,
    val live: Boolean,
    val at: Float,
)

/**
 * The short-lived things drawn over the bench: smoke where a part burned and the flash of a tested
 * hole. The bench reads both lists while drawing; the session ages them every frame.
 */
internal class BenchEffects {
    val smoke = ArrayList<Puff>()
    val flashes = ArrayList<Flash>()

    fun clear() {
        smoke.clear()
        flashes.clear()
    }

    /** A cloud of smoke rising from [at]. */
    fun smokeAt(at: PointMm) {
        repeat(PUFFS_PER_BURN) {
            smoke.add(
                Puff(
                    at.x.toFloat() + Random.nextFloat() * 2 - 1,
                    at.y.toFloat(),
                    Random.nextFloat() * 3 - 1.5f,
                    -3f - Random.nextFloat() * 4,
                    0f,
                    1.3f + Random.nextFloat(),
                )
            )
        }
    }

    fun flash(
        socket: String,
        live: Boolean,
        now: Float,
    ) {
        flashes.add(Flash(socket, live, now))
    }

    /** Moves the smoke on by [dtSec] and drops whatever has faded by [now]. */
    fun step(dtSec: Float, now: Float) {
        val puffs = smoke.iterator()
        while (puffs.hasNext()) {
            val puff = puffs.next()
            puff.life += dtSec
            puff.x += puff.vx * dtSec
            puff.y += puff.vy * dtSec
            if (puff.life >= puff.max) puffs.remove()
        }
        flashes.removeAll { now - it.at > FLASH_SECONDS }
    }

    private companion object {
        const val PUFFS_PER_BURN = 14
        const val FLASH_SECONDS = 0.9f
    }
}
