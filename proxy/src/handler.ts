import type { AiProviderClient } from "./aiClient.ts";
import { hmacSha256Hex, isValidUuidV4 } from "./crypto.ts";
import { redactPiiForAi } from "./piiRedactor.ts";
import {
  IP_BURST_PER_MINUTE_LIMIT,
  IP_DAILY_LIMIT,
  PER_INSTALL_MONTHLY_LIMIT,
  computeUtcQuotaWindows,
  type QuotaLimiterStore
} from "./storage.ts";
import type {
  AnalyzeSuccessResponse,
  OperationalLogEvent,
  ProxyEnvConfig,
  SupportedLanguage
} from "./types.ts";
import {
  MAX_RAW_BODY_BYTES,
  isJsonContentType,
  readUtf8BodyWithLimit,
  validateAnalyzePayload
} from "./validation.ts";

export interface HandlerDependencies {
  config: ProxyEnvConfig;
  quotaStore: QuotaLimiterStore;
  aiClient: AiProviderClient;
  logger?: (event: OperationalLogEvent) => void;
  nowFn?: () => Date;
}

const defaultLogger = (event: OperationalLogEvent): void => {
  console.log(JSON.stringify(event));
};

export function createAnalyzeHandler(deps: HandlerDependencies) {
  const logger = deps.logger ?? defaultLogger;
  const nowFn = deps.nowFn ?? (() => new Date());

  return async (request: Request, clientIp: string = "0.0.0.0"): Promise<Response> => {
    const startedAt = Date.now();
    const url = new URL(request.url);
    const requestOrigin = request.headers.get("Origin");
    const corsOrigin = resolveAllowedCorsOrigin(requestOrigin, deps.config.allowedOrigins);

    let logLanguage: SupportedLanguage | "unknown" = "unknown";
    let logBucket = "anon";

    const finalize = (
      status: number,
      body: Record<string, unknown>,
      errorCode: string
    ): Response => {
      logger({
        ts: nowFn().toISOString(),
        status,
        latencyMs: Math.max(0, Date.now() - startedAt),
        errorCode,
        language: logLanguage,
        bucket: logBucket
      });

      const headers = new Headers({
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store",
        "X-Content-Type-Options": "nosniff"
      });
      if (corsOrigin) {
        headers.set("Access-Control-Allow-Origin", corsOrigin);
        headers.set("Vary", "Origin");
      }

      return new Response(JSON.stringify(body), { status, headers });
    };

    if (url.pathname !== "/v1/analyze") {
      return finalize(404, { error: "not_found" }, "not_found");
    }

    if (request.method === "OPTIONS" && corsOrigin) {
      return new Response(null, {
        status: 204,
        headers: {
          "Access-Control-Allow-Origin": corsOrigin,
          "Access-Control-Allow-Methods": "POST, OPTIONS",
          "Access-Control-Allow-Headers": "Content-Type, X-Install-Token, X-App-Platform",
          "Access-Control-Max-Age": "600",
          "Cache-Control": "no-store",
          "X-Content-Type-Options": "nosniff",
          Vary: "Origin"
        }
      });
    }

    if (request.method !== "POST") {
      return finalize(405, { error: "method_not_allowed" }, "method_not_allowed");
    }

    if (!isJsonContentType(request.headers.get("Content-Type"))) {
      return finalize(415, { error: "unsupported_media_type" }, "unsupported_media_type");
    }

    const installToken = request.headers.get("X-Install-Token")?.trim();
    if (!isValidUuidV4(installToken)) {
      return finalize(401, { error: "invalid_install_token" }, "invalid_install_token");
    }

    const bodyRead = await readUtf8BodyWithLimit(request, MAX_RAW_BODY_BYTES);
    if (!bodyRead.ok) {
      return finalize(bodyRead.status, { error: bodyRead.errorCode }, bodyRead.errorCode);
    }

    const validation = validateAnalyzePayload(bodyRead.text);
    if (!validation.ok) {
      return finalize(validation.status, { error: validation.errorCode }, validation.errorCode);
    }

    const payload = validation.payload;
    logLanguage = payload.language;

    const [installHash, ipHash] = await Promise.all([
      hmacSha256Hex(deps.config.tokenHashPepper, installToken),
      hmacSha256Hex(deps.config.tokenHashPepper, clientIp.trim() || "0.0.0.0")
    ]);
    logBucket = installHash.slice(0, 8);

    const windows = computeUtcQuotaWindows(nowFn());
    const decision = await deps.quotaStore.checkAndConsume({
      installHash,
      ipHash,
      windows,
      perInstallMonthlyLimit: PER_INSTALL_MONTHLY_LIMIT,
      ipPerMinuteLimit: IP_BURST_PER_MINUTE_LIMIT,
      ipDailyLimit: IP_DAILY_LIMIT,
      globalMonthlyCap: deps.config.globalMonthlyCallCap
    });

    if (!decision.allowed) {
      return finalize(
        decision.statusCode,
        {
          error: decision.reason,
          remainingQuota: decision.remainingQuota,
          resetAt: decision.resetAt
        },
        decision.reason
      );
    }

    const redactedMessage = redactPiiForAi(payload.messageText);
    const aiOutput = await deps.aiClient.analyze({
      redactedMessage,
      localScore: payload.localScore,
      localFlagIds: payload.localFlagIds,
      language: payload.language
    });

    if (!aiOutput) {
      await deps.quotaStore.refundOnUpstreamFailure({
        installHash,
        monthKey: windows.monthKey
      });
      return finalize(502, { error: "upstream_ai_unavailable" }, "upstream_ai_unavailable");
    }

    const responseBody: AnalyzeSuccessResponse = {
      aiVerdict: aiOutput.aiVerdict,
      aiRiskScore: aiOutput.aiRiskScore,
      summary: aiOutput.summary,
      keyReasons: aiOutput.keyReasons,
      safetyAdvice: aiOutput.safetyAdvice,
      remainingQuota: decision.remainingQuota,
      resetAt: decision.resetAt
    };

    return finalize(200, responseBody as unknown as Record<string, unknown>, "ok");
  };
}

function resolveAllowedCorsOrigin(
  requestOrigin: string | null,
  allowedOrigins: string[]
): string | null {
  if (!requestOrigin || allowedOrigins.length === 0) return null;
  return allowedOrigins.includes(requestOrigin) ? requestOrigin : null;
}
