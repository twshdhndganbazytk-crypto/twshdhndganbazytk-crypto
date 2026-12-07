import { NextResponse, type NextRequest } from "next/server";
import {
  buildAdminSessionCookieOptions,
  verifySameOriginMutation,
} from "@/lib/admin/request-security";
import {
  ADMIN_SESSION_COOKIE_NAME,
  verifyAdminSessionCookieValue,
} from "@/lib/admin/session-token";
import {
  createSupabaseAdminClient,
  invalidateServerAdminSupabaseJwt,
} from "@/lib/admin/supabase-admin";

export async function POST(req: NextRequest) {
  if (!verifySameOriginMutation(req)) {
    return NextResponse.json(
      { error: "درخواست نامعتبر است." },
      { status: 403, headers: { "Cache-Control": "no-store" } }
    );
  }

  const cookieValue = req.cookies.get(ADMIN_SESSION_COOKIE_NAME)?.value;
  if (cookieValue) {
    const claims = await verifyAdminSessionCookieValue(cookieValue);
    if (claims) {
      const supabaseAdmin = createSupabaseAdminClient();
      if (supabaseAdmin) {
        await supabaseAdmin
          .from("admin_sessions")
          .update({ revoked_at: new Date().toISOString() })
          .eq("id", claims.sid)
          .eq("user_id", claims.uid)
          .is("revoked_at", null);
      }
      invalidateServerAdminSupabaseJwt(claims.uid);
    }
  }

  const res = NextResponse.json(
    { ok: true },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );
  res.cookies.set(
    ADMIN_SESSION_COOKIE_NAME,
    "",
    buildAdminSessionCookieOptions(req, 0)
  );
  return res;
}
