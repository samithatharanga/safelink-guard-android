import type { ProxyEnvConfig } from "./types.ts";

export interface RawEnv {
  AI_API_KEY?: string;
  AI_MODEL_NAME?: string;
  AI_API_BASE_URL?: string;
  TOKEN_HASH_PEPPER?: string;
  GLOBAL_MONTHLY_CALL_CAP?: string;
  ALLOWED_ORIGINS?: string;
}

export function loadProxyConfig(env: RawEnv): ProxyEnvConfig {
  const aiApiKey = (env.AI_API_KEY ?? "").trim();
  const aiModelName = (env.AI_MODEL_NAME ?? "").trim();
  const aiApiBaseUrl = (env.AI_API_BASE_URL ?? "").trim().replace(/\/+$/, "");
  const tokenHashPepper = (env.TOKEN_HASH_PEPPER ?? "").trim();

  if (!aiApiKey) {
    throw new Error("Missing required secret: AI_API_KEY");
  }
  if (!aiModelName) {
    throw new Error("Missing required variable: AI_MODEL_NAME");
  }
  if (!aiApiBaseUrl || !aiApiBaseUrl.toLowerCase().startsWith("https://")) {
    throw new Error("AI_API_BASE_URL must be configured with https://");
  }
  if (!tokenHashPepper || tokenHashPepper.length < 16) {
    throw new Error("TOKEN_HASH_PEPPER must be configured (at least 16 chars)");
  }

  const rawCap = (env.GLOBAL_MONTHLY_CALL_CAP ?? "").trim();
  const parsedCap = Number.parseInt(rawCap, 10);
  if (!Number.isInteger(parsedCap) || parsedCap <= 0) {
    throw new Error("GLOBAL_MONTHLY_CALL_CAP must be a positive integer");
  }

  const allowedOrigins = (env.ALLOWED_ORIGINS ?? "")
    .split(",")
    .map((origin) => origin.trim())
    .filter((origin) => origin.length > 0 && origin !== "*");

  return {
    aiApiKey,
    aiModelName,
    aiApiBaseUrl,
    tokenHashPepper,
    globalMonthlyCallCap: parsedCap,
    allowedOrigins
  };
}
