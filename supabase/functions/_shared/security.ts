import type { DbError, DbRow, SupportDbClient } from "./db.ts";

const encoder = new TextEncoder();
const decoder = new TextDecoder();

export const ALLOWED_STATUSES = [
  "new",
  "in_progress",
  "waiting_for_customer",
  "answered",
  "closed",
] as const;

export type SupportConversationStatus = (typeof ALLOWED_STATUSES)[number];

export interface SupportSessionClaims {
  customerId: string;
  scope: "support_customer";
  iat: number;
  exp: number;
}

export interface CorsPolicyResult {
  allowed: boolean;
  resolvedOrigin: string | null;
  headers: Record<string, string>;
}

export type RateLimitOutcome =
  | {
      ok: true;
      allowed: boolean;
      count: number;
      retryAfterSeconds: number;
    }
  | {
      ok: false;
      error: string;
    };

const UUID_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function isValidUuid(value: unknown): value is string {
  return typeof value === "string" && UUID_REGEX.test(value.trim());
}

export function isPgUniqueViolation(error: DbError | null | undefined): boolean {
  return error?.code === "23505";
}

export function normalizeDigits(input: string): string {
  let out = "";
  for (const ch of input) {
    const code = ch.charCodeAt(0);
    if (code >= 0x06f0 && code <= 0x06f9) {
      out += String.fromCharCode(48 + (code - 0x06f0));
    } else if (code >= 0x0660 && code <= 0x0669) {
      out += String.fromCharCode(48 + (code - 0x0660));
    } else {
      out += ch;
    }
  }
  return out;
}

export function validateStartFormPayload(payload: {
  fullName?: unknown;
  contactPhone?: unknown;
  shortProblem?: unknown;
}):
  | {
      ok: true;
      fullName: string;
      contactPhone: string;
      shortProblem: string;
    }
  | { ok: false; error: string } {
  const fullName =
    typeof payload.fullName === "string" ? payload.fullName.trim() : "";
  if (fullName.length < 2 || fullName.length > 80) {
    return {
      ok: false,
      error: "نام و نام خانوادگی باید بین ۲ تا ۸۰ کاراکتر باشد.",
    };
  }

  const rawPhone =
    typeof payload.contactPhone === "string"
      ? normalizeDigits(payload.contactPhone).trim()
      : "";
  const cleanPhone = rawPhone
    .replace(/[\s\-()]/g, "")
    .replace(/^0098/, "+98");
  const phonePattern =
    /^(09\d{9}|\+989\d{9}|989\d{9}|0[1-8]\d{9}|\+[1-9]\d{8,14})$/;
  if (!phonePattern.test(cleanPhone)) {
    return { ok: false, error: "شماره تماس واردشده معتبر نیست." };
  }
  const uniqueDigits = new Set(cleanPhone.replace(/^\+/, "").split(""));
  if (uniqueDigits.size <= 1) {
    return { ok: false, error: "شماره تماس واردشده معتبر به نظر نمی‌رسد." };
  }

  const shortProblem =
    typeof payload.shortProblem === "string" ? payload.shortProblem.trim() : "";
  if (shortProblem.length < 5 || shortProblem.length > 240) {
    return {
      ok: false,
      error: "شرح کوتاه مشکل باید بین ۵ تا ۲۴۰ کاراکتر باشد.",
    };
  }

  return { ok: true, fullName, contactPhone: cleanPhone, shortProblem };
}

export function validateMessageText(text: unknown):
  | {
      ok: true;
      text: string;
    }
  | { ok: false; error: string } {
  const clean = typeof text === "string" ? text.trim() : "";
  if (clean.length < 1 || clean.length > 1000) {
    return { ok: false, error: "طول پیام باید بین ۱ تا ۱۰۰۰ کاراکتر باشد." };
  }
  return { ok: true, text: clean };
}

function toBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary)
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

