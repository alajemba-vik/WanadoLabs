/*
 * The WanadoLabs AI proxy. Lab Studio's "WanadoLabs AI" choice sends its requests here without a
 * key: writing a lab goes to Claude (Anthropic Messages API) with the secret ANTHROPIC_KEY, and
 * drawing a lab's cover picture goes to Google Gemini (its OpenAI-style images endpoint) with the
 * secret GEMINI_KEY. Neither key is ever in the app, the web page or the repository.
 *
 * It only accepts those two calls, only the models listed below, from the
 * WanadoLabs website, its local development server or the apps (which send no Origin), with about
 * PER_VISITOR calls a minute from one address. Cloudflare's rate limit is best effort (counted per
 * data centre, bursts get through), so the spend limits set on the keys (Anthropic console,
 * Google Cloud quota and budget) are what cap the total.
 *
 * Limits reach the app in two shapes, because the app reads a 429 by its message: one containing
 * "used up" means today's free AI is gone, any other 429 means "wait a minute". So the Worker
 * reads the provider's body on a 400, 402 or 429 and tells the two apart:
 * - Anthropic: the organization's spend cap (429, error_code enforced_spend_limit_reached), the
 *   owner's own spend limit (400 "You have reached your specified ... API usage limits") and an
 *   ended credit (400 "credit balance is too low") are "used up". Any other 429 (requests or
 *   tokens a minute, or the ramp limit) is "busy", with the provider's retry-after passed on.
 * - Gemini: a 402, or a 429 whose quota is per day, is "used up"; a per-minute 429 is "busy".
 * Every other reply, 529 overloaded included, streams through unchanged.
 */

// ANTHROPIC_BASE and GOOGLE_BASE exist only so a local test (`wrangler dev --var`) can point the
// Worker at a mock provider. Never set them in wrangler.toml or as secrets.
const ANTHROPIC = "https://api.anthropic.com";
const GOOGLE = "https://generativelanguage.googleapis.com";
const GOOGLE_IMAGES_PATH = "/v1beta/openai/images/generations";

const USED_UP = "Today's free WanadoLabs AI is used up. Try again tomorrow.";
const BUSY = "WanadoLabs AI is busy right now. Wait a minute and try again.";
const PICTURES_USED_UP = "Today's free WanadoLabs AI pictures are used up. Try again tomorrow, or add a photo.";
const PICTURES_BUSY = "WanadoLabs AI pictures are busy right now. Wait a minute and try again.";

/** The paths Lab Studio calls, and the models each may use. */
const ALLOWED = {
  "/v1/messages": ["claude-sonnet-5-5", "claude-haiku-5-5"],
  "/images/generations": ["gemini-2.5-flash-image"],
};

/** A lab is long, but not longer than this; keeps one request's cost known. */
const MAX_OUTPUT_TOKENS = 16000;

/** Web pages allowed to call; the apps send no Origin at all. */
function allowedOrigin(origin) {
  if (!origin) return true;
  return (
    origin === "https://wanadolabs.web.app" ||
    origin === "https://wanadolabs.firebaseapp.com" ||
    /^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/.test(origin)
  );
}

function cors(origin) {
  return {
    "Access-Control-Allow-Origin": origin || "*",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers":
      "Content-Type, Authorization, x-api-key, anthropic-version, anthropic-beta, anthropic-dangerous-direct-browser-access",
    "Access-Control-Max-Age": "86400",
    Vary: "Origin",
  };
}

/** An error in the Anthropic shape Lab Studio already reads. */
function error(status, message, origin, retryAfter) {
  const type = status === 429 ? "rate_limit_error" : "invalid_request_error";
  const headers = { "Content-Type": "application/json", ...cors(origin) };
  if (retryAfter) headers["Retry-After"] = retryAfter;
  return new Response(JSON.stringify({ type: "error", error: { type, message } }), { status, headers });
}

/** The statuses whose body says whether a limit is for the day or for the minute. */
function mayBeLimit(status) {
  return status === 400 || status === 402 || status === 429;
}

/**
 * Claude's limit replies, in the app's two shapes. A 400 that isn't a spend or credit limit goes
 * back as it came (its body already read, so rebuilt from the text).
 */
