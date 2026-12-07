import { NextResponse, type NextRequest } from "next/server";
import type { AdminSessionVerificationResult } from "./auth-service";
import { buildAdminSessionCookieOptions } from "./request-security";
import { ADMIN_SESSION_COOKIE_NAME } from "./session-token";

export function adminUnauthorizedResponse(
  req: NextRequest,
  auth: Extract<AdminSessionVerificationResult, { ok: false }>
): NextResponse {
  const res = NextResponse.json(
    { error: auth.error },
    { status: auth.status, headers: { "Cache-Control": "no-store" } }
  );
  if (auth.clearCookie) {
    res.cookies.set(
      ADMIN_SESSION_COOKIE_NAME,
      "",
      buildAdminSessionCookieOptions(req, 0)
    );
  }
  return res;
}

export function attachRefreshedSessionCookieIfNeeded(
  req: NextRequest,
  res: NextResponse,
  auth: Extract<AdminSessionVerificationResult, { ok: true }>
): NextResponse {
  if (auth.refreshedCookie) {
    res.cookies.set(
      ADMIN_SESSION_COOKIE_NAME,
      auth.refreshedCookie.value,
      buildAdminSessionCookieOptions(req, auth.refreshedCookie.maxAgeSeconds)
    );
  }
  return res;
}
