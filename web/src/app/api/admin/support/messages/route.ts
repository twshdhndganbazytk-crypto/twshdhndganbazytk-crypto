import { NextResponse, type NextRequest } from "next/server";
import { requireAuthenticatedAdminFromRequest } from "@/lib/admin/server-auth";
import {
  adminUnauthorizedResponse,
  attachRefreshedSessionCookieIfNeeded,
} from "@/lib/admin/api-response";
import { isValidUuid } from "@/lib/admin/session-token";
import { createSupabaseAdminClient } from "@/lib/admin/supabase-admin";

export const dynamic = "force-dynamic";

export async function GET(req: NextRequest) {
  const auth = await requireAuthenticatedAdminFromRequest(req);
  if (!auth.ok) {
    return adminUnauthorizedResponse(req, auth);
  }

  const conversationId =
    req.nextUrl.searchParams.get("conversationId")?.trim() ?? "";
  if (!isValidUuid(conversationId)) {
    return NextResponse.json(
      { error: "شناسه گفتگو معتبر نیست." },
      { status: 400, headers: { "Cache-Control": "no-store" } }
    );
  }

  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return NextResponse.json(
      { error: "پیکربندی سروری Supabase کامل نیست." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const { data: messages, error } = await supabaseAdmin
    .from("support_messages")
    .select(
      "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
    )
    .eq("conversation_id", conversationId)
    .order("created_at", { ascending: true });

  if (error) {
    return NextResponse.json(
      { error: "بارگذاری تاریخچه پیام‌ها با خطا مواجه شد." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const res = NextResponse.json(
    { messages: messages ?? [] },
    { status: 200, headers: { "Cache-Control": "no-store" } }
  );
  return attachRefreshedSessionCookieIfNeeded(req, res, auth);
}
