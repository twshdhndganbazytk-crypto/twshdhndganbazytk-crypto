import type { NextRequest } from "next/server";

export interface WebAuthnRpConfig {
  rpID: string;
  rpName: string;
  expectedOrigin: string;
}

export function isSecureRequest(req: NextRequest): boolean {
  const forwardedProto = req.headers
    .get("x-forwarded-proto")
    ?.split(",")[0]
    ?.trim()
    .toLowerCase();
  if (forwardedProto === "https") return true;
  if (req.nextUrl.protocol === "https:") return true;

  const host = (
    req.headers.get("x-forwarded-host") ??
    req.headers.get("host") ??
    ""
  )
    .split(",")[0]
    .trim()
    .toLowerCase();
  const isLocalHost =
    host.startsWith("localhost") ||
    host.startsWith("127.0.0.1") ||
    host.startsWith("[::1]");

  return process.env.NODE_ENV === "production" && !isLocalHost;
}

export function buildAdminSessionCookieOptions(
  req: NextRequest,
  maxAgeSeconds: number
) {
  return {
    httpOnly: true,
    secure: isSecureRequest(req),
    sameSite: "lax" as const,
    path: "/",
    maxAge: maxAgeSeconds,
  };
}

export function resolveWebAuthnRpConfig(req: NextRequest): WebAuthnRpConfig {
  const configuredOrigin = (process.env.WEBAUTHN_ORIGIN ?? "").trim();
  const configuredRpId = (process.env.WEBAUTHN_RP_ID ?? "").trim();

  if (configuredOrigin) {
    const parsed = new URL(configuredOrigin);
    return {
      rpID: configuredRpId || parsed.hostname,
      rpName: "مرکز پشتیبانی همراه تک۱",
      expectedOrigin: parsed.origin,
    };
  }

  const hostHeader = (
    req.headers.get("x-forwarded-host") ??
    req.headers.get("host") ??
    req.nextUrl.host
  )
    .split(",")[0]
    .trim();

  const forwardedProto = req.headers
    .get("x-forwarded-proto")
    ?.split(",")[0]
    ?.trim();
  const protocol =
    forwardedProto === "https" || forwardedProto === "http"
      ? forwardedProto
      : req.nextUrl.protocol.replace(":", "") || "https";

  const hostname = hostHeader.replace(/:\d+$/, "");
  return {
    rpID: configuredRpId || hostname,
    rpName: "مرکز پشتیبانی همراه تک۱",
    expectedOrigin: `${protocol}://${hostHeader}`,
  };
}

export function verifySameOriginMutation(req: NextRequest): boolean {
  const originHeader = req.headers.get("origin")?.trim() ?? "";
  const rp = resolveWebAuthnRpConfig(req);

  if (originHeader) {
    try {
      const parsedOrigin = new URL(originHeader);
      return parsedOrigin.origin === rp.expectedOrigin;
    } catch {
      return false;
    }
  }

  // Fallback for same-origin requests without Origin header: require custom header or matching Referer
  const refererHeader = req.headers.get("referer")?.trim() ?? "";
  if (refererHeader) {
    try {
      return new URL(refererHeader).origin === rp.expectedOrigin;
    } catch {
      return false;
    }
  }

  return req.headers.get("x-requested-with") === "XMLHttpRequest";
}

export function extractClientIp(req: NextRequest): string {
  return (
    req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ||
    req.headers.get("x-real-ip")?.trim() ||
    "unknown"
  );
}
