package com.wanadolabs.studio

/**
 * Why a call to the person's AI failed. Lab Studio puts each one into words (strings_studio.xml).
 */
enum class AiProblem {
    /** Claude's safety checks turned the request down. */
    CLAUDE_DECLINED,
    CLAUDE_EMPTY_ANSWER,
    /** The answer reached the length limit before the lab was complete. */
    CUT_OFF,
    /** An OpenAI-style service answered with no choices at all. */
    NO_ANSWER,
    EMPTY_ANSWER,
    NO_PICTURE,
    /** A local Ollama didn't answer: often it isn't running, or it doesn't accept this website. */
    OLLAMA_UNREACHABLE,
    UNREACHABLE,
    /** The person's Anthropic organization refuses any call made from a web page. */
    BROWSER_CALLS_BLOCKED,
    KEY_REJECTED,
    MODEL_NOT_FOUND,
    TOO_MANY_REQUESTS,
    /** WanadoLabs AI's per-visitor or daily limit is reached (its Worker answered 429). */
    FREE_LIMIT_REACHED,
    /** WanadoLabs AI's picture limit is reached (its Worker answered 429 to a drawing). */
    FREE_PICTURES_USED_UP,
    /** The service itself failed (a 5xx status). */
    SERVICE_FAILED,
    /** Any other refusal, or an answer in a shape the app can't read. */
    REQUEST_FAILED,
    /** Every try of the lab author failed the lab checks. */
    NO_WORKING_LAB,
}

/**
 * A call to the person's AI failed because of [problem]. [status] is the HTTP status when the
 * provider answered with an error. [detail] is the provider's own explanation, or for
 * [AiProblem.NO_WORKING_LAB] the checker's last findings; blank when there is none. The message is
 * for logs only: what people read comes from [problem].
 */
class AiException(
    val problem: AiProblem,
    val status: Int? = null,
    val detail: String = "",
) : Exception(listOfNotNull(problem.name, status, detail.ifBlank { null }).joinToString(" "))
