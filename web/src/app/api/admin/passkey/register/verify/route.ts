import { NextResponse, type NextRequest } from "next/server";
import type { RegistrationResponseJSON } from "@simplewebauthn/server";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";
import {
  authorizePasskeyRegistration,
  completePasskeyRegistration,
  enforceAdminEndpointRateLimit,
  sanitizePasskeyLabel,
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
    `pk_reg_ver:${ipHash}`,
    60,
    15
  );
  if (!rate.allowed) {
    return NextResponse.json(
      { error: "تعداد درخواست‌ها بیش از حد مجاز است. کمی صبر کنید." },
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

  const authzResult = await authorizePasskeyRegistration({
    supabaseAdmin,
    sessionCookieValue: req.cookies.get(ADMIN_SESSION_COOKIE_NAME)?.value,
    setupCode: body.setupCode,
  });

  if (!authzResult.ok) {
    return NextResponse.json(
      { error: authzResult.error },
      { status: authzResult.status, headers: { "Cache-Control": "no-store" } }
    );
  }

  const rp = resolveWebAuthnRpConfig(req);
  const result = await completePasskeyRegistration({
    supabaseAdmin,
    rp,
    authz: authzResult.authz,
    challengeId: typeof body.challengeId === "string" ? body.challengeId : "",
    attestationResponse: body.attestationResponse as RegistrationResponseJSON,
    deviceLabel: sanitizePasskeyLabel(body.deviceLabel),
    userAgent: req.headers.get("user-agent") ?? "",
  });

  if (!result.ok) {
    return NextResponse.json(
      { error: result.error },
      { status: result.status, headers: { "Cache-Control": "no-store" } }
    );
  }

  const response = NextResponse.json(
    {
      ok: true,
      passkeyId: result.passkeyId,
      label: result.label,
    },
    { status: 201, headers: { "Cache-Control": "no-store" } }
  );

  if (result.session) {
    response.cookies.set(
      ADMIN_SESSION_COOKIE_NAME,
      result.session.cookieValue,
      buildAdminSessionCookieOptions(req, result.session.maxAgeSeconds)
    );
  }

  return response;
}
