package app.ascend.calisthenics.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/*
 * Animated exercise demonstrations: a figure posed by joint angles, looping between key poses.
 *
 * Angles are in degrees: 0 = pointing down, 90 = forward (the way the figure faces, screen right),
 * 180 = up, -90 = backward. Units: standing height is about 1.
 * Side view for most moves; front view (limbs mirrored left/right) for jacks, star jumps, skaters, cossacks.
 */

private enum class J {
    HIP, NECK, HEAD_C, HEAD, SHOULDER_N, SHOULDER_F, ELBOW_N, WRIST_N, ELBOW_F, WRIST_F,
    HIP_N, HIP_F, KNEE_N, ANKLE_N, TOE_N, KNEE_F, ANKLE_F, TOE_F;

    fun swapSide(): J = when (this) {
        SHOULDER_N -> SHOULDER_F; SHOULDER_F -> SHOULDER_N
        ELBOW_N -> ELBOW_F; ELBOW_F -> ELBOW_N
        WRIST_N -> WRIST_F; WRIST_F -> WRIST_N
        HIP_N -> HIP_F; HIP_F -> HIP_N
        KNEE_N -> KNEE_F; KNEE_F -> KNEE_N
        ANKLE_N -> ANKLE_F; ANKLE_F -> ANKLE_N
        TOE_N -> TOE_F; TOE_F -> TOE_N
        else -> this
    }
}

/** One key pose. "N" = near side (drawn bright), "F" = far side. */
private data class P(
    val torso: Float,
    val aN1: Float, val aN2: Float, val aF1: Float, val aF2: Float,
    val lN1: Float, val lN2: Float, val lF1: Float, val lF2: Float,
    val fN: Float = 90f, val fF: Float = 90f,
    val head: Float = 0f,
    val lift: Float = 0f,
    val dx: Float = 0f,
    /** Two contacts = tilt the whole body so both touch the floor (hands + toes, etc.). */
    val contacts: List<J> = listOf(J.ANKLE_N),
    val label: String = "",
) {
    fun swap() = copy(
        aN1 = aF1, aN2 = aF2, aF1 = aN1, aF2 = aN2,
        lN1 = lF1, lN2 = lF2, lF1 = lN1, lF2 = lN2,
        fN = fF, fF = fN, contacts = contacts.map { it.swapSide() },
    )

    fun c(vararg j: J) = copy(contacts = j.toList())
    fun l(text: String) = copy(label = text)
}

private class Demo(
    val frames: List<P>,
    val tempo: Float = 0.9f,
    val hold: Float = 0.25f,
    val front: Boolean = false,
    val anchor: J? = null,
    /** -1 wall behind the back, 1 wall in front of the hands. */
    val wall: Int = 0,
    val mistakes: List<String>,
)

// ------------------------------------------------------------------ skeleton

private const val LT = 0.30f; private const val LHEAD = 0.095f; private const val R = 0.062f
private const val LUA = 0.15f; private const val LFA = 0.14f
private const val LTH = 0.25f; private const val LSH = 0.24f; private const val LFT = 0.07f
private const val SW = 0.095f; private const val HW = 0.06f

private fun dir(a: Float, mirror: Boolean = false): Offset {
    val r = a * PI.toFloat() / 180f
    return Offset(if (mirror) -sin(r) else sin(r), cos(r))
}

private fun fk(p: P, front: Boolean): Array<Offset> {
    val pt = Array(J.entries.size) { Offset.Zero }
    val td = dir(p.torso)
    val n = td * LT
    pt[J.HIP.ordinal] = Offset.Zero
    pt[J.NECK.ordinal] = n
    val hc = n + dir(p.torso + p.head) * LHEAD
    pt[J.HEAD_C.ordinal] = hc
    pt[J.HEAD.ordinal] = hc + Offset(0f, R)
    val perp = Offset(-td.y, td.x)
    val sw = if (front) SW else 0f
    val hw = if (front) HW else 0f
    val sN = n + perp * sw; val sF = n - perp * sw
    val hN = perp * hw; val hF = perp * -hw
    pt[J.SHOULDER_N.ordinal] = sN; pt[J.SHOULDER_F.ordinal] = sF
    pt[J.HIP_N.ordinal] = hN; pt[J.HIP_F.ordinal] = hF
    val eN = sN + dir(p.aN1) * LUA; pt[J.ELBOW_N.ordinal] = eN
    pt[J.WRIST_N.ordinal] = eN + dir(p.aN2) * LFA
    val eF = sF + dir(p.aF1, front) * LUA; pt[J.ELBOW_F.ordinal] = eF
    pt[J.WRIST_F.ordinal] = eF + dir(p.aF2, front) * LFA
    val kN = hN + dir(p.lN1) * LTH; pt[J.KNEE_N.ordinal] = kN
    val aN = kN + dir(p.lN2) * LSH; pt[J.ANKLE_N.ordinal] = aN
    pt[J.TOE_N.ordinal] = if (front) aN + Offset(LFT * 0.6f, 0f) else aN + dir(p.fN) * LFT
    val kF = hF + dir(p.lF1, front) * LTH; pt[J.KNEE_F.ordinal] = kF
    val aF = kF + dir(p.lF2, front) * LSH; pt[J.ANKLE_F.ordinal] = aF
    pt[J.TOE_F.ordinal] = if (front) aF + Offset(-LFT * 0.6f, 0f) else aF + dir(p.fF) * LFT
    return pt
}

