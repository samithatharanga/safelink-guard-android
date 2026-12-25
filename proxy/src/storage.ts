export const PER_INSTALL_MONTHLY_LIMIT = 5;
export const IP_BURST_PER_MINUTE_LIMIT = 5;
export const IP_DAILY_LIMIT = 60;

export interface QuotaWindows {
  monthKey: string;
  dayKey: string;
  minuteKey: string;
  resetAt: string;
}

export function computeUtcQuotaWindows(now: Date = new Date()): QuotaWindows {
  const year = now.getUTCFullYear();
  const monthIndex = now.getUTCMonth(); // 0..11
  const monthStr = String(monthIndex + 1).padStart(2, "0");
  const dayStr = String(now.getUTCDate()).padStart(2, "0");
  const hourStr = String(now.getUTCHours()).padStart(2, "0");
  const minStr = String(now.getUTCMinutes()).padStart(2, "0");

  const nextMonthDate = new Date(Date.UTC(year, monthIndex + 1, 1, 0, 0, 0, 0));

  return {
    monthKey: `${year}-${monthStr}`,
    dayKey: `${year}-${monthStr}-${dayStr}`,
    minuteKey: `${year}-${monthStr}-${dayStr}T${hourStr}:${minStr}`,
    resetAt: nextMonthDate.toISOString().replace(".000Z", "Z")
  };
}

export interface QuotaConsumeInput {
  installHash: string;
  ipHash: string;
  windows: QuotaWindows;
  perInstallMonthlyLimit: number;
  ipPerMinuteLimit: number;
  ipDailyLimit: number;
  globalMonthlyCap: number;
}

export type QuotaDecision =
  | {
      allowed: true;
      remainingQuota: number;
      resetAt: string;
    }
  | {
      allowed: false;
      reason: "global_cap" | "ip_rate_limit" | "install_quota";
      statusCode: 503 | 429;
      remainingQuota: number;
      resetAt: string;
    };

export interface QuotaRefundInput {
  installHash: string;
  monthKey: string;
}

export interface QuotaLimiterStore {
  checkAndConsume(input: QuotaConsumeInput): Promise<QuotaDecision>;
  refundOnUpstreamFailure(input: QuotaRefundInput): Promise<void>;
}

/**
 * Atomic single-process in-memory quota & rate-limit store.
 * Suitable for unit tests and single-instance Node/Cloud Run testing.
 * For multi-region Cloudflare Workers, use QuotaCoordinatorDurableObject.
 */
export class InMemoryAtomicQuotaStore implements QuotaLimiterStore {
  private readonly counters = new Map<string, number>();

  async checkAndConsume(input: QuotaConsumeInput): Promise<QuotaDecision> {
    const globalKey = `global:${input.windows.monthKey}`;
    const installKey = `install:${input.windows.monthKey}:${input.installHash}`;
    const ipMinKey = `ipm:${input.windows.minuteKey}:${input.ipHash}`;
    const ipDayKey = `ipd:${input.windows.dayKey}:${input.ipHash}`;

    const globalCount = this.counters.get(globalKey) ?? 0;
    if (globalCount >= input.globalMonthlyCap) {
      return {
        allowed: false,
        reason: "global_cap",
        statusCode: 503,
        remainingQuota: Math.max(0, input.perInstallMonthlyLimit - (this.counters.get(installKey) ?? 0)),
        resetAt: input.windows.resetAt
      };
    }

    const ipMinCount = this.counters.get(ipMinKey) ?? 0;
    const ipDayCount = this.counters.get(ipDayKey) ?? 0;
    if (ipMinCount >= input.ipPerMinuteLimit || ipDayCount >= input.ipDailyLimit) {
      return {
        allowed: false,
        reason: "ip_rate_limit",
        statusCode: 429,
        remainingQuota: Math.max(0, input.perInstallMonthlyLimit - (this.counters.get(installKey) ?? 0)),
        resetAt: input.windows.resetAt
      };
    }

    const installCount = this.counters.get(installKey) ?? 0;
    if (installCount >= input.perInstallMonthlyLimit) {
      return {
        allowed: false,
        reason: "install_quota",
        statusCode: 429,
        remainingQuota: 0,
        resetAt: input.windows.resetAt
      };
    }

    // Commit all increments atomically
    this.counters.set(globalKey, globalCount + 1);
    this.counters.set(installKey, installCount + 1);
    this.counters.set(ipMinKey, ipMinCount + 1);
    this.counters.set(ipDayKey, ipDayCount + 1);

    if (this.counters.size > 10_000) {
      this.pruneStaleKeys(input.windows.monthKey, input.windows.dayKey, input.windows.minuteKey);
    }

    const remaining = Math.max(0, input.perInstallMonthlyLimit - (installCount + 1));
    return {
      allowed: true,
      remainingQuota: remaining,
      resetAt: input.windows.resetAt
    };
  }

  async refundOnUpstreamFailure(input: QuotaRefundInput): Promise<void> {
    const globalKey = `global:${input.monthKey}`;
    const installKey = `install:${input.monthKey}:${input.installHash}`;

    const g = this.counters.get(globalKey) ?? 0;
    if (g > 0) this.counters.set(globalKey, g - 1);

    const i = this.counters.get(installKey) ?? 0;
    if (i > 0) this.counters.set(installKey, i - 1);
  }

  private pruneStaleKeys(currentMonth: string, currentDay: string, currentMinute: string): void {
    for (const key of this.counters.keys()) {
      if (key.startsWith("ipm:") && !key.startsWith(`ipm:${currentMinute}:`)) {
        this.counters.delete(key);
      } else if (key.startsWith("ipd:") && !key.startsWith(`ipd:${currentDay}:`)) {
        this.counters.delete(key);
      } else if (
        (key.startsWith("install:") || key.startsWith("global:")) &&
        !key.includes(`:${currentMonth}`)
      ) {
        this.counters.delete(key);
      }
    }
  }
}