function fromBase64Url(input: string): Uint8Array<ArrayBuffer> {
  if (!/^[A-Za-z0-9\-_]+$/.test(input)) {
    throw new Error("Invalid base64url segment");
  }
  const padded =
    input.replace(/-/g, "+").replace(/_/g, "/") +
    "=".repeat((4 - (input.length % 4)) % 4);
  const binary = atob(padded);
  const buffer = new ArrayBuffer(binary.length);
  const bytes = new Uint8Array(buffer);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

export function timingSafeEqualBytes(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

export function timingSafeEqualStrings(a: string, b: string): boolean {
  return timingSafeEqualBytes(encoder.encode(a), encoder.encode(b));
}

export async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(value));
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export async function signHs256Jwt(
  payload: Record<string, unknown>,
  secret: string
): Promise<string> {
  const headerJson = JSON.stringify({ alg: "HS256", typ: "JWT" });
  const payloadJson = JSON.stringify(payload);
  const headerB64 = toBase64Url(encoder.encode(headerJson));
  const payloadB64 = toBase64Url(encoder.encode(payloadJson));
  const signingInput = `${headerB64}.${payloadB64}`;

  const key = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign(
    "HMAC",
    key,
    encoder.encode(signingInput)
  );
  return `${signingInput}.${toBase64Url(new Uint8Array(sig))}`;
}

export async function verifyHs256Jwt<
  T extends object = Record<string, unknown>
>(
  token: string,
  secret: string,
  nowEpochSeconds = Math.floor(Date.now() / 1000)
): Promise<(T & { exp: number; iat?: number; nbf?: number }) | null> {
  if (!token || !secret || token.length > 4096) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [headerB64, payloadB64, sigB64] = parts;
  if (!headerB64 || !payloadB64 || !sigB64) return null;

  try {
    const headerRaw = JSON.parse(decoder.decode(fromBase64Url(headerB64))) as {
      alg?: unknown;
      typ?: unknown;
    };
    if (!headerRaw || typeof headerRaw !== "object") return null;
    if (headerRaw.alg !== "HS256") return null;
    if (
      headerRaw.typ !== undefined &&
      (typeof headerRaw.typ !== "string" ||
        headerRaw.typ.toUpperCase() !== "JWT")
    ) {
      return null;
    }

    const key = await crypto.subtle.importKey(
      "raw",
      encoder.encode(secret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["verify"]
    );
    const signingInput = encoder.encode(`${headerB64}.${payloadB64}`);
    const sigBytes = fromBase64Url(sigB64);
    const ok = await crypto.subtle.verify("HMAC", key, sigBytes, signingInput);
    if (!ok) return null;

    const payload = JSON.parse(decoder.decode(fromBase64Url(payloadB64))) as
      | (T & { exp?: unknown; iat?: unknown; nbf?: unknown })
      | null;
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
      return null;
    }

    // Require explicit finite expiration timestamp
    if (typeof payload.exp !== "number" || !Number.isFinite(payload.exp)) {
      return null;
    }
    if (payload.exp <= nowEpochSeconds) {
      return null;
    }

    if (payload.iat !== undefined) {
      if (
        typeof payload.iat !== "number" ||
        !Number.isFinite(payload.iat) ||
        payload.iat > nowEpochSeconds + 60
      ) {
        return null;
      }
    }

    if (payload.nbf !== undefined) {
      if (
        typeof payload.nbf !== "number" ||
        !Number.isFinite(payload.nbf) ||
        payload.nbf > nowEpochSeconds + 60
      ) {
        return null;
      }
    }

    return payload as T & { exp: number; iat?: number; nbf?: number };
  } catch {
    return null;
  }
}

export async function issueSupportTokens(params: {
  customerId: string;
  sessionSecret: string;
  supabaseJwtSecret?: string;
  ttlSeconds?: number;
  nowEpochSeconds?: number;
}): Promise<{
  sessionToken: string;
  realtimeJwt: string | null;
  expiresAt: number;
  expiresInSeconds: number;
}> {
  const now = params.nowEpochSeconds ?? Math.floor(Date.now() / 1000);
  const ttl = params.ttlSeconds ?? 7200; // 2 hours
  const exp = now + ttl;

  const sessionToken = await signHs256Jwt(
    {
      customerId: params.customerId,
      scope: "support_customer",
      iat: now,
      exp,
    },
    params.sessionSecret
  );

  const realtimeJwt = params.supabaseJwtSecret
    ? await signHs256Jwt(
        {
          aud: "authenticated",
          role: "authenticated",
          sub: params.customerId,
          tak1_scope: "support_customer",
          iat: now,
          exp,
        },
        params.supabaseJwtSecret
      )
    : null;

  return {
    sessionToken,
    realtimeJwt,
    expiresAt: exp * 1000,
    expiresInSeconds: ttl,
  };
}

export function parseAllowedOrigins(allowedOriginEnv?: string): string[] {
  const normalized: string[] = [];
  for (const raw of (allowedOriginEnv ?? "").split(",")) {
    const trimmed = raw.trim();
    if (!trimmed || trimmed === "*") continue;
    try {
      const parsed = new URL(trimmed);
      if (parsed.protocol === "https:" || parsed.protocol === "http:") {
        if (!normalized.includes(parsed.origin)) {
          normalized.push(parsed.origin);
        }
      }
    } catch {
      // Ignore malformed origin entries
    }
  }
  return normalized;
}

export function resolveCorsPolicy(
  originHeader: string | null,
  allowedOriginEnv?: string
): CorsPolicyResult {
  const baseHeaders: Record<string, string> = {
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers":
      "authorization, x-client-info, apikey, content-type",
    "Cache-Control": "no-store",
    Vary: "Origin",
  };

  const trimmedOrigin = originHeader?.trim() ?? "";
  if (!trimmedOrigin) {
    // Native mobile clients (Android OkHttp) or server-to-server calls have no Origin header.
    return {
      allowed: true,
      resolvedOrigin: null,
      headers: baseHeaders,
    };
  }

  let normalizedRequestOrigin: string;
  try {
    const parsed = new URL(trimmedOrigin);
    if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
      return { allowed: false, resolvedOrigin: null, headers: baseHeaders };
    }
    normalizedRequestOrigin = parsed.origin;
  } catch {
    return { allowed: false, resolvedOrigin: null, headers: baseHeaders };
  }

  const allowList = parseAllowedOrigins(allowedOriginEnv);
  if (!allowList.includes(normalizedRequestOrigin)) {
    return {
      allowed: false,
      resolvedOrigin: null,
      headers: baseHeaders,
    };
  }

  return {
    allowed: true,
    resolvedOrigin: normalizedRequestOrigin,
    headers: {
      ...baseHeaders,
      "Access-Control-Allow-Origin": normalizedRequestOrigin,
    },
  };
}

