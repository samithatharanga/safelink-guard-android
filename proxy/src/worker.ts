import { GeminiProxyAiClient } from "./aiClient.ts";
import { loadProxyConfig, type RawEnv } from "./config.ts";
import { createAnalyzeHandler } from "./handler.ts";
import {
  DurableObjectQuotaStore,
  QuotaCoordinatorDurableObject,
  type DurableObjectNamespaceLike
} from "./quotaDurableObject.ts";

export { QuotaCoordinatorDurableObject };

export interface WorkerEnv extends RawEnv {
  QUOTA_DO: DurableObjectNamespaceLike;
}

export default {
  async fetch(request: Request, env: WorkerEnv): Promise<Response> {
    const config = loadProxyConfig(env);
    const quotaStore = new DurableObjectQuotaStore(env.QUOTA_DO);
    const aiClient = new GeminiProxyAiClient(config);
    const handler = createAnalyzeHandler({
      config,
      quotaStore,
      aiClient
    });

    const clientIp =
      request.headers.get("CF-Connecting-IP") ??
      request.headers.get("X-Forwarded-For")?.split(",")[0]?.trim() ??
      "0.0.0.0";

    return handler(request, clientIp);
  }
};
