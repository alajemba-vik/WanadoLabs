/*
 * The WanadoLabs AI proxy. Lab Studio's "WanadoLabs AI" choice sends Anthropic Messages API requests
 * here without a key; this Worker checks them, adds the key from its secret ANTHROPIC_KEY and passes
 * them on, so the key is never in the app, the web page or the repository.
 *
 * It only accepts the call Lab Studio makes to write a lab, only the models listed below, from the
 * WanadoLabs website, its local development server or the apps (which send no Origin), and at most
 * PER_VISITOR calls a minute from one address. The spend limit set on the key's workspace in the
 * Anthropic console caps the total.
 */

const ANTHROPIC = "https://api.anthropic.com";

/** The paths Lab Studio calls, and the models each may use. */
const ALLOWED = {
  "/v1/messages": ["claude-sonnet-5-5", "claude-haiku-5-5"],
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
      "Content-Type, x-api-key, anthropic-version, anthropic-beta, anthropic-dangerous-direct-browser-access",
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
    if (typeof body.max_tokens === "number") body.max_tokens = Math.min(body.max_tokens, MAX_OUTPUT_TOKENS);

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
      return error(429, "Today's free WanadoLabs AI is used up. Try again tomorrow, or use your own key.", origin);
    }
    const reply = new Headers(upstream.headers);
    for (const [name, value] of Object.entries(cors(origin))) reply.set(name, value);
    return new Response(upstream.body, { status: upstream.status, headers: reply });
  },
};
