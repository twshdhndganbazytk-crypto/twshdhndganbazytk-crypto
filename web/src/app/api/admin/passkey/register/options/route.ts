import { NextResponse, type NextRequest } from "next/server";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";
import {
  authorizePasskeyRegistration,
  beginPasskeyRegistration,
  enforceAdminEndpointRateLimit,
} from "@/lib/admin/passkey-service";
import {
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
    `pk_reg_opt:${ipHash}`,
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

  let body: Record<string, unknown> = {};
  try {
    const parsed = await req.json();
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      body = parsed as Record<string, unknown>;
    }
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

  try {
    const rp = resolveWebAuthnRpConfig(req);
    const data = await beginPasskeyRegistration({
      supabaseAdmin,
      rp,
      authz: authzResult.authz,
    });
    return NextResponse.json(data, {
      status: 200,
      headers: { "Cache-Control": "no-store" },
    });
  } catch (err) {
    return NextResponse.json(
      {
        error:
          err instanceof Error
            ? err.message
            : "خطا در آماده‌سازی ثبت کلید عبور.",
      },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }
}
