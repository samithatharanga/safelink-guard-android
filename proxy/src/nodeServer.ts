import http from "node:http";
import { pathToFileURL } from "node:url";
import { GeminiProxyAiClient } from "./aiClient.ts";
import { loadProxyConfig } from "./config.ts";
import { createAnalyzeHandler } from "./handler.ts";
import { InMemoryAtomicQuotaStore, type QuotaLimiterStore } from "./storage.ts";
import { MAX_RAW_BODY_BYTES } from "./validation.ts";

/**
 * Portable Node.js HTTP server adapter (for Cloud Run, Docker, or VPS).
 * For multi-instance Cloud Run deployments, pass a Redis-backed QuotaLimiterStore.
 */
export function createNodeAnalyzeServer(
  env: Record<string, string | undefined> = process.env,
  quotaStore: QuotaLimiterStore = new InMemoryAtomicQuotaStore()
): http.Server {
  const config = loadProxyConfig(env);
  const aiClient = new GeminiProxyAiClient(config);
  const handler = createAnalyzeHandler({
    config,
    quotaStore,
    aiClient
  });

  return http.createServer(async (req, res) => {
    try {
      const chunks: Buffer[] = [];
      let totalBytes = 0;
      let tooLarge = false;

      for await (const chunk of req) {
        const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
        totalBytes += buf.byteLength;
        if (totalBytes > MAX_RAW_BODY_BYTES + 1) {
          tooLarge = true;
          break;
        }
        chunks.push(buf);
      }

      if (tooLarge) {
        res.writeHead(413, {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "no-store",
          "X-Content-Type-Options": "nosniff"
        });
        res.end(JSON.stringify({ error: "payload_too_large" }));
        return;
      }

      const host = req.headers.host ?? "localhost";
      const fullUrl = `https://${host}${req.url ?? "/"}`;
      const headers = new Headers();
      for (const [key, value] of Object.entries(req.headers)) {
        if (typeof value === "string") {
          headers.set(key, value);
        } else if (Array.isArray(value)) {
          headers.set(key, value.join(", "));
        }
      }

      const method = req.method ?? "GET";
      const bodyBuffer = method === "GET" || method === "HEAD" ? undefined : Buffer.concat(chunks);
      const webRequest = new Request(fullUrl, {
        method,
        headers,
        body: bodyBuffer
      });

      const forwardedFor = req.headers["x-forwarded-for"];
      const clientIp =
        (typeof forwardedFor === "string" ? forwardedFor.split(",")[0]?.trim() : undefined) ??
        req.socket.remoteAddress ??
        "0.0.0.0";

      const webResponse = await handler(webRequest, clientIp);
      const responseHeaders: Record<string, string> = {};
      webResponse.headers.forEach((value, key) => {
        responseHeaders[key] = value;
      });
      res.writeHead(webResponse.status, responseHeaders);
      const responseText = await webResponse.text();
      res.end(responseText);
    } catch {
      res.writeHead(500, {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store",
        "X-Content-Type-Options": "nosniff"
      });
      res.end(JSON.stringify({ error: "internal_error" }));
    }
  });
}

const isMain =
  typeof process !== "undefined" &&
  process.argv[1] !== undefined &&
  import.meta.url === pathToFileURL(process.argv[1]).href;

if (isMain) {
  const port = Number.parseInt(process.env.PORT ?? "8080", 10);
  const server = createNodeAnalyzeServer();
  server.listen(port, () => {
    console.log(JSON.stringify({ ts: new Date().toISOString(), event: "proxy_listening", port }));
  });
}
