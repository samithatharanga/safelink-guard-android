import type { AnalyzeRequestPayload, SupportedLanguage } from "./types.ts";

export const MAX_RAW_BODY_BYTES = 8 * 1024; // 8 KB
export const MAX_MESSAGE_CHARS = 2000;
export const MAX_FLAG_IDS = 20;
export const MAX_FLAG_ID_CHARS = 64;

const ZERO_WIDTH_ALWAYS_STRIP = new Set(["\u200B", "\uFEFF", "\u2060", "\u00AD"]);
const JOINER_CHARS = new Set(["\u200C", "\u200D"]);

function isIndicChar(ch: string | undefined): boolean {
  if (!ch) return false;
  const code = ch.charCodeAt(0);
  return (code >= 0x0d80 && code <= 0x0dff) || (code >= 0x0b80 && code <= 0x0bff);
}

export function stripControlAndInvisibleChars(input: string): string {
  let out = "";
  for (let i = 0; i < input.length; i++) {
    const ch = input[i]!;
    if (ZERO_WIDTH_ALWAYS_STRIP.has(ch)) continue;
    if (JOINER_CHARS.has(ch)) {
      if (isIndicChar(input[i - 1]) || isIndicChar(input[i + 1])) {
        out += ch;
      }
      continue;
    }
    const code = ch.charCodeAt(0);
    if (ch === "\n" || ch === "\r" || ch === "\t") {
      out += " ";
      continue;
    }
    if (code < 0x20 || code === 0x7f) {
      continue;
    }
    out += ch;
  }
  return out.trim();
}

export function isJsonContentType(contentType: string | null): boolean {
  if (!contentType) return false;
  const mediaType = contentType.split(";")[0]?.trim().toLowerCase();
  return mediaType === "application/json";
}

export type BodyReadResult =
  | { ok: true; text: string }
  | { ok: false; status: 413 | 400; errorCode: string };

export async function readUtf8BodyWithLimit(
  request: Request,
  maxBytes: number = MAX_RAW_BODY_BYTES
): Promise<BodyReadResult> {
  const declaredLenHeader = request.headers.get("Content-Length");
  if (declaredLenHeader !== null) {
    const declaredLen = Number.parseInt(declaredLenHeader, 10);
    if (Number.isFinite(declaredLen) && declaredLen > maxBytes) {
      return { ok: false, status: 413, errorCode: "payload_too_large" };
    }
  }

  if (!request.body) {
    return { ok: false, status: 400, errorCode: "empty_body" };
  }

  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let totalBytes = 0;

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        totalBytes += value.byteLength;
        if (totalBytes > maxBytes) {
          await reader.cancel().catch(() => undefined);
          return { ok: false, status: 413, errorCode: "payload_too_large" };
        }
        chunks.push(value);
      }
    }
  } catch {
    return { ok: false, status: 400, errorCode: "unreadable_body" };
  }

  const combined = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    combined.set(chunk, offset);
    offset += chunk.byteLength;
  }

  const text = new TextDecoder("utf-8", { fatal: false }).decode(combined);
  return { ok: true, text };
}

export type PayloadValidationResult =
  | { ok: true; payload: AnalyzeRequestPayload }
  | { ok: false; status: 400; errorCode: string };

export function validateAnalyzePayload(rawText: string): PayloadValidationResult {
  let parsed: unknown;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    return { ok: false, status: 400, errorCode: "invalid_json" };
  }

  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
    return { ok: false, status: 400, errorCode: "invalid_payload_object" };
  }

  const record = parsed as Record<string, unknown>;

  if (typeof record.messageText !== "string") {
    return { ok: false, status: 400, errorCode: "invalid_message_text" };
  }
  const cleanMessage = stripControlAndInvisibleChars(record.messageText);
  if (cleanMessage.length === 0) {
    return { ok: false, status: 400, errorCode: "empty_message_text" };
  }
  if (cleanMessage.length > MAX_MESSAGE_CHARS) {
    return { ok: false, status: 400, errorCode: "message_too_long" };
  }

  if (
    typeof record.localScore !== "number" ||
    !Number.isInteger(record.localScore) ||
    record.localScore < 0 ||
    record.localScore > 100
  ) {
    return { ok: false, status: 400, errorCode: "invalid_local_score" };
  }

  const localFlagIds: string[] = [];
  if (record.localFlagIds !== undefined) {
    if (!Array.isArray(record.localFlagIds)) {
      return { ok: false, status: 400, errorCode: "invalid_local_flags" };
    }
    if (record.localFlagIds.length > MAX_FLAG_IDS) {
      return { ok: false, status: 400, errorCode: "too_many_local_flags" };
    }
    for (const item of record.localFlagIds) {
      if (typeof item !== "string") {
        return { ok: false, status: 400, errorCode: "invalid_local_flag_item" };
      }
      const cleanFlag = stripControlAndInvisibleChars(item);
      if (cleanFlag.length === 0 || cleanFlag.length > MAX_FLAG_ID_CHARS) {
        return { ok: false, status: 400, errorCode: "invalid_local_flag_length" };
      }
      localFlagIds.push(cleanFlag);
    }
  }

  if (record.language !== "en" && record.language !== "si" && record.language !== "ta") {
    return { ok: false, status: 400, errorCode: "invalid_language" };
  }

  return {
    ok: true,
    payload: {
      messageText: cleanMessage,
      localScore: record.localScore,
      localFlagIds,
      language: record.language as SupportedLanguage
    }
  };
}
