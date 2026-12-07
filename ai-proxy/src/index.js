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
 */

const ANTHROPIC = "https://api.anthropic.com";
const GOOGLE_IMAGES = "https://generativelanguage.googleapis.com/v1beta/openai/images/generations";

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
function error(status, message, origin) {
  const type = status === 429 ? "rate_limit_error" : "invalid_request_error";
  return new Response(JSON.stringify({ type: "error", error: { type, message } }), {
    status,
    headers: { "Content-Type": "application/json", ...cors(origin) },
  });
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
      const upstream = await fetch(GOOGLE_IMAGES, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${env.GEMINI_KEY}` },
        body: JSON.stringify(picture),
      });
      if (upstream.status === 429 || upstream.status === 402) {
        return error(429, "Today's free WanadoLabs AI pictures are used up. Try again tomorrow, or add a photo.", origin);
      }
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
    const upstream = await fetch(ANTHROPIC + path, { method: "POST", headers, body: JSON.stringify(body) });
    // The key's limit is reached (rate or spend), or its credit has ended: say so plainly.
    if (upstream.status === 429 || upstream.status === 402) {
      return error(429, "Today's free WanadoLabs AI is used up. Try again tomorrow.", origin);
    }
    return passOn(upstream, origin);
  },
};

/** Hands the provider's answer back as it came, with this Worker's CORS headers. */
function passOn(upstream, origin) {
  const reply = new Headers(upstream.headers);
  for (const [name, value] of Object.entries(cors(origin))) reply.set(name, value);
  return new Response(upstream.body, { status: upstream.status, headers: reply });
}
