import { NextResponse, type NextRequest } from "next/server";
import { requireAuthenticatedAdminFromRequest } from "@/lib/admin/server-auth";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";
import {
  buildAdminSessionCookieOptions,
  verifySameOriginMutation,
} from "@/lib/admin/request-security";
import {
  ADMIN_SESSION_COOKIE_NAME,
  isValidUuid,
} from "@/lib/admin/session-token";

export async function GET(req: NextRequest) {
  const auth = await requireAuthenticatedAdminFromRequest(req);
  if (!auth.ok) {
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

  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return NextResponse.json(
      { error: "پیکربندی سروری Supabase کامل نیست." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const { data: passkeys, error } = await supabaseAdmin
    .from("admin_passkeys")
    .select("id, label, device_type, backed_up, created_at, last_used_at")
    .eq("user_id", auth.admin.userId)
    .order("created_at", { ascending: false });

  if (error) {
    return NextResponse.json(
      { error: "خطا در دریافت فهرست کلیدهای عبور." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  return NextResponse.json(
    { passkeys: passkeys ?? [] },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );
}

export async function DELETE(req: NextRequest) {
  if (!verifySameOriginMutation(req)) {
    return NextResponse.json(
      { error: "درخواست نامعتبر است." },
      { status: 403, headers: { "Cache-Control": "no-store" } }
    );
  }

  const auth = await requireAuthenticatedAdminFromRequest(req);
  if (!auth.ok) {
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

  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return NextResponse.json(
      { error: "پیکربندی سروری Supabase کامل نیست." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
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

  const passkeyId =
    typeof body.passkeyId === "string" ? body.passkeyId.trim() : "";
  if (!isValidUuid(passkeyId)) {
    return NextResponse.json(
      { error: "شناسه کلید عبور معتبر نیست." },
      { status: 400, headers: { "Cache-Control": "no-store" } }
    );
  }

  const { count } = await supabaseAdmin
    .from("admin_passkeys")
    .select("id", { count: "exact", head: true })
    .eq("user_id", auth.admin.userId);

  if ((count ?? 0) <= 1) {
    return NextResponse.json(
      { error: "امکان حذف آخرین کلید عبور وجود ندارد تا دسترسی شما قفل نشود." },
      { status: 409, headers: { "Cache-Control": "no-store" } }
    );
  }

  const { error: delErr } = await supabaseAdmin
    .from("admin_passkeys")
    .delete()
    .eq("id", passkeyId)
    .eq("user_id", auth.admin.userId);

  if (delErr) {
    return NextResponse.json(
      { error: "خطا در حذف کلید عبور." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  return NextResponse.json(
    { ok: true },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );
}