export function buildCorsHeaders(
  originHeader: string | null,
  allowedOriginEnv?: string
): Record<string, string> {
  return resolveCorsPolicy(originHeader, allowedOriginEnv).headers;
}

export function jsonResponse(
  body: unknown,
  status: number,
  corsHeaders: Record<string, string>,
  extraHeaders?: Record<string, string>
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...corsHeaders,
      ...(extraHeaders ?? {}),
      "Content-Type": "application/json; charset=utf-8",
    },
  });
}

function isMissingRateLimitRpcError(error: DbError | null): boolean {
  if (!error) return false;
  if (error.code === "PGRST202" || error.code === "42883") return true;
  const msg = error.message.toLowerCase();
  return (
    msg.includes("consume_support_rate_limit") &&
    (msg.includes("not found") || msg.includes("does not exist"))
  );
}

/**
 * Concurrency-safe rate limiter:
 * 1) Uses atomic PostgreSQL `consume_support_rate_limit` RPC (SELECT ... FOR UPDATE).
 * 2) If migration 0002 is not yet deployed (PGRST202/42883), falls back to
 *    optimistic Compare-And-Swap retries on `support_rate_limits`.
 * Never ignores DB errors silently.
 */
export async function consumeRateLimit(
  db: SupportDbClient,
  bucketKey: string,
  windowSeconds: number,
  maxRequests: number,
  nowMs = Date.now()
): Promise<RateLimitOutcome> {
  const { data: rpcData, error: rpcError } = await db.rpc(
    "consume_support_rate_limit",
    {
      p_bucket_key: bucketKey,
      p_window_seconds: windowSeconds,
      p_max_requests: maxRequests,
    }
  );

  if (!rpcError && rpcData != null) {
    const row = (Array.isArray(rpcData) ? rpcData[0] : rpcData) as
      | DbRow
      | undefined;
    if (row && typeof row.allowed === "boolean") {
      return {
        ok: true,
        allowed: row.allowed,
        count: Number(row.current_count ?? 0),
        retryAfterSeconds: Number(row.retry_after_seconds ?? 0),
      };
    }
  }

  if (rpcError && !isMissingRateLimitRpcError(rpcError)) {
    return {
      ok: false,
      error: "خطا در بررسی محدودیت نرخ درخواست.",
    };
  }

  // Optimistic CAS fallback if RPC migration has not been applied yet
  const windowMs = Math.max(windowSeconds, 1) * 1000;
  const safeMax = Math.max(maxRequests, 1);

  for (let attempt = 0; attempt < 5; attempt++) {
    const nowIso = new Date(nowMs).toISOString();
    const { data: current, error: selectErr } = await db
      .from("support_rate_limits")
      .select("bucket_key, window_start, request_count")
      .eq("bucket_key", bucketKey)
      .maybeSingle();

    if (selectErr) {
      return { ok: false, error: "خطا در خواندن وضعیت محدودیت درخواست." };
    }

    if (!current) {
      const { error: insertErr } = await db
        .from("support_rate_limits")
        .insert({
          bucket_key: bucketKey,
          window_start: nowIso,
          request_count: 1,
        });
      if (!insertErr) {
        return { ok: true, allowed: true, count: 1, retryAfterSeconds: 0 };
      }
      if (isPgUniqueViolation(insertErr)) {
        continue; // Concurrent insert won; retry CAS loop
      }
      return { ok: false, error: "خطا در ثبت محدودیت درخواست." };
    }

    const prevWindowStart = String(current.window_start ?? "");
    const prevCount = Number(current.request_count ?? 0);
    const windowStartMs = Date.parse(prevWindowStart);

    if (Number.isNaN(windowStartMs) || nowMs - windowStartMs >= windowMs) {
      const { data: resetRows, error: resetErr } = await db
        .from("support_rate_limits")
        .update({ window_start: nowIso, request_count: 1 })
        .eq("bucket_key", bucketKey)
        .eq("window_start", prevWindowStart)
        .eq("request_count", prevCount)
        .select("request_count");

      if (resetErr) {
        return { ok: false, error: "خطا در بازنشانی محدودیت درخواست." };
      }
      if (Array.isArray(resetRows) && resetRows.length > 0) {
        return { ok: true, allowed: true, count: 1, retryAfterSeconds: 0 };
      }
      continue;
    }

    if (prevCount >= safeMax) {
      const remainingSec = Math.max(
        1,
        Math.ceil((windowStartMs + windowMs - nowMs) / 1000)
      );
      return {
        ok: true,
        allowed: false,
        count: prevCount,
        retryAfterSeconds: remainingSec,
      };
    }

    const { data: updatedRows, error: updateErr } = await db
      .from("support_rate_limits")
      .update({ request_count: prevCount + 1 })
      .eq("bucket_key", bucketKey)
      .eq("window_start", prevWindowStart)
      .eq("request_count", prevCount)
      .select("request_count");

    if (updateErr) {
      return { ok: false, error: "خطا در به‌روزرسانی محدودیت درخواست." };
    }
    if (Array.isArray(updatedRows) && updatedRows.length > 0) {
      return {
        ok: true,
        allowed: true,
        count: prevCount + 1,
        retryAfterSeconds: 0,
      };
    }
  }

  return {
    ok: false,
    error: "ترافیک هم‌زمان بالا است؛ لطفاً لحظاتی دیگر دوباره تلاش کنید.",
  };
}