/** Rotation (radians) that brings both contact points level. */
private fun contactTilt(p: P, front: Boolean): Float {
    if (p.contacts.size < 2) return 0f
    val pt = fk(p, front)
    val a = pt[p.contacts[0].ordinal]; val b = pt[p.contacts[1].ordinal]
    val v = b - a
    val alpha = atan2(v.y, v.x)
    var phi = if (v.x >= 0) -alpha else (PI.toFloat() - alpha)
    while (phi > PI) phi -= 2 * PI.toFloat()
    while (phi < -PI) phi += 2 * PI.toFloat()
    return phi
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun lerpPose(a: P, b: P, t: Float) = P(
    lerp(a.torso, b.torso, t),
    lerp(a.aN1, b.aN1, t), lerp(a.aN2, b.aN2, t), lerp(a.aF1, b.aF1, t), lerp(a.aF2, b.aF2, t),
    lerp(a.lN1, b.lN1, t), lerp(a.lN2, b.lN2, t), lerp(a.lF1, b.lF1, t), lerp(a.lF2, b.lF2, t),
    lerp(a.fN, b.fN, t), lerp(a.fF, b.fF, t), lerp(a.head, b.head, t),
    lerp(a.lift, b.lift, t), lerp(a.dx, b.dx, t),
)

/** World-space skeleton at time [time] (seconds), feet/hands grounded at y = 0 (y grows downward). */
private class Animator(val demo: Demo) {
    private val tilts = demo.frames.map { contactTilt(it, demo.front) }
    private val anchorX: Float
    val cycle = demo.frames.size * (demo.tempo + demo.hold)

    init {
        anchorX = demo.anchor?.let { poseAt(0, 0f, applyAnchor = false).first[it.ordinal].x } ?: 0f
    }

    private fun place(p: P, tilt: Float): Array<Offset> {
        val pt = fk(p, demo.front)
        val c = cos(tilt); val s = sin(tilt)
        for (i in pt.indices) {
            val q = pt[i]
            pt[i] = Offset(q.x * c - q.y * s, q.x * s + q.y * c)
        }
        var lowest = Float.NEGATIVE_INFINITY
        for (j in J.entries) if (j != J.HEAD_C) lowest = maxOf(lowest, pt[j.ordinal].y)
        val shiftY = -lowest - p.lift
        for (i in pt.indices) pt[i] = pt[i] + Offset(p.dx, shiftY)
        return pt
    }

    /** Pose between keyframe [i] and the next, [u] in 0..1. Returns joints and the label to show. */
    fun poseAt(i: Int, u: Float, applyAnchor: Boolean = true): Pair<Array<Offset>, String> {
        val a = demo.frames[i]
        val b = demo.frames[(i + 1) % demo.frames.size]
        val e = u * u * (3 - 2 * u)
        val pose = lerpPose(a, b, e)
        val pt = place(pose, lerp(tilts[i], tilts[(i + 1) % tilts.size], e))
        if (applyAnchor) demo.anchor?.let { an ->
            val fix = anchorX - pt[an.ordinal].x
            for (k in pt.indices) pt[k] = pt[k] + Offset(fix, 0f)
        }
        return pt to (if (u < 0.5f) a.label else b.label)
    }

    fun at(time: Float): Pair<Array<Offset>, String> {
        val seg = demo.tempo + demo.hold
        val t = time % cycle
        val i = (t / seg).toInt().coerceIn(0, demo.frames.size - 1)
        val local = t - i * seg
        val u = ((local - demo.hold) / demo.tempo).coerceIn(0f, 1f)
        return poseAt(i, u)
    }

    /** Bounding box over the whole loop: minX, minY, maxX, maxY. */
    val bounds: FloatArray by lazy {
        var x0 = Float.POSITIVE_INFINITY; var y0 = Float.POSITIVE_INFINITY
        var x1 = Float.NEGATIVE_INFINITY; var y1 = 0f
        val steps = 48
        for (k in 0 until steps) {
            val pts = at(cycle * k / steps).first
            for (j in J.entries) {
                val q = pts[j.ordinal]
                val r = if (j == J.HEAD_C) R else 0.03f
                x0 = minOf(x0, q.x - r); x1 = maxOf(x1, q.x + r)
                y0 = minOf(y0, q.y - r); y1 = maxOf(y1, q.y + r)
            }
        }
        floatArrayOf(x0, y0, x1, y1)
    }
}

// ------------------------------------------------------------------ key poses

private val STAND = P(180f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)

// push-ups (hands + toes on the floor)
private val PU_TOP = P(113f, 0f, 0f, 0f, 0f, -67f, -67f, -67f, -67f, fN = 20f, fF = 20f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "UP")
private val PU_BOT = P(97f, -115f, 15f, -115f, 15f, -83f, -83f, -83f, -83f, fN = 10f, fF = 10f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "DOWN")
private val PLANK = P(100f, 0f, 90f, 0f, 90f, -80f, -80f, -80f, -80f, fN = 10f, fF = 10f, contacts = listOf(J.ELBOW_N, J.TOE_N), label = "HOLD")
private val PIKE = P(40f, 20f, 20f, 20f, 20f, -40f, -40f, -40f, -40f, fN = 40f, fF = 40f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "UP")

// legs
private val SQ_BOT = P(150f, 90f, 90f, 90f, 90f, 90f, -20f, 90f, -20f, label = "DOWN")
private val JUMP_AIR = P(180f, 165f, 165f, 165f, 165f, 0f, 0f, 0f, 0f, fN = 30f, fF = 30f, lift = 0.16f, contacts = listOf(J.TOE_N), label = "JUMP!")
private val LUNGE = P(180f, 0f, 0f, 0f, 0f, 80f, 0f, -15f, -95f, fN = 90f, fF = 30f, label = "DOWN")
private val BRIDGE_DOWN = P(-90f, 90f, 90f, 90f, 90f, 140f, 20f, 140f, 20f, head = -10f, contacts = listOf(J.HEAD, J.ANKLE_N), label = "DOWN")
private val BRIDGE_UP = P(-60f, 90f, 90f, 90f, 90f, 115f, 10f, 115f, 10f, head = -30f, contacts = listOf(J.HEAD, J.ANKLE_N), label = "SQUEEZE")

// lying on the back
private val SUPINE_KNEES = P(-90f, 90f, 90f, 90f, 90f, 140f, 20f, 140f, 20f, head = -10f, contacts = listOf(J.HEAD, J.ANKLE_N), label = "DOWN")
private val HOLLOW = P(-108f, -108f, -108f, -108f, -108f, 105f, 105f, 105f, 105f, fN = 105f, fF = 105f, contacts = listOf(J.HIP), label = "HOLD")

private val DEMOS: Map<String, Demo> = mapOf(
    // ================================================================ PUSH
    "wall_pushup" to Demo(
        listOf(
            P(160f, 85f, 85f, 85f, 85f, -20f, -20f, -20f, -20f, fN = 60f, fF = 60f, contacts = listOf(J.TOE_N), label = "PUSH"),
            P(145f, 10f, 120f, 10f, 120f, -35f, -35f, -35f, -35f, fN = 50f, fF = 50f, contacts = listOf(J.TOE_N), label = "LOWER"),
        ),
        anchor = J.WRIST_N, wall = 1,
        mistakes = listOf("Hips bending or sticking out: keep one straight line head to heels", "Hands too high or too narrow: put them at chest height, shoulder-width", "Not bending the elbows enough: bring your chest close to the wall"),
    ),
    "knee_pushup" to Demo(
        listOf(
            P(118f, 0f, 0f, 0f, 0f, -62f, -95f, -62f, -95f, fN = -30f, fF = -30f, contacts = listOf(J.WRIST_N, J.KNEE_N), label = "UP"),
            P(100f, -115f, 15f, -115f, 15f, -80f, -95f, -80f, -95f, fN = -30f, fF = -30f, contacts = listOf(J.WRIST_N, J.KNEE_N), label = "DOWN"),
        ),
        anchor = J.WRIST_N,
        mistakes = listOf("Hips piked up in the air: hips stay in line with shoulders and knees", "Half reps: chest goes almost to the floor", "Elbows flared straight out: keep them about 45° from your body"),
    ),
    "pushup" to Demo(
        listOf(PU_TOP, PU_BOT), anchor = J.WRIST_N,
        mistakes = listOf("Hips sagging toward the floor: squeeze glutes and abs", "Butt raised high: body stays one straight plank", "Head dropping: look at the floor slightly ahead of your hands", "Elbows flared to 90°: tuck them to about 45°"),
    ),
    "wide_pushup" to Demo(
        listOf(PU_TOP, PU_BOT), anchor = J.WRIST_N,
        mistakes = listOf("Hands so wide the shoulders hurt: about 1.5× shoulder width is enough", "Short range: chest still goes near the floor", "Sagging hips: keep the plank tight"),
    ),
    "diamond_pushup" to Demo(
        listOf(PU_TOP, PU_BOT.copy(aN1 = -150f, aN2 = 25f, aF1 = -150f, aF2 = 25f)), anchor = J.WRIST_N,
        mistakes = listOf("Hands too far forward: the diamond sits under your chest", "Elbows flaring out: they brush your ribs on the way down", "Wrists hurting: spread fingers and press through the whole palm"),
    ),
    "pike_pushup" to Demo(
        listOf(PIKE, P(60f, -40f, 25f, -40f, 25f, -40f, -40f, -40f, -40f, fN = 40f, fF = 40f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "HEAD DOWN")),
        anchor = J.WRIST_N,
        mistakes = listOf("Hips dropping: keep them high in an upside-down V", "Lowering the chest instead of the head: the top of your head moves toward the floor in front of your hands", "Elbows flaring wide: keep them pointing back"),
    ),
    "hindu_pushup" to Demo(
        listOf(
            PIKE.l("DOWN DOG"),
            P(100f, -130f, 10f, -130f, 10f, -86f, -86f, -86f, -86f, fN = 10f, fF = 10f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "SWOOP"),
            P(150f, 5f, 5f, 5f, 5f, -88f, -88f, -88f, -88f, fN = 0f, fF = 0f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "COBRA"),
        ),
        tempo = 0.8f, anchor = J.WRIST_N,
        mistakes = listOf("Rushing: it's a smooth wave, not a drop", "Straight arms the whole time: bend the elbows to swoop the chest low", "Shrugging in cobra: push the floor away, shoulders down from your ears"),
    ),
    "archer_pushup" to Demo(
        listOf(PU_TOP, PU_BOT.copy(aF1 = 40f, aF2 = 40f, label = "LEFT"), PU_TOP, PU_BOT.copy(aN1 = 40f, aN2 = 40f, label = "RIGHT")),
        anchor = J.WRIST_N,
        mistakes = listOf("Bending both arms equally: one arm works, the other stays straight to the side", "Hands not wide enough: start much wider than a normal push-up", "Twisting the hips: keep them square to the floor"),
    ),
    "pseudo_planche_pushup" to Demo(
        listOf(
            P(108f, -25f, -25f, -25f, -25f, -72f, -72f, -72f, -72f, fN = 20f, fF = 20f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "LEAN"),
            P(95f, -125f, -15f, -125f, -15f, -85f, -85f, -85f, -85f, fN = 10f, fF = 10f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "DOWN"),
        ),
        anchor = J.WRIST_N,
        mistakes = listOf("Losing the forward lean: shoulders stay ahead of your hands the whole time", "Hands too far forward: place them by your hips, fingers turned out", "Sagging hips: keep the body rigid"),
    ),
    "clap_pushup" to Demo(
        listOf(PU_BOT, P(125f, 10f, 10f, 10f, 10f, -55f, -55f, -55f, -55f, fN = 35f, fF = 35f, contacts = listOf(J.TOE_N), label = "CLAP!")),
        tempo = 0.45f, hold = 0.15f, anchor = J.TOE_N,
        mistakes = listOf("Landing with locked elbows: land with soft, bent arms", "Hips sagging on the push: brace your core before exploding", "Do regular push-ups well first. This is a power move"),
    ),

    // ================================================================ LEGS
    "squat" to Demo(
        listOf(STAND.l("UP"), SQ_BOT), anchor = J.ANKLE_N,
        mistakes = listOf("Heels lifting: weight on the whole foot, push through the heels", "Knees caving inward: push them out over your toes", "Chest collapsing forward: keep the chest up and back flat", "Not deep enough: thighs at least parallel to the floor"),
    ),
    "glute_bridge" to Demo(
        listOf(BRIDGE_DOWN, BRIDGE_UP), anchor = J.ANKLE_N,
        mistakes = listOf("Arching the lower back at the top: squeeze glutes instead of over-lifting", "Feet too far away: heels should be close enough to touch with your fingers", "Rushing: pause for a second at the top"),
    ),
    "calf_raise" to Demo(
        listOf(STAND.l("DOWN"), STAND.copy(fN = 25f, fF = 25f, contacts = listOf(J.TOE_N), label = "UP")),
        tempo = 0.7f, anchor = J.TOE_N,
        mistakes = listOf("Bouncing: go up, pause, lower slowly", "Not rising fully: get all the way onto the balls of your feet", "Rolling onto the outer edge of the foot: keep pressure through the big toe"),
    ),
    "reverse_lunge" to Demo(
        listOf(STAND.l("UP"), LUNGE, STAND.l("UP"), LUNGE.swap()), anchor = null,
        mistakes = listOf("Front knee caving in: keep it in line with your toes", "Leaning far forward: torso stays tall", "Too short a step: front shin should be roughly vertical at the bottom", "Slamming the back knee: it just hovers above the floor"),
    ),
    "wall_sit" to Demo(
        listOf(P(180f, 0f, 0f, 0f, 0f, 90f, 0f, 90f, 0f, label = "HOLD"), P(181f, 0f, 0f, 0f, 0f, 90f, 0f, 90f, 0f, label = "HOLD")),
        tempo = 1.5f, hold = 0.1f, anchor = J.ANKLE_N, wall = -1,
        mistakes = listOf("Too high: thighs parallel to the floor, knees at 90°", "Knees past the toes: walk your feet a little further from the wall", "Hands pushing on the thighs: let your legs do the work"),
    ),
    "jump_squat" to Demo(
        listOf(SQ_BOT.copy(aN1 = -40f, aN2 = -40f, aF1 = -40f, aF2 = -40f), JUMP_AIR),
        tempo = 0.55f, hold = 0.12f, anchor = J.ANKLE_N,
        mistakes = listOf("Landing with straight legs: land soft and sink straight into the next squat", "Knees caving on landing: push them out", "Quarter squats: get to parallel before you jump"),
    ),
    "single_leg_bridge" to Demo(
        listOf(BRIDGE_DOWN.copy(lF1 = 100f, lF2 = 100f, fF = 100f), BRIDGE_UP.copy(lF1 = 120f, lF2 = 120f, fF = 120f)),
        anchor = J.ANKLE_N,
        mistakes = listOf("Hips tilting to one side: keep both hip bones level", "Pushing with the raised leg: it stays straight and relaxed", "Arching the back: lift with the glute of the planted leg"),
    ),
    "cossack_squat" to Demo(
        listOf(
            P(180f, 10f, 10f, 10f, 10f, 25f, 25f, 25f, 25f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "WIDE"),
            P(180f, 30f, 60f, 30f, 60f, 80f, 5f, 58f, 58f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "SHIFT"),
            P(180f, 10f, 10f, 10f, 10f, 25f, 25f, 25f, 25f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "WIDE"),
            P(180f, 30f, 60f, 30f, 60f, 58f, 58f, 80f, 5f, contacts = listOf(J.ANKLE_F, J.ANKLE_N), label = "SHIFT"),
        ),
        front = true, tempo = 1.0f,
        mistakes = listOf("Bending the straight leg: it stays straight, toes can point up", "Heel of the bent leg lifting: keep the whole foot down", "Rounding the back: chest up, reach arms forward for balance"),
    ),
    "jump_lunge" to Demo(
        listOf(
            LUNGE,
            P(180f, 30f, 60f, -30f, -30f, 40f, -10f, -20f, -50f, fN = 60f, fF = 40f, lift = 0.13f, contacts = listOf(J.TOE_N), label = "SWITCH!"),
            LUNGE.swap(),
            P(180f, -30f, -30f, 30f, 60f, -20f, -50f, 40f, -10f, fN = 40f, fF = 60f, lift = 0.13f, contacts = listOf(J.TOE_F), label = "SWITCH!"),
        ),
        tempo = 0.45f, hold = 0.1f,
        mistakes = listOf("Front knee collapsing in on landing: land soft, knee over toes", "Back knee slamming the floor: control the drop", "Jumping without switching legs fully: swap them mid-air"),
    ),
    "shrimp_squat" to Demo(
        listOf(
            P(180f, 90f, 90f, -15f, -25f, 0f, 0f, 0f, -150f, fF = -60f, label = "UP"),
            P(145f, 100f, 100f, -40f, -50f, 95f, -30f, -35f, -150f, fF = -60f, label = "DOWN"),
        ),
        anchor = J.ANKLE_N,
        mistakes = listOf("Dropping uncontrolled: lower slowly until the back knee touches", "Front heel lifting: keep it planted", "Too proud to use the wall: hold it for balance until you're strong enough"),
    ),
    "pistol_squat" to Demo(
        listOf(
            P(180f, 90f, 90f, 90f, 90f, 0f, 0f, 60f, 60f, fF = 60f, label = "UP"),
            P(152f, 95f, 95f, 95f, 95f, 100f, -35f, 95f, 95f, fF = 95f, label = "DOWN"),
        ),
        tempo = 1.1f, anchor = J.ANKLE_N,
        mistakes = listOf("Heel lifting: if it does, practise with a small book under the heel", "Knee caving in: push it out over the toes", "Collapsing at the bottom: stay in control, don't bounce"),
    ),

    // ================================================================ CORE
    "crunch" to Demo(
        listOf(SUPINE_KNEES, P(-120f, 120f, 120f, 120f, 120f, 140f, 20f, 140f, 20f, head = -15f, contacts = listOf(J.HIP, J.ANKLE_N), label = "CURL")),
        anchor = J.ANKLE_N,
        mistakes = listOf("Pulling on your neck: hands only lightly touch your head, or reach forward", "Lifting the lower back: only the shoulders come off the floor", "Swinging: curl up with your abs, lower slowly"),
    ),
    "plank" to Demo(
        listOf(PLANK, PLANK.copy(torso = 101f)), tempo = 1.6f, hold = 0.1f, anchor = J.TOE_N,
        mistakes = listOf("Hips sagging: squeeze glutes and pull the belly button in", "Hips high like a tent: lower them into one line", "Holding your breath: breathe slowly the whole time", "Elbows not under the shoulders"),
    ),
    "superman" to Demo(
        listOf(
            P(90f, 95f, 95f, 95f, 95f, -90f, -90f, -90f, -90f, fN = -10f, fF = -10f, contacts = listOf(J.HIP), label = "REST"),
            P(100f, 105f, 105f, 105f, 105f, -100f, -100f, -100f, -100f, fN = -10f, fF = -10f, contacts = listOf(J.HIP), label = "LIFT & HOLD"),
        ),
        tempo = 1.2f, hold = 0.6f, anchor = J.HIP,
        mistakes = listOf("Cranking the neck up: look at the floor, head in line with the spine", "Bending the knees: legs stay long and straight", "Jerking up: lift slowly and hold"),
    ),
    "situp" to Demo(
        listOf(SUPINE_KNEES, P(-195f, 120f, 120f, 120f, 120f, 140f, 20f, 140f, 20f, contacts = listOf(J.HIP, J.ANKLE_N), label = "UP")),
        tempo = 1.0f, anchor = J.ANKLE_N,
        mistakes = listOf("Yanking with the arms or neck: roll up using your abs", "Feet flying up: keep them planted (tuck them under a sofa if needed)", "Dropping back down: lower with control"),
    ),
    "leg_raise" to Demo(
        listOf(
            P(-90f, 90f, 90f, 90f, 90f, 95f, 95f, 95f, 95f, fN = 95f, fF = 95f, contacts = listOf(J.HEAD, J.HIP), label = "DOWN"),
            P(-90f, 90f, 90f, 90f, 90f, 180f, 180f, 180f, 180f, fN = 180f, fF = 180f, contacts = listOf(J.HEAD, J.HIP), label = "UP"),
        ),
        tempo = 1.1f, anchor = J.HIP,
        mistakes = listOf("Lower back arching off the floor: press it down, don't lower the legs as far", "Bending the knees to cheat: keep legs straight", "Dropping the legs fast: lower slowly"),
    ),
    "bicycle_crunch" to Demo(
        listOf(
            P(-115f, 170f, -100f, 170f, -100f, 150f, 60f, 100f, 100f, fN = 90f, fF = 100f, contacts = listOf(J.HIP), label = "TWIST"),
            P(-115f, 170f, -100f, 170f, -100f, 100f, 100f, 150f, 60f, fN = 100f, fF = 90f, contacts = listOf(J.HIP), label = "TWIST"),
        ),
        tempo = 0.6f, hold = 0.1f, anchor = J.HIP,
        mistakes = listOf("Moving only the elbows: rotate your shoulder toward the knee", "Pulling the neck: hands lightly behind the head", "Going too fast: slow controlled twists work better"),
    ),
    "side_plank" to Demo(
        listOf(
            P(104f, 0f, 90f, 180f, 180f, -76f, -76f, -76f, -76f, contacts = listOf(J.ELBOW_N, J.ANKLE_N), label = "HOLD"),
            P(105f, 0f, 90f, 180f, 180f, -75f, -75f, -75f, -75f, contacts = listOf(J.ELBOW_N, J.ANKLE_N), label = "HOLD"),
        ),
        tempo = 1.6f, hold = 0.1f, anchor = J.ANKLE_N,
        mistakes = listOf("Hips dropping: push them up into one straight line", "Elbow not under the shoulder", "Only doing one side: hold the same time on both sides"),
    ),
    "reverse_snow_angel" to Demo(
        listOf(
            P(95f, -85f, -85f, -85f, -85f, -88f, -88f, -88f, -88f, fN = -10f, fF = -10f, contacts = listOf(J.HIP), label = "HANDS BY HIPS"),
            P(95f, -120f, 60f, -120f, 60f, -88f, -88f, -88f, -88f, fN = -10f, fF = -10f, contacts = listOf(J.HIP), label = "SWEEP"),
            P(97f, 100f, 100f, 100f, 100f, -88f, -88f, -88f, -88f, fN = -10f, fF = -10f, contacts = listOf(J.HIP), label = "OVERHEAD"),
            P(95f, -120f, 60f, -120f, 60f, -88f, -88f, -88f, -88f, fN = -10f, fF = -10f, contacts = listOf(J.HIP), label = "SWEEP"),
        ),
        tempo = 0.8f, anchor = J.HIP,
        mistakes = listOf("Letting the arms touch the floor: keep them hovering", "Lifting the head: forehead stays just above the floor", "Fast sloppy sweeps: move slowly with shoulder blades squeezed"),
    ),
    "hollow_hold" to Demo(
        listOf(HOLLOW, HOLLOW.copy(torso = -107f)), tempo = 1.5f, hold = 0.1f, anchor = J.HIP,
        mistakes = listOf("Lower back lifting off the floor: raise your legs higher until it stays down", "Neck straining: tuck the chin slightly", "Holding your breath"),
    ),
    "v_up" to Demo(
        listOf(
            HOLLOW.copy(torso = -95f, aN1 = -95f, aN2 = -95f, aF1 = -95f, aF2 = -95f, lN1 = 95f, lN2 = 95f, lF1 = 95f, lF2 = 95f, fN = 95f, fF = 95f, label = "DOWN"),
            P(-215f, -220f, -220f, -220f, -220f, 140f, 140f, 140f, 140f, fN = 140f, fF = 140f, contacts = listOf(J.HIP), label = "V!"),
        ),
        tempo = 0.8f, anchor = J.HIP,
        mistakes = listOf("Bending the knees: keep the legs straight (bend them only if you must)", "Crashing down: lower with control", "Using momentum only: squeeze the abs to reach your toes"),
    ),
    "plank_to_pushup" to Demo(
        listOf(PLANK.l("FOREARMS"), PU_TOP.l("HANDS")), tempo = 0.8f, anchor = J.TOE_N,
        mistakes = listOf("Hips rocking side to side: keep them square and still", "Hips sagging: hold a straight plank throughout", "Always leading with the same arm: alternate"),
    ),
    "dragon_hold" to Demo(
        listOf(
            P(-90f, 90f, 90f, 90f, 90f, 100f, 100f, 100f, 100f, fN = 100f, fF = 100f, contacts = listOf(J.HEAD, J.HIP), label = "HOLD"),
            P(-90f, 90f, 90f, 90f, 90f, 101f, 101f, 101f, 101f, fN = 101f, fF = 101f, contacts = listOf(J.HEAD, J.HIP), label = "HOLD"),
        ),
        tempo = 1.5f, hold = 0.1f, anchor = J.HIP,
        mistakes = listOf("Lower back arching: press it into the floor, raise the legs higher if needed", "Bent knees", "Holding your breath"),
    ),

    // ================================================================ CARDIO
    "jumping_jack" to Demo(
        listOf(
            P(180f, 5f, 5f, 5f, 5f, 3f, 3f, 3f, 3f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "IN"),
            P(180f, 165f, 165f, 165f, 165f, 20f, 20f, 20f, 20f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "OUT"),
        ),
        front = true, tempo = 0.35f, hold = 0.05f,
        mistakes = listOf("Landing flat-footed: stay light on the balls of your feet", "Half arm swings: hands go all the way overhead", "Knees locked: keep a slight bend"),
    ),
    "high_knees" to Demo(
        listOf(
            P(180f, -40f, 30f, 50f, 150f, 95f, 0f, 0f, 0f, fN = 60f, lift = 0.03f, contacts = listOf(J.TOE_F), label = "KNEE UP"),
            P(180f, 50f, 150f, -40f, 30f, 0f, 0f, 95f, 0f, fF = 60f, lift = 0.03f, contacts = listOf(J.TOE_N), label = "KNEE UP"),
        ),
        tempo = 0.28f, hold = 0.02f,
        mistakes = listOf("Knees too low: bring them to hip height", "Leaning back: stay tall, slight forward lean", "Landing on the heels: stay on the balls of the feet"),
    ),
    "mountain_climber" to Demo(
        listOf(
            PU_TOP.copy(lN1 = 40f, lN2 = -70f, fN = 20f, contacts = listOf(J.WRIST_N, J.TOE_F), label = "DRIVE"),
            PU_TOP.copy(lF1 = 40f, lF2 = -70f, fF = 20f, contacts = listOf(J.WRIST_N, J.TOE_N), label = "DRIVE"),
        ),
        tempo = 0.32f, hold = 0.03f, anchor = J.WRIST_N,
        mistakes = listOf("Hips bouncing up and down: keep them level with the shoulders", "Shoulders drifting behind the hands: stay stacked over the wrists", "Tiny steps: drive each knee toward the chest"),
    ),
    "burpee" to Demo(
        listOf(
            STAND.l("STAND"),
            P(110f, 0f, 0f, 0f, 0f, 100f, -35f, 100f, -35f, contacts = listOf(J.WRIST_N, J.ANKLE_N), label = "HANDS DOWN"),
            PU_TOP.l("KICK BACK"), PU_BOT.l("CHEST DOWN"), PU_TOP.l("PUSH UP"),
            P(110f, 0f, 0f, 0f, 0f, 100f, -35f, 100f, -35f, contacts = listOf(J.WRIST_N, J.ANKLE_N), label = "FEET IN"),
            JUMP_AIR,
        ),
        tempo = 0.5f, hold = 0.1f,
        mistakes = listOf("Sagging hips in the plank: keep it tight even when tired", "Skipping the chest-to-floor: go all the way down", "Landing stiff from the jump: land soft with bent knees"),
    ),
    "skater" to Demo(
        listOf(
            P(172f, -20f, -30f, 60f, 60f, 20f, -15f, -40f, -55f, dx = 0.25f, label = "LAND"),
            P(180f, 30f, 30f, 30f, 30f, 10f, 0f, 10f, 0f, lift = 0.12f, label = "LEAP"),
            P(188f, 60f, 60f, -20f, -30f, -40f, -55f, 20f, -15f, dx = -0.25f, contacts = listOf(J.ANKLE_F), label = "LAND"),
            P(180f, 30f, 30f, 30f, 30f, 10f, 0f, 10f, 0f, lift = 0.12f, label = "LEAP"),
        ),
        front = true, tempo = 0.45f, hold = 0.12f,
        mistakes = listOf("Landing on a straight leg: land soft with the knee bent", "Knee caving in on landing", "Tiny hops: push off sideways as far as you can control"),
    ),
    "plank_jack" to Demo(
        listOf(PU_TOP.l("FEET IN"), PU_TOP.copy(lift = 0.035f, label = "FEET OUT")),
        tempo = 0.33f, hold = 0.05f, anchor = J.WRIST_N,
        mistakes = listOf("Hips bouncing high: keep the plank flat while the feet jump wide and back", "Shoulders behind the wrists", "Sagging lower back"),
    ),
    "star_jump" to Demo(
        listOf(
            P(180f, 15f, 15f, 15f, 15f, 30f, -25f, 30f, -25f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "CROUCH"),
            P(180f, 140f, 140f, 140f, 140f, 35f, 35f, 35f, 35f, lift = 0.2f, contacts = listOf(J.ANKLE_N, J.ANKLE_F), label = "STAR!"),
        ),
        front = true, tempo = 0.45f, hold = 0.12f,
        mistakes = listOf("Landing with straight legs: land back into a soft crouch", "Not spreading arms and legs fully in the air", "Knees caving on landing"),
    ),
    "burpee_tuck" to Demo(
        listOf(
            STAND.l("STAND"),
            P(110f, 0f, 0f, 0f, 0f, 100f, -35f, 100f, -35f, contacts = listOf(J.WRIST_N, J.ANKLE_N), label = "HANDS DOWN"),
            PU_TOP.l("KICK BACK"), PU_BOT.l("CHEST DOWN"), PU_TOP.l("PUSH UP"),
            P(110f, 0f, 0f, 0f, 0f, 100f, -35f, 100f, -35f, contacts = listOf(J.WRIST_N, J.ANKLE_N), label = "FEET IN"),
            P(180f, 150f, 150f, 150f, 150f, 100f, -10f, 100f, -10f, fN = 60f, fF = 60f, lift = 0.3f, contacts = listOf(J.TOE_N), label = "TUCK!"),
        ),
        tempo = 0.5f, hold = 0.1f,
        mistakes = listOf("Tucking only a little: knees all the way to the chest", "Landing hard: absorb with bent knees", "Losing form when tired: slow down rather than sag"),
    ),
)

fun demoMistakes(exerciseId: String): List<String> = DEMOS[exerciseId]?.mistakes ?: emptyList()

/** Runs regardless of the "idle animations" setting: the demo is instructions, not decoration. */
@Composable
private fun rememberDemoTime(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                if (now - last >= 33_000_000L) { last = now; t.floatValue = (now - start) / 1e9f }
            }
        }
    }
    return t
}

