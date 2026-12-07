import { NextResponse, type NextRequest } from "next/server";
import type { AuthenticationResponseJSON } from "@simplewebauthn/server";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";
import {
  completePasskeyAuthentication,
  enforceAdminEndpointRateLimit,
} from "@/lib/admin/passkey-service";
import {
  buildAdminSessionCookieOptions,
  extractClientIp,
  resolveWebAuthnRpConfig,
  verifySameOriginMutation,
} from "@/lib/admin/request-security";
import {
  ADMIN_SESSION_COOKIE_NAME,
  sha256Hex,
} from "@/lib/admin/session-token";

export async function POST(req: NextRequest) {
  if (!verifySameOriginMutation(req)) {
    return NextResponse.json(
      { error: "درخواست نامعتبر است." },
      { status: 403, headers: { "Cache-Control": "no-store" } }
    );
  }

  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return NextResponse.json(
      { error: "پیکربندی سروری Supabase کامل نیست." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const ipHash = await sha256Hex(extractClientIp(req));
  const rate = await enforceAdminEndpointRateLimit(
    supabaseAdmin,
    `pk_auth_ver:${ipHash}`,
    60,
    20
  );
  if (!rate.allowed) {
    return NextResponse.json(
      { error: "تعداد تلاش‌های ورود بیش از حد مجاز است. کمی صبر کنید." },
      {
        status: 429,
        headers: {
          "Cache-Control": "no-store",
          "Retry-After": String(rate.retryAfterSeconds),
        },
      }
    );
  }

  let body: Record<string, unknown>;
  try {
    const parsed = await req.json();
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return NextResponse.json(
        { error: "بدنه درخواست نامعتبر است." },
        { status: 400, headers: { "Cache-Control": "no-store" } }
      );
    }
    body = parsed as Record<string, unknown>;
  } catch {
    return NextResponse.json(
      { error: "بدنه درخواست نامعتبر است." },
      { status: 400, headers: { "Cache-Control": "no-store" } }
    );
  }

  const rp = resolveWebAuthnRpConfig(req);
  const result = await completePasskeyAuthentication({
    supabaseAdmin,
    rp,
    challengeId: typeof body.challengeId === "string" ? body.challengeId : "",
    assertionResponse: body.assertionResponse as AuthenticationResponseJSON,
    userAgent: req.headers.get("user-agent") ?? "",
  });

  if (!result.ok) {
    return NextResponse.json(
      { error: result.error },
      { status: result.status, headers: { "Cache-Control": "no-store" } }
    );
  }

  const response = NextResponse.json(
    { ok: true },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );

  response.cookies.set(
    ADMIN_SESSION_COOKIE_NAME,
    result.session.cookieValue,
    buildAdminSessionCookieOptions(req, result.session.maxAgeSeconds)
  );

  return response;
}
