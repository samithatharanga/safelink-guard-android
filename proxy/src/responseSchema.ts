import type { AiStructuredOutput, AiVerdict } from "./types.ts";

export const MAX_SUMMARY_CHARS = 400;
export const MAX_KEY_REASONS = 5;
export const MAX_SAFETY_ADVICE = 4;
export const MAX_ITEM_CHARS = 160;

const VALID_VERDICTS = new Set<AiVerdict>(["SAFE", "SUSPICIOUS", "HIGH_RISK"]);

export function sanitizeAiTextField(raw: string, maxLength: number): string {
  // Strip HTML/script blocks and tags first, then control chars
  const withoutScripts = raw.replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, " ");
  const withoutTags = withoutScripts.replace(/<[^>]*>/g, " ");
  let clean = "";
  for (let i = 0; i < withoutTags.length; i++) {
    const ch = withoutTags[i]!;
    const code = ch.charCodeAt(0);
    if (ch === "\n" || ch === "\r" || ch === "\t") {
      clean += " ";
    } else if (code < 0x20 || code === 0x7f) {
      continue;
    } else {
      clean += ch;
    }
  }
  const normalized = clean.replace(/\s+/g, " ").trim();
  return normalized.length <= maxLength ? normalized : normalized.slice(0, maxLength).trimEnd();
}

export function validateAndSanitizeAiOutput(rawJson: string): AiStructuredOutput | null {
  if (!rawJson || !rawJson.trim()) return null;

  let parsed: unknown;
  try {
    parsed = JSON.parse(rawJson);
  } catch {
    return null;
  }

  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
    return null;
  }

  const obj = parsed as Record<string, unknown>;

  if (typeof obj.aiVerdict !== "string" || !VALID_VERDICTS.has(obj.aiVerdict as AiVerdict)) {
    return null;
  }
  const aiVerdict = obj.aiVerdict as AiVerdict;

  if (typeof obj.aiRiskScore !== "number" || !Number.isFinite(obj.aiRiskScore)) {
    return null;
  }
  const aiRiskScore = Math.max(0, Math.min(100, Math.round(obj.aiRiskScore)));

  if (typeof obj.summary !== "string") {
    return null;
  }
  const summary = sanitizeAiTextField(obj.summary, MAX_SUMMARY_CHARS);
  if (summary.length === 0) {
    return null;
  }

  const keyReasons = sanitizeStringArray(obj.keyReasons, MAX_KEY_REASONS, MAX_ITEM_CHARS);
  const safetyAdvice = sanitizeStringArray(obj.safetyAdvice, MAX_SAFETY_ADVICE, MAX_ITEM_CHARS);

  if (keyReasons === null || safetyAdvice === null) {
    return null;
  }

  return {
    aiVerdict,
    aiRiskScore,
    summary,
    keyReasons,
    safetyAdvice
  };
}

function sanitizeStringArray(
  raw: unknown,
  maxItems: number,
  maxItemChars: number
): string[] | null {
  if (!Array.isArray(raw)) return null;
  const out: string[] = [];
  for (const entry of raw) {
    if (out.length >= maxItems) break;
    if (typeof entry !== "string") continue;
    const cleaned = sanitizeAiTextField(entry, maxItemChars);
    if (cleaned.length > 0) {
      out.push(cleaned);
    }
  }
  return out;
}
