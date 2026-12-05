package com.wanadolabs.ui.screens.lab

import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.ui.bench.clockSeconds
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

/**
 * One puff of smoke over a part that burned, in bench millimetres and seconds: where it is, how
 * fast it drifts, how old it is ([age]) and how long it lasts ([lifetime]).
 */
class Puff(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    var age: Float,
    val lifetime: Float,
)

/**
 * The ring a hole gives when the learner taps it with the tester: [live] if it has power. [at] is
 * when, on the session's clock.
 */
class Flash(
    val socket: String,
    val live: Boolean,
    val at: Float,
)

/** How long a tested hole's ring shows. */
internal val FLASH_LIFETIME = 900.milliseconds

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
                    // Within a millimetre either side, drifting sideways up to 1.5 mm/s and rising
                    // at 3 to 7 mm/s, for 1.3 to 2.3 s.
                    x = at.x.toFloat() + Random.nextFloat() * 2 - 1,
                    y = at.y.toFloat(),
                    vx = Random.nextFloat() * 3 - 1.5f,
                    vy = -3f - Random.nextFloat() * 4,
                    age = 0f,
                    lifetime = 1.3f + Random.nextFloat(),
                )
            )
        }
    }

    /** The ring round [socket], tapped at [now] on the session's clock. */
    fun flash(
        socket: String,
        live: Boolean,
        now: Float,
    ) {
        flashes.add(Flash(socket, live, now))
    }

    /** Moves the smoke on by [seconds] and drops whatever has faded by [now]. */
    fun step(seconds: Float, now: Float) {
        for (puff in smoke) {
            puff.age += seconds
            puff.x += puff.vx * seconds
            puff.y += puff.vy * seconds
        }
        smoke.removeAll { it.age >= it.lifetime }
        flashes.removeAll { now - it.at > FLASH_LIFETIME.clockSeconds }
    }

    private companion object {
        const val PUFFS_PER_BURN = 14
    }
}
