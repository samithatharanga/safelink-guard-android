import type {
  QuotaConsumeInput,
  QuotaDecision,
  QuotaLimiterStore,
  QuotaRefundInput
} from "./storage.ts";

export interface DurableStorageLike {
  get<T = unknown>(key: string): Promise<T | undefined>;
  put<T = unknown>(key: string, value: T, options?: { expirationTtl?: number }): Promise<void>;
  transaction<T>(closure: (txn: DurableStorageTxnLike) => Promise<T>): Promise<T>;
}

export interface DurableStorageTxnLike {
  get<T = unknown>(key: string): Promise<T | undefined>;
  put<T = unknown>(key: string, value: T): Promise<void>;
}

export interface DurableObjectStateLike {
  storage: DurableStorageLike;
}

export interface DurableObjectStubLike {
  fetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response>;
}

export interface DurableObjectNamespaceLike {
  idFromName(name: string): unknown;
  get(id: unknown): DurableObjectStubLike;
}

/**
 * Cloudflare Workers Durable Object guaranteeing single-writer linearizable
 * atomic quota & rate-limit increments (avoiding KV eventual-consistency races).
 */
export class QuotaCoordinatorDurableObject {
  private readonly state: DurableObjectStateLike;

  constructor(state: DurableObjectStateLike) {
    this.state = state;
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    if (request.method !== "POST") {
      return new Response("Method Not Allowed", { status: 405 });
    }

    if (url.pathname === "/consume") {
      const input = (await request.json()) as QuotaConsumeInput;
      const decision = await this.handleConsume(input);
      return Response.json(decision);
    }

    if (url.pathname === "/refund") {
      const input = (await request.json()) as QuotaRefundInput;
      await this.handleRefund(input);
      return Response.json({ ok: true });
    }

    return new Response("Not Found", { status: 404 });
  }

  private async handleConsume(input: QuotaConsumeInput): Promise<QuotaDecision> {
    const globalKey = `global:${input.windows.monthKey}`;
    const installKey = `install:${input.windows.monthKey}:${input.installHash}`;
    const ipMinKey = `ipm:${input.windows.minuteKey}:${input.ipHash}`;
    const ipDayKey = `ipd:${input.windows.dayKey}:${input.ipHash}`;

    return this.state.storage.transaction(async (txn) => {
      const globalCount = (await txn.get<number>(globalKey)) ?? 0;
      const installCount = (await txn.get<number>(installKey)) ?? 0;

      if (globalCount >= input.globalMonthlyCap) {
        return {
          allowed: false,
          reason: "global_cap",
          statusCode: 503,
          remainingQuota: Math.max(0, input.perInstallMonthlyLimit - installCount),
          resetAt: input.windows.resetAt
        };
      }

      const ipMinCount = (await txn.get<number>(ipMinKey)) ?? 0;
      const ipDayCount = (await txn.get<number>(ipDayKey)) ?? 0;
      if (ipMinCount >= input.ipPerMinuteLimit || ipDayCount >= input.ipDailyLimit) {
        return {
          allowed: false,
          reason: "ip_rate_limit",
          statusCode: 429,
          remainingQuota: Math.max(0, input.perInstallMonthlyLimit - installCount),
          resetAt: input.windows.resetAt
        };
      }

      if (installCount >= input.perInstallMonthlyLimit) {
        return {
          allowed: false,
          reason: "install_quota",
          statusCode: 429,
          remainingQuota: 0,
          resetAt: input.windows.resetAt
        };
      }

      await txn.put(globalKey, globalCount + 1);
      await txn.put(installKey, installCount + 1);
      await txn.put(ipMinKey, ipMinCount + 1);
      await txn.put(ipDayKey, ipDayCount + 1);

      return {
        allowed: true,
        remainingQuota: Math.max(0, input.perInstallMonthlyLimit - (installCount + 1)),
        resetAt: input.windows.resetAt
      };
    });
  }

  private async handleRefund(input: QuotaRefundInput): Promise<void> {
    const globalKey = `global:${input.monthKey}`;
    const installKey = `install:${input.monthKey}:${input.installHash}`;

    await this.state.storage.transaction(async (txn) => {
      const globalCount = (await txn.get<number>(globalKey)) ?? 0;
      if (globalCount > 0) {
        await txn.put(globalKey, globalCount - 1);
      }
      const installCount = (await txn.get<number>(installKey)) ?? 0;
      if (installCount > 0) {
        await txn.put(installKey, installCount - 1);
      }
    });
  }
}

/**
 * QuotaLimiterStore adapter backed by Cloudflare QuotaCoordinatorDurableObject.
 * Shards IP rate limiting via the monthly global coordinator or per-month DO instance
 * so globalMonthlyCap and per-install monthly quota remain strictly atomic.
 */
export class DurableObjectQuotaStore implements QuotaLimiterStore {
  private readonly namespace: DurableObjectNamespaceLike;

  constructor(namespace: DurableObjectNamespaceLike) {
    this.namespace = namespace;
  }

  async checkAndConsume(input: QuotaConsumeInput): Promise<QuotaDecision> {
    const id = this.namespace.idFromName(`quota-${input.windows.monthKey}`);
    const stub = this.namespace.get(id);
    const res = await stub.fetch("https://quota-do.internal/consume", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(input)
    });
    if (!res.ok) {
      throw new Error(`Durable Object quota consume failed: ${res.status}`);
    }
    return (await res.json()) as QuotaDecision;
  }

  async refundOnUpstreamFailure(input: QuotaRefundInput): Promise<void> {
    const id = this.namespace.idFromName(`quota-${input.monthKey}`);
    const stub = this.namespace.get(id);
    await stub.fetch("https://quota-do.internal/refund", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(input)
    });
  }
}
