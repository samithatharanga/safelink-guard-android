export type SupportedLanguage = "en" | "si" | "ta";

export type AiVerdict = "SAFE" | "SUSPICIOUS" | "HIGH_RISK";

export interface AnalyzeRequestPayload {
  messageText: string;
  localScore: number;
  localFlagIds: string[];
  language: SupportedLanguage;
}

export interface AiStructuredOutput {
  aiVerdict: AiVerdict;
  aiRiskScore: number;
  summary: string;
  keyReasons: string[];
  safetyAdvice: string[];
}

export interface AnalyzeSuccessResponse extends AiStructuredOutput {
  remainingQuota: number;
  resetAt: string;
}

export interface ProxyEnvConfig {
  aiApiKey: string;
  aiModelName: string;
  aiApiBaseUrl: string;
  tokenHashPepper: string;
  globalMonthlyCallCap: number;
  allowedOrigins: string[];
}

export interface OperationalLogEvent {
  ts: string;
  status: number;
  latencyMs: number;
  errorCode: string;
  language: SupportedLanguage | "unknown";
  bucket: string;
}