async function claudeLimit(upstream, origin) {
  const text = await upstream.text();
  let parsed = {};
  try {
    parsed = JSON.parse(text);
  } catch {}
  const err = (parsed && parsed.error) || {};
  const message = String(err.message || "");
  const code = err.details && err.details.error_code;
  const usedUp =
    code === "enforced_spend_limit_reached" ||
    /You have reached your specified (workspace )?API usage limits/i.test(message) ||
    /credit balance is too low/i.test(message);
  if (usedUp || upstream.status === 402) return error(429, USED_UP, origin);
  if (upstream.status === 429) return error(429, BUSY, origin, upstream.headers.get("retry-after"));
  return passOn(upstream, origin, text);
}

/** Gemini's limit replies: a daily quota (or a 402) is used up, a per-minute one is busy. */
async function pictureLimit(upstream, origin) {
  const text = await upstream.text();
  if (upstream.status === 402 || (upstream.status === 429 && /PerDay|per day|daily/i.test(text))) {
    return error(429, PICTURES_USED_UP, origin);
  }
  if (upstream.status === 429) return error(429, PICTURES_BUSY, origin, upstream.headers.get("retry-after"));
  return passOn(upstream, origin, text);
}

export default {
  async fetch(request, env) {
    const origin = request.headers.get("Origin");
    if (!allowedOrigin(origin)) return error(403, "This address can't use WanadoLabs AI.", null);
    if (request.method === "OPTIONS") return new Response(null, { headers: cors(origin) });
    if (request.method !== "POST") return error(405, "Use POST.", origin);

    const path = new URL(request.url).pathname;
    const models = ALLOWED[path];
    if (!models) return error(404, "Not a WanadoLabs AI call.", origin);

    const visitor = request.headers.get("CF-Connecting-IP") || "unknown";
    const { success } = await env.PER_VISITOR.limit({ key: visitor });
    if (!success) return error(429, "Too many requests from here. Wait a minute and try again.", origin);

    let body;
    try {
      body = await request.json();
    } catch {
      return error(400, "The request isn't JSON.", origin);
    }
    if (!models.includes(body.model)) return error(400, `Model ${body.model} isn't offered here.`, origin);
    if (path === "/images/generations") {
      const picture = { model: body.model, prompt: String(body.prompt || "").slice(0, 2000), n: 1, response_format: "b64_json" };
      const upstream = await fetch((env.GOOGLE_BASE || GOOGLE) + GOOGLE_IMAGES_PATH, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${env.GEMINI_KEY}` },
        body: JSON.stringify(picture),
      });
      if (mayBeLimit(upstream.status)) return pictureLimit(upstream, origin);
      return passOn(upstream, origin);
    }

    // Only the fields Lab Studio sends go on, so a caller can't raise the cost another way.
    const asked = body;
    body = {
      model: asked.model,
      max_tokens: Math.min(Number(asked.max_tokens) || MAX_OUTPUT_TOKENS, MAX_OUTPUT_TOKENS),
      system: asked.system,
      messages: asked.messages,
    };
    if (asked.output_config && typeof asked.output_config.effort === "string") {
      body.output_config = { effort: asked.output_config.effort };
    }
    if (asked.fallbacks === "default") body.fallbacks = "default";

    const headers = {
      "Content-Type": "application/json",
      "x-api-key": env.ANTHROPIC_KEY,
      "anthropic-version": request.headers.get("anthropic-version") || "2023-06-01",
    };
    const beta = request.headers.get("anthropic-beta");
    if (beta) headers["anthropic-beta"] = beta;
    const upstream = await fetch((env.ANTHROPIC_BASE || ANTHROPIC) + path, {
      method: "POST",
      headers,
      body: JSON.stringify(body),
    });
    // A spend or credit limit is "used up" for the day; a rate limit only "busy" for a minute.
    if (mayBeLimit(upstream.status)) return claudeLimit(upstream, origin);
    return passOn(upstream, origin);
  },
};

/**
 * Hands the provider's answer back as it came, with this Worker's CORS headers. [text] is the
 * body when it has already been read; otherwise the body streams through.
 */
function passOn(upstream, origin, text) {
  const reply = new Headers(upstream.headers);
  for (const [name, value] of Object.entries(cors(origin))) reply.set(name, value);
  if (text !== undefined) {
    reply.delete("Content-Length");
    reply.delete("Content-Encoding");
  }
  return new Response(text !== undefined ? text : upstream.body, { status: upstream.status, headers: reply });
}
