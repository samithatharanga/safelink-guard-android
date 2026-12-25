const URL_TOKEN_REGEX = /\bhttps?:\/\/[^\s<>"']+/gi;

// 13-19 digit card/account numbers (with optional spaces or hyphens)
const CARD_DIGITS_REGEX = /(?<!\d)(?:\d[\s-]?){13,19}(?!\d)/g;

// Clearly marked 4-8 digit numeric OTP/PIN/code patterns (prefix or suffix context, Unicode-safe boundaries)
const OTP_PREFIX_REGEX =
  /((?:^|[^\p{L}\p{N}])(?:otp|pin|passcode|password|code|cvv|verification|verify|secret|රහස්‍ය|පින්|මුරපද|ரகசிய|பின்|கடவுச்சொல்)(?![\p{L}\p{N}])\D{0,18})(\b\d{4,8}\b)/giu;
const OTP_SUFFIX_REGEX =
  /(\b\d{4,8}\b)(\D{0,18}(?<![\p{L}\p{N}])(?:otp|pin|passcode|code|eka|anuppunga)(?![\p{L}\p{N}]))/giu;

/**
 * Masks likely 13-19 digit card numbers and clearly marked numeric OTP/PIN codes
 * before sending untrusted text to the upstream AI provider, while preserving URLs intact.
 */
export function redactPiiForAi(text: string): string {
  if (!text) return text;

  const protectedUrls: Array<{ placeholder: string; url: string }> = [];
  let idx = 0;

  let working = text.replace(URL_TOKEN_REGEX, (matchedUrl) => {
    const placeholder = `__SAFELINK_URL_${idx++}__`;
    protectedUrls.push({ placeholder, url: matchedUrl });
    return placeholder;
  });

  working = working.replace(CARD_DIGITS_REGEX, (match) => {
    const digitCount = match.replace(/\D/g, "").length;
    return digitCount >= 13 && digitCount <= 19 ? "[REDACTED_CARD]" : match;
  });

  working = working.replace(OTP_PREFIX_REGEX, (_full, prefix: string) => {
    return `${prefix}[REDACTED_OTP]`;
  });

  working = working.replace(OTP_SUFFIX_REGEX, (_full, _digits: string, suffix: string) => {
    return `[REDACTED_OTP]${suffix}`;
  });

  for (const entry of protectedUrls) {
    working = working.replace(entry.placeholder, entry.url);
  }

  return working;
}
