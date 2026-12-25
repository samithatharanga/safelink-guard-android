# SafeLink Guard — Serverless AI Proxy Backend

Security-hardened, zero-dependency TypeScript proxy for **SafeLink Guard's** optional AI Deep Scan (`POST /v1/analyze`).

## Architecture Overview
- **`src/worker.ts`**: Cloudflare Workers entrypoint backed by `QuotaCoordinatorDurableObject`.
- **`src/nodeServer.ts`**: Portable Node.js 22+ HTTP server adapter (for Cloud Run / Docker / VPS).
- **`src/handler.ts`**: Request validation (`405`/`415`/`413`/`401`/`400`), HMAC-SHA256 identity hashing, atomic quota & rate limiting (`429`/`503`), server-side PII masking, prompt-injection isolation, strict schema validation (`502` on malformed upstream), and zero-content operational logging.
- **`src/quotaDurableObject.ts`**: Single-writer transactional Cloudflare Durable Object ensuring linearizable atomic counters.

> **Why Durable Objects instead of raw KV?**  
> Cloudflare KV is eventually consistent across edge PoPs, meaning concurrent bursts can race past a strict `5/month` limit. `QuotaCoordinatorDurableObject` uses single-threaded transactional storage per UTC month so every increment is strictly atomic. When adapting to Cloud Run / multi-instance Node, replace `InMemoryAtomicQuotaStore` with an atomic Redis `EVAL`/Lua script implementing `QuotaLimiterStore`.

## Security & Privacy Guarantees
- **Zero Secrets in Code:** `AI_API_KEY`, `AI_MODEL_NAME`, `TOKEN_HASH_PEPPER`, and `GLOBAL_MONTHLY_CALL_CAP` are loaded exclusively from environment secrets/variables.
- **No Raw Token or PII Storage:** `X-Install-Token` (UUID v4) and client IPs are HMAC-SHA256 hashed with `TOKEN_HASH_PEPPER` before storage. Server-side redaction masks 13–19 digit card numbers and marked OTP/PIN codes while keeping URLs intact.
- **Zero-Content Logging:** Logs emit only `{ ts, status, latencyMs, errorCode, language, bucket }` (8-char hashed prefix). Scanned text, URLs, raw IPs, raw tokens, and AI responses are never logged.
- **Prompt-Injection Defense:** Untrusted message snippets are wrapped in per-request randomized `<untrusted_message_<nonce>>` XML delimiters and treated strictly as passive data; AI output is restricted to JSON mode and sanitized (HTML/script stripped, score clamped `0..100`, strings bounded).

## Abuse Limitations & Phase 2 Hardening
Anonymous UUID install tokens (`X-Install-Token`) without user login can still be partially bypassed if a malicious actor repeatedly reinstalls the app or rotates VPN/mobile IPs. Our layered defenses (per-IP minute burst limit + daily IP cap + `GLOBAL_MONTHLY_CALL_CAP` kill-switch) limit blast radius for an MVP.

**Phase 2 Hardening (Recommended before high-volume public launch):**  
Integrate the **Google Play Integrity API** on the Android client (`PlayIntegrityManager`) and verify the signed integrity token server-side inside `POST /v1/analyze` (requiring `MEETS_DEVICE_INTEGRITY` / `MEETS_STRONG_INTEGRITY` and matching package name) before consuming quota or calling the AI provider.
