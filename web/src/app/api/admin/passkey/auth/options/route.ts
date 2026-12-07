import { NextResponse, type NextRequest } from "next/server";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";
import {
  beginPasskeyAuthentication,
  enforceAdminEndpointRateLimit,
} from "@/lib/admin/passkey-service";
import {
  extractClientIp,
  resolveWebAuthnRpConfig,
  verifySameOriginMutation,
} from "@/lib/admin/request-security";
import { sha256Hex } from "@/lib/admin/session-token";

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
    `pk_auth_opt:${ipHash}`,
    60,
    25
  );
  if (!rate.allowed) {
    return NextResponse.json(
      { error: "تعداد درخواست‌های ورود بیش از حد مجاز است. کمی صبر کنید." },
      {
        status: 429,
        headers: {
          "Cache-Control": "no-store",
          "Retry-After": String(rate.retryAfterSeconds),
        },
      }
    );
  }

  const rp = resolveWebAuthnRpConfig(req);
  const res = await beginPasskeyAuthentication({ supabaseAdmin, rp });
  if (!res.ok) {
    return NextResponse.json(
      { error: res.error },
      { status: res.status, headers: { "Cache-Control": "no-store" } }
    );
  }

  return NextResponse.json(
    { challengeId: res.challengeId, options: res.options },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );
}
