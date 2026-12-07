import { NextResponse, type NextRequest } from "next/server";
import { requireAuthenticatedAdminFromRequest } from "@/lib/admin/server-auth";
import {
  adminUnauthorizedResponse,
  attachRefreshedSessionCookieIfNeeded,
} from "@/lib/admin/api-response";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";

export const dynamic = "force-dynamic";

export async function GET(req: NextRequest) {
  const auth = await requireAuthenticatedAdminFromRequest(req);
  if (!auth.ok) {
    return adminUnauthorizedResponse(req, auth);
  }

  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return NextResponse.json(
      { error: "پیکربندی سروری Supabase کامل نیست." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const [
    { data: convData, error: convErr },
    { count: msgCount, error: countErr },
  ] = await Promise.all([
    supabaseAdmin
      .from("support_conversations")
      .select(
        "id, customer_id, customer_name, customer_phone, initial_problem, status, assigned_admin_id, last_message_preview, unread_customer_count, created_at, updated_at, last_message_at, closed_at"
      )
      .order("last_message_at", { ascending: false })
      .limit(300),
    supabaseAdmin
      .from("support_messages")
      .select("id", { count: "exact", head: true })
      .eq("sender_type", "customer"),
  ]);

  if (convErr || countErr) {
    return NextResponse.json(
      { error: "خطا در بارگذاری لیست گفتگوها از پایگاه‌داده." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const res = NextResponse.json(
    {
      conversations: convData ?? [],
      totalCustomerMessages: msgCount ?? 0,
    },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );
  return attachRefreshedSessionCookieIfNeeded(req, res, auth);
}
