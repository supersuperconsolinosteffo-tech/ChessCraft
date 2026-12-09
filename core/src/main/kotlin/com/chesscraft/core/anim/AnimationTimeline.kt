package com.chesscraft.core.anim

import java.util.Locale

enum class TweenProp { X, Y, SCALE_X, SCALE_Y, ROTATION, ALPHA, HEIGHT }

enum class StepKind {
    SET_VISIBLE,
    SET_FLIP_X,
    SET_SPRITE,
}

private class Tween(
    val targetId: String,
    val prop: TweenProp,
    val from: Float,
    val to: Float,
    val start: Float,
    val duration: Float,
    val easing: Easing,
)

private class Step(
    val time: Float,
    val targetId: String,
    val kind: StepKind,
    val boolValue: Boolean = false,
    val stringValue: String = "",
)

private class TimedEvent(val time: Float, val event: AnimEvent)

/**
 * Deterministic, delta-time based animation timeline.
 *
 * - Build phase: entities, tweens, instant steps and events are registered.
 * - Playback phase: [update] advances the internal clock by a real delta time and
 *   returns the events that fired so the caller can synchronize audio/haptics.
 * - [skip] jumps the clock to the end; results are bit-identical to playing to the end
 *   because every easing maps 0 -> 0 and 1 -> 1 exactly and the clock clamps.
 *
 * Nothing in this class depends on frame rate; only on accumulated delta time.
 */
class AnimationTimeline {
    companion object {
        /** Sub-frame duration for instant property snaps so they compose correctly with tweens. */
        private const val SNAP_DURATION = 0.001f
    }

    val entities = LinkedHashMap<String, AnimatedSprite>()
    private val tweens = ArrayList<Tween>()
    private val steps = ArrayList<Step>()
    private val events = ArrayList<TimedEvent>()

    var duration: Float = 0f
        private set

    var time: Float = 0f
        private set

    var finished: Boolean = false
        private set

    private var started = false
    private var eventCursor = 0
    private var stepCursor = 0

    val progress: Float get() = if (duration <= 0f) 1f else (time / duration).coerceIn(0f, 1f)

    // ------------------------------------------------------------------ building

    fun addEntity(id: String, sprite: String, x: Float, y: Float, configure: AnimatedSprite.() -> Unit = {}): AnimatedSprite {
        require(entities[id] == null) { "Duplicate animation entity id '$id'" }
        val entity = AnimatedSprite(id, sprite, x, y)
        configure(entity)
        entities[id] = entity
        return entity
    }

    fun tween(targetId: String, prop: TweenProp, from: Float, to: Float, start: Float, dur: Float, easing: Easing = Easing.LINEAR) {
        require(dur > 0f) { "Tween duration must be positive" }
        requireEntity(targetId)
        tweens.add(Tween(targetId, prop, from, to, start, dur, easing))
        duration = maxOf(duration, start + dur)
    }

    fun setVisible(targetId: String, time: Float, visible: Boolean) = addStep(Step(time, targetId, StepKind.SET_VISIBLE, visible))
    fun setFlipX(targetId: String, time: Float, flipX: Boolean) = addStep(Step(time, targetId, StepKind.SET_FLIP_X, flipX))
    fun setSprite(targetId: String, time: Float, sprite: String) = addStep(Step(time, targetId, StepKind.SET_SPRITE, stringValue = sprite))

    /** Instantly set a continuous property at a specific time (implemented as a sub-frame tween so ordering stays correct). */
    fun setX(targetId: String, time: Float, x: Float) = tween(targetId, TweenProp.X, x, x, time, SNAP_DURATION, Easing.LINEAR)
    fun setY(targetId: String, time: Float, y: Float) = tween(targetId, TweenProp.Y, y, y, time, SNAP_DURATION, Easing.LINEAR)
    fun setHeight(targetId: String, time: Float, height: Float) = tween(targetId, TweenProp.HEIGHT, height, height, time, SNAP_DURATION, Easing.LINEAR)
    fun setRotation(targetId: String, time: Float, rotation: Float) = tween(targetId, TweenProp.ROTATION, rotation, rotation, time, SNAP_DURATION, Easing.LINEAR)

    fun event(time: Float, event: AnimEvent) {
        events.add(TimedEvent(time.coerceAtLeast(0f), event))
        duration = maxOf(duration, time.coerceAtLeast(0f))
        events.sortBy { it.time }
    }

