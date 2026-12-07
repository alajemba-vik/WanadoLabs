# WanadoLabs AI proxy

A small Cloudflare Worker that lets Lab Studio's **WanadoLabs AI** choice write labs with Claude and
draw their cover pictures with Google Gemini without any key in the app, the web page or this repository. The app sends Anthropic Messages API
requests here with no key; the Worker checks them and adds the key from its secret.

It accepts only `POST /v1/messages` (Claude) and `POST /images/generations` (Gemini), only the models listed in `src/index.js`, only from the
WanadoLabs website, a local development server or the apps, with Cloudflare's rate limit of about 10
calls a minute from one address (best effort: Cloudflare counts per data centre and lets bursts
through, as measured on 7 December). The spend limit on the Anthropic workspace and the quota and budget on the Google key cap the total cost: they are the real limit.

## Limits the app sees

The app reads a 429 by its message: one saying "used up" means today's free AI is gone, any other
means "wait a minute". The Worker reads the provider's body on a 400, 402 or 429 to pick one:

| Provider reply | Worker reply |
| --- | --- |
| Anthropic 429 `enforced_spend_limit_reached` (spend cap) | 429 "Today's free WanadoLabs AI is used up…" |
| Anthropic 400 "You have reached your specified (workspace) API usage limits" (the owner's spend limit) | same |
| Anthropic 400 "credit balance is too low", or a 402 | same |
| Anthropic 429 rate or ramp limit | 429 "WanadoLabs AI is busy right now…", with its `retry-after` |
| Gemini 429 with a daily quota (`PerDay`, "per day", "daily"), or a 402 | 429 "Today's free WanadoLabs AI pictures are used up…" |
| Gemini 429 per minute | 429 "WanadoLabs AI pictures are busy right now…", with its `retry-after` |
| Anything else (200, other 400s, 401, 403, 404, 5xx, Anthropic 529) | passed through unchanged |

To test this locally, point the Worker at a mock provider with fake keys (never set these in
`wrangler.toml`):

```bash
npx wrangler dev --var ANTHROPIC_BASE:http://localhost:8799 --var GOOGLE_BASE:http://localhost:8799 \
  --var ANTHROPIC_KEY:fake --var GEMINI_KEY:fake
```

## Deploy

```bash
cd ai-proxy
npx wrangler login                        # once, opens the browser
npx wrangler secret put ANTHROPIC_KEY     # paste the key when asked; it is stored only in Cloudflare
npx wrangler secret put GEMINI_KEY        # for cover pictures; leave it out and drawing answers with an error
npx wrangler deploy                       # prints the Worker's address
```

Put the printed address in `local.properties` as `AI_PROXY_URL=https://…workers.dev` (or pass
`-PAI_PROXY_URL=…`) and rebuild the apps. An empty `AI_PROXY_URL` hides WanadoLabs AI.

To switch it off, delete the key in the Anthropic console or run `npx wrangler delete`.
