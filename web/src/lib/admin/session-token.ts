const encoder = new TextEncoder();
const decoder = new TextDecoder();

export const ADMIN_SESSION_COOKIE_NAME = "tak1_admin_session";
export const ADMIN_SESSION_TTL_SECONDS = 60 * 60 * 24 * 30; // 30 days
export const ADMIN_SESSION_SLIDING_THRESHOLD_SECONDS = 60 * 60 * 24 * 15; // 15 days

export interface AdminSessionCookieClaims {
  sid: string;
  uid: string;
  iat: number;
  exp: number;
}

const UUID_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function isValidUuid(value: unknown): value is string {
  return typeof value === "string" && UUID_REGEX.test(value.trim());
}

export function getAdminSessionSecret(): string {
  const configured = (process.env.ADMIN_SESSION_SECRET ?? "").trim();
  if (configured.length >= 16) {
    return configured;
  }

  const g = globalThis as typeof globalThis & {
    __tak1AdminSessionSecret?: string;
  };
  if (!g.__tak1AdminSessionSecret) {
    const bytes = new Uint8Array(32);
    crypto.getRandomValues(bytes);
    g.__tak1AdminSessionSecret = Array.from(bytes)
      .map((b) => b.toString(16).padStart(2, "0"))
      .join("");
  }
  return g.__tak1AdminSessionSecret;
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

export function timingSafeEqualStrings(a: string, b: string): boolean {
  const aBytes = encoder.encode(a);
  const bBytes = encoder.encode(b);
  if (aBytes.length !== bBytes.length) return false;
  let diff = 0;
  for (let i = 0; i < aBytes.length; i++) {
    diff |= aBytes[i] ^ bBytes[i];
  }
  return diff === 0;
}

export async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(value));
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export async function signAdminSessionCookieValue(
  claims: AdminSessionCookieClaims,
  secret = getAdminSessionSecret()
): Promise<string> {
  const headerB64 = toBase64Url(
    encoder.encode(JSON.stringify({ alg: "HS256", typ: "JWT" }))
  );
  const payloadB64 = toBase64Url(encoder.encode(JSON.stringify(claims)));
  const signingInput = `${headerB64}.${payloadB64}`;

  const key = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "HMAC",
    key,
    encoder.encode(signingInput)
  );
  return `${signingInput}.${toBase64Url(new Uint8Array(signature))}`;
}

export async function verifyAdminSessionCookieValue(
  token: string | undefined | null,
  secret = getAdminSessionSecret(),
  nowEpochSeconds = Math.floor(Date.now() / 1000)
): Promise<AdminSessionCookieClaims | null> {
  if (!token || !secret || token.length > 4096) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [headerB64, payloadB64, sigB64] = parts;
  if (!headerB64 || !payloadB64 || !sigB64) return null;

  try {
    const header = JSON.parse(decoder.decode(fromBase64Url(headerB64))) as {
      alg?: unknown;
      typ?: unknown;
    };
    if (!header || header.alg !== "HS256") return null;
    if (
      header.typ !== undefined &&
      (typeof header.typ !== "string" || header.typ.toUpperCase() !== "JWT")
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
    const sigBytes = fromBase64Url(sigB64);
    const valid = await crypto.subtle.verify(
      "HMAC",
      key,
      sigBytes,
      encoder.encode(`${headerB64}.${payloadB64}`)
    );
    if (!valid) return null;

    const payload = JSON.parse(
      decoder.decode(fromBase64Url(payloadB64))
    ) as Record<string, unknown>;
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
      return null;
    }

    if (!isValidUuid(payload.sid) || !isValidUuid(payload.uid)) {
      return null;
    }
    if (
      typeof payload.exp !== "number" ||
      !Number.isFinite(payload.exp) ||
      payload.exp <= nowEpochSeconds
    ) {
      return null;
    }
    if (
      typeof payload.iat !== "number" ||
      !Number.isFinite(payload.iat) ||
      payload.iat > nowEpochSeconds + 60
    ) {
      return null;
    }

    return {
      sid: payload.sid.trim(),
      uid: payload.uid.trim(),
      iat: payload.iat,
      exp: payload.exp,
    };
  } catch {
    return null;
  }
}
