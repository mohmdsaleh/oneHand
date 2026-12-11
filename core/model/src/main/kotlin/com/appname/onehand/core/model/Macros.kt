package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val macroJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

/** A row of actions run one after another, [delayMs] apart. */
@Serializable
data class MacroSpec(
    val steps: List<ActionRef> = emptyList(),
    val delayMs: Int = 250,
) {
    fun toJson(): String = macroJson.encodeToString(serializer(), this)

    /** Steps that can really run (no empty ones), capped so a loop of nested macros can't run away. */
    fun runnable(): List<ActionRef> = steps.filter { !it.isNone }.take(MAX_STEPS)

    companion object {
        const val MAX_STEPS = 12
        const val MAX_DELAY_MS = 5000
        const val MAX_DEPTH = 3
        fun fromJson(raw: String?): MacroSpec? {
            if (raw.isNullOrBlank()) return null
            return runCatching { macroJson.decodeFromString(serializer(), raw) }.getOrNull()
                ?.let { it.copy(delayMs = it.delayMs.coerceIn(0, MAX_DELAY_MS)) }
        }
    }
}

enum class ConditionType {
    /** From [Condition.from] to [Condition.to], minutes after midnight; a range may wrap past midnight. */
    TIME_RANGE,
    CHARGING,
    WIFI_CONNECTED,
    LANDSCAPE,
    HEADPHONES,

    /** The app whose package is [Condition.value] is in front. */
    APP_IN_FRONT,
}

@Serializable
data class Condition(
    val type: ConditionType = ConditionType.CHARGING,
    val from: Int = 22 * 60,
    val to: Int = 7 * 60,
    val value: String = "",
    /** When true the condition is turned around ("not charging"). */
    val negate: Boolean = false,
)

/** What a condition can look at; the app fills it from the device, tests fill it by hand. */
data class ConditionEnv(
    val minutesOfDay: Int = 0,
    val charging: Boolean = false,
    val wifi: Boolean = false,
    val landscape: Boolean = false,
    val headphones: Boolean = false,
    val foregroundPackage: String? = null,
)

fun Condition.evaluate(env: ConditionEnv): Boolean {
    val raw = when (type) {
        ConditionType.TIME_RANGE -> {
            val now = env.minutesOfDay
            if (from <= to) now in from until to else now >= from || now < to
        }
        ConditionType.CHARGING -> env.charging
        ConditionType.WIFI_CONNECTED -> env.wifi
        ConditionType.LANDSCAPE -> env.landscape
        ConditionType.HEADPHONES -> env.headphones
        ConditionType.APP_IN_FRONT -> value.isNotBlank() && env.foregroundPackage == value
    }
    return raw != negate
}

/** Runs [then] when the condition holds and [otherwise] when it doesn't (which may be none). */
@Serializable
data class ConditionalSpec(
    val condition: Condition = Condition(),
    val then: ActionRef = ActionRef.None,
    val otherwise: ActionRef = ActionRef.None,
) {
    fun toJson(): String = macroJson.encodeToString(serializer(), this)
    fun pick(env: ConditionEnv): ActionRef = if (condition.evaluate(env)) then else otherwise

    companion object {
        fun fromJson(raw: String?): ConditionalSpec? {
            if (raw.isNullOrBlank()) return null
            return runCatching { macroJson.decodeFromString(serializer(), raw) }.getOrNull()
        }
    }
}

/** The ref itself, or for a macro or a condition every action it can run (nested ones included). */
fun ActionRef.flatten(depth: Int = 0): List<ActionRef> = when {
    depth > MacroSpec.MAX_DEPTH -> emptyList()
    kind == ActionKind.MACRO -> MacroSpec.fromJson(extra)?.runnable().orEmpty().flatMap { it.flatten(depth + 1) }
    kind == ActionKind.CONDITIONAL -> ConditionalSpec.fromJson(extra)
        ?.let { listOf(it.then, it.otherwise).filter { r -> !r.isNone }.flatMap { r -> r.flatten(depth + 1) } }.orEmpty()
    isNone -> emptyList()
    else -> listOf(this)
}
