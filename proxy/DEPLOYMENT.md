# Deployment Guide — SafeLink Guard AI Proxy

## 1. Prerequisites
- A Cloudflare Workers account (recommended) or a Node.js 22+ container runtime (Google Cloud Run / Fly.io / Render).
- An AI provider API key (e.g., Google AI Studio / Gemini API key) kept strictly on the server.

## 2. Configure Provider Hard Budget Alerts (Critical)
Before deploying, configure billing safeguards in your AI provider dashboard:
1. Open your cloud billing / provider console and set a **monthly hard spend alert** (e.g., 50%, 80%, 100% of your free/MVP budget).
2. Set `GLOBAL_MONTHLY_CALL_CAP` (e.g., `5000`) in your proxy environment as an application-level kill-switch that returns HTTP `503` if reached.

## 3. Deploy on Cloudflare Workers (Recommended)
1. Copy the template config in `proxy/`:
   ```sh
   cp wrangler.toml.example wrangler.toml
   ```
   *(Never commit `wrangler.toml` if you customize sensitive vars; it is gitignored.)*
2. Set your server secrets via Wrangler (never put them in `wrangler.toml`):
   ```sh
   npx wrangler secret put AI_API_KEY
   npx wrangler secret put TOKEN_HASH_PEPPER
   ```
   Generate a strong `TOKEN_HASH_PEPPER`:
   ```sh
   openssl rand -hex 32
   ```
3. Verify non-secret variables in `wrangler.toml`:
   - `AI_MODEL_NAME = "gemini-2.5-flash-lite"` (or your chosen Flash-class model)
   - `AI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"`
   - `GLOBAL_MONTHLY_CALL_CAP = "5000"`
   - `ALLOWED_ORIGINS = ""` (keep blank for native mobile-only lockdown)
4. Deploy:
   ```sh
   npx wrangler deploy
   ```
   Note the deployed `https://...workers.dev` URL.

## 4. Alternative: Deploy on Node.js 22+ / Google Cloud Run
1. Set environment variables in Cloud Run Secret Manager / service configuration:
   - `AI_API_KEY` (Secret)
   - `TOKEN_HASH_PEPPER` (Secret)
   - `AI_MODEL_NAME`
   - `AI_API_BASE_URL=https://generativelanguage.googleapis.com/v1beta`
   - `GLOBAL_MONTHLY_CALL_CAP=5000`
   - `ALLOWED_ORIGINS=`
2. Start command: `node src/nodeServer.ts` (listens on `PORT`, default `8080`). For multi-instance scaling, wire a Redis-backed `QuotaLimiterStore`.

## 5. Run Proxy Unit Tests Locally
```sh
cd proxy
npm test
```

## 6. Connect the SafeLink Guard Android App
Pass your HTTPS proxy URL at build time via Gradle property or environment variable (never hardcode it in tracked source files):
```sh
./gradlew :app:assembleDebug -PAI_PROXY_BASE_URL=https://your-proxy.example.workers.dev
```
Or set `AI_PROXY_BASE_URL=https://your-proxy.example.workers.dev` in your local untracked `.env` / CI environment before building. When `AI_PROXY_BASE_URL` is omitted or blank, the Android app runs 100% offline with unlimited local scanning and gracefully shows AI Deep Scan as unconfigured.
