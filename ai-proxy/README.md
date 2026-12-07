# WanadoLabs AI proxy

A small Cloudflare Worker that lets Lab Studio's **WanadoLabs AI** choice write labs with Claude and
draw their cover pictures with Google Gemini without any key in the app, the web page or this repository. The app sends Anthropic Messages API
requests here with no key; the Worker checks them and adds the key from its secret.

It accepts only `POST /v1/messages` (Claude) and `POST /images/generations` (Gemini), only the models listed in `src/index.js`, only from the
WanadoLabs website, a local development server or the apps, with Cloudflare's rate limit of about 10
calls a minute from one address (best effort: Cloudflare counts per data centre and lets bursts
through, as measured on 7 December). The spend limit on the Anthropic workspace and the quota and budget on the Google key cap the total cost: they are the real limit.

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