    private fun addStep(step: Step) {
        requireEntity(step.targetId)
        val clamped = if (step.time >= 0f) step else Step(0f, step.targetId, step.kind, step.boolValue, step.stringValue)
        steps.add(clamped)
        duration = maxOf(duration, clamped.time)
        steps.sortBy { it.time }
    }

    private fun requireEntity(targetId: String) {
        require(entities.containsKey(targetId)) { "Unknown animation entity '$targetId'" }
    }

    // ------------------------------------------------------------------ playback

    /** Advance by [dt] seconds; returns sound/particle/shake events that fired this tick. */
    fun update(dt: Float): List<AnimEvent> {
        val fired = ArrayList<AnimEvent>()
        if (finished) return fired
        val prevTime = if (started) time else -1f
        started = true

        time = minOf(duration, time + dt.coerceAtLeast(0f))

        applyTweens(time)
        fireSteps(prevTime, time)
        fireEvents(fired, prevTime, time)

        if (time >= duration) finished = true
        return fired
    }

    /** Jump to the end of the animation, firing everything that remains. */
    fun skip(): List<AnimEvent> {
        val fired = ArrayList<AnimEvent>()
        if (finished) return fired
        val prevTime = if (started) time else -1f
        started = true
        time = duration
        applyTweens(duration)
        fireSteps(prevTime, duration)
        fireEvents(fired, prevTime, duration)
        finished = true
        return fired
    }

    /** Entities that should be drawn this frame (visible sprites). */
    fun activeEntities(): List<AnimatedSprite> = entities.values.filter { it.visible }

    /** Deterministic one-line snapshot used by tests and QA tooling. */
    fun snapshot(): String = entities.values.joinToString("\n") { it.snapshot() }

    /** Structural signature (props/times/event-kinds, no random values) used by parity tests. */
    fun structuralSignature(): String = buildString {
        append("tweens:")
        tweens.sortedWith(compareBy({ it.start }, { it.targetId }, { it.prop })).forEach {
            append(String.format(Locale.US, "%s.%s@%.3f+%.3f;", it.targetId, it.prop, it.start, it.duration))
        }
        append(" steps:")
        steps.forEach { append(String.format(Locale.US, "%s.%s@%.3f;", it.targetId, it.kind, it.time)) }
        append(" events:")
        events.forEach {
            append(String.format(Locale.US, "%s:", it.time))
            append(when (val e = it.event) {
                is AnimEvent.Sound -> "sound:${e.name}"
                is AnimEvent.Particles -> "particles:${e.kind}"
                is AnimEvent.Shake -> "shake:${e.strength}"
            })
            append(';')
        }
        append(" duration:").append(String.format(Locale.US, "%.4f", duration))
    }

    // ------------------------------------------------------------------ internals

    private fun applyTweens(t: Float) {
        for (tween in tweens) {
            if (t < tween.start) continue
            val local = ((t - tween.start) / tween.duration).coerceIn(0f, 1f)
            val eased = tween.easing.ease(local)
            val value = tween.from + (tween.to - tween.from) * eased
            setProp(entities.getValue(tween.targetId), tween.prop, value)
        }
    }

    private fun setProp(entity: AnimatedSprite, prop: TweenProp, value: Float) {
        when (prop) {
            TweenProp.X -> entity.x = value
            TweenProp.Y -> entity.y = value
            TweenProp.SCALE_X -> entity.scaleX = value
            TweenProp.SCALE_Y -> entity.scaleY = value
            TweenProp.ROTATION -> entity.rotation = value
            TweenProp.ALPHA -> entity.alpha = value
            TweenProp.HEIGHT -> entity.height = value
        }
    }

    private fun fireSteps(prevTime: Float, t: Float) {
        while (stepCursor < steps.size) {
            val step = steps[stepCursor]
            if (step.time > t) break
            if (step.time > prevTime) {
                applyStep(step)
            }
            stepCursor++
        }
    }

    private fun applyStep(step: Step) {
        val entity = entities[step.targetId] ?: return
        when (step.kind) {
            StepKind.SET_VISIBLE -> entity.visible = step.boolValue
            StepKind.SET_FLIP_X -> entity.flipX = step.boolValue
            StepKind.SET_SPRITE -> entity.sprite = step.stringValue
        }
    }

    private fun fireEvents(fired: MutableList<AnimEvent>, prevTime: Float, t: Float) {
        while (eventCursor < events.size) {
            val te = events[eventCursor]
            if (te.time > t) break
            if (te.time > prevTime) {
                fired.add(te.event)
            }
            eventCursor++
        }
    }
}