/** The looping demonstration figure for one exercise. */
@Composable
fun ExerciseDemo(exerciseId: String, modifier: Modifier = Modifier, color: Color = Cyan) {
    val demo = DEMOS[exerciseId] ?: return
    val anim = remember(exerciseId) { Animator(demo) }
    val time = rememberDemoTime()
    var label by remember { mutableStateOf("") }
    Box(modifier) {
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            val (pts, lab) = anim.at(time.value)
            if (lab != label) label = lab
            drawDemo(anim, pts, color)
        }
        if (label.isNotEmpty()) {
            Text(
                label, color = Gold, fontFamily = Display, fontSize = 14.sp,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}

private fun DrawScope.drawDemo(anim: Animator, pts: Array<Offset>, color: Color) {
    val b = anim.bounds
    val bw = (b[2] - b[0]).coerceAtLeast(0.4f)
    val bh = (b[3] - b[1]).coerceAtLeast(0.4f)
    val s = minOf(size.width * 0.86f / bw, size.height * 0.78f / bh)
    val groundY = size.height * 0.9f
    val ox = size.width / 2 - (b[0] + b[2]) / 2 * s
    fun p(j: J) = Offset(ox + pts[j.ordinal].x * s, groundY + pts[j.ordinal].y * s)

    // floor
    drawLine(
        Brush.horizontalGradient(listOf(Color.Transparent, Line, Line, Color.Transparent)),
        Offset(0f, groundY + 3.dp.toPx()), Offset(size.width, groundY + 3.dp.toPx()), 3.dp.toPx(),
    )
    // wall
    if (anim.demo.wall != 0) {
        val x = if (anim.demo.wall < 0) {
            minOf(p(J.HIP).x, p(J.NECK).x, p(J.HEAD_C).x - R * s) - 0.02f * s
        } else {
            maxOf(p(J.WRIST_N).x, p(J.WRIST_F).x) + 0.01f * s
        }
        drawLine(TextDim.copy(alpha = 0.6f), Offset(x, groundY + 3.dp.toPx()), Offset(x, groundY - 1.05f * s), 5.dp.toPx())
    }

    val thick = (0.055f * s).coerceAtLeast(3.dp.toPx())
    val far = color.copy(alpha = 0.4f)
    val bodyCol = Color(0xFFFFE3F0)
    fun limb(a: J, b2: J, c: J, col: Color) {
        drawLine(col, p(a), p(b2), thick, StrokeCap.Round)
        drawLine(col, p(b2), p(c), thick, StrokeCap.Round)
    }
    // far side first
    limb(J.SHOULDER_F, J.ELBOW_F, J.WRIST_F, far)
    limb(J.HIP_F, J.KNEE_F, J.ANKLE_F, far)
    drawLine(far, p(J.ANKLE_F), p(J.TOE_F), thick * 0.8f, StrokeCap.Round)
    // torso + head
    if (anim.demo.front) {
        drawLine(bodyCol, p(J.SHOULDER_N), p(J.SHOULDER_F), thick, StrokeCap.Round)
        drawLine(bodyCol, p(J.HIP_N), p(J.HIP_F), thick, StrokeCap.Round)
    }
    drawLine(bodyCol, p(J.HIP), p(J.NECK), thick * 1.25f, StrokeCap.Round)
    drawLine(bodyCol, p(J.NECK), p(J.HEAD_C), thick * 0.7f, StrokeCap.Round)
    drawCircle(bodyCol, R * s, p(J.HEAD_C))
    // near side on top
    limb(J.HIP_N, J.KNEE_N, J.ANKLE_N, color)
    drawLine(color, p(J.ANKLE_N), p(J.TOE_N), thick * 0.8f, StrokeCap.Round)
    limb(J.SHOULDER_N, J.ELBOW_N, J.WRIST_N, color)
    // joint highlights
    for (j in listOf(J.ELBOW_N, J.KNEE_N, J.HIP)) drawCircle(Color.White, thick * 0.32f, p(j))
}

/** Debug: every demo on a grid, to review the animations on a phone. */
@Composable
fun DemoGallery(page: Int) {
    val slice = DEMOS.keys.toList().drop((page - 1) * 12).take(12)
    Box(Modifier.fillMaxSize()) {
        AmbientBackground()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            slice.chunked(3).forEach { row ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    row.forEach { id ->
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Text(id, color = TextDim, fontSize = 10.sp)
                            ExerciseDemo(id, Modifier.fillMaxSize())
                        }
                    }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}
