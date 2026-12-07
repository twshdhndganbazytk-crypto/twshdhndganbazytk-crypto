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

const UUID_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function isValidUuid(value: unknown): value is string {
  return typeof value === "string" && UUID_REGEX.test(value.trim());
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
}): {
  ok: true;
  fullName: string;
  contactPhone: string;
  shortProblem: string;
} | { ok: false; error: string } {
  const fullName =
    typeof payload.fullName === "string" ? payload.fullName.trim() : "";
  if (fullName.length < 2 || fullName.length > 80) {
    return { ok: false, error: "نام و نام خانوادگی باید بین ۲ تا ۸۰ کاراکتر باشد." };
  }

  const rawPhone =
    typeof payload.contactPhone === "string"
      ? normalizeDigits(payload.contactPhone).trim()
      : "";
  const cleanPhone = rawPhone
    .replace(/[\s\-()]/g, "")
    .replace(/^0098/, "+98");
  const phonePattern = /^(09\d{9}|\+989\d{9}|989\d{9}|0[1-8]\d{9}|\+[1-9]\d{8,14})$/;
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
    return { ok: false, error: "شرح کوتاه مشکل باید بین ۵ تا ۲۴۰ کاراکتر باشد." };
  }

  return { ok: true, fullName, contactPhone: cleanPhone, shortProblem };
}

export function validateMessageText(text: unknown): {
  ok: true;
  text: string;
} | { ok: false; error: string } {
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
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function fromBase64Url(input: string): Uint8Array {
  const padded =
    input.replace(/-/g, "+").replace(/_/g, "/") +
    "=".repeat((4 - (input.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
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
  const sig = await crypto.subtle.sign("HMAC", key, encoder.encode(signingInput));
  return `${signingInput}.${toBase64Url(new Uint8Array(sig))}`;
}

export async function verifyHs256Jwt<T extends { exp?: number }>(
  token: string,
  secret: string,
  nowEpochSeconds = Math.floor(Date.now() / 1000)
): Promise<T | null> {
  if (!token || !secret) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [headerB64, payloadB64, sigB64] = parts;
  try {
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
    const payload = JSON.parse(decoder.decode(fromBase64Url(payloadB64))) as T;
    if (typeof payload.exp === "number" && payload.exp <= nowEpochSeconds) {
      return null;
    }
    return payload;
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
  };
}

export function buildCorsHeaders(originHeader: string | null, allowedOriginEnv?: string): HeadersInit {
  const allowList = (allowedOriginEnv ?? "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  const resolvedOrigin =
    allowList.length === 0
      ? "*"
      : originHeader && allowList.includes(originHeader)
      ? originHeader
      : allowList[0];

  return {
    "Access-Control-Allow-Origin": resolvedOrigin,
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
    "Cache-Control": "no-store",
  };
}

export function jsonResponse(
  body: unknown,
  status: number,
  corsHeaders: HeadersInit
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json; charset=utf-8",
    },
  });
}
