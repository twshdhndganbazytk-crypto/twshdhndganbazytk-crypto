import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import {
  ALLOWED_STATUSES,
  buildCorsHeaders,
  isValidUuid,
  jsonResponse,
  SupportConversationStatus,
  validateMessageText,
} from "../_shared/security.ts";

Deno.serve(async (req: Request) => {
  const corsHeaders = buildCorsHeaders(
    req.headers.get("origin"),
    Deno.env.get("ALLOWED_WEB_ORIGINS")
  );

  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405, corsHeaders);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !serviceRoleKey) {
    return jsonResponse(
      { error: "Server configuration missing." },
      500,
      corsHeaders
    );
  }

  const authHeader = req.headers.get("authorization") ?? "";
  const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!jwt) {
    return jsonResponse({ error: "احراز هویت مدیر الزامی است." }, 401, corsHeaders);
  }

  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  // Verify user JWT with Supabase Auth and verify active record in public.admin_users
  const {
    data: { user },
    error: authError,
  } = await supabaseAdmin.auth.getUser(jwt);

  if (authError || !user) {
    return jsonResponse({ error: "نشست کاربری معتبر نیست." }, 401, corsHeaders);
  }

  const { data: adminRecord, error: adminErr } = await supabaseAdmin
    .from("admin_users")
    .select("user_id, role, is_active")
    .eq("user_id", user.id)
    .eq("is_active", true)
    .maybeSingle();

  if (adminErr || !adminRecord) {
    return jsonResponse(
      { error: "شما دسترسی مدیریت پشتیبانی را ندارید." },
      403,
      corsHeaders
    );
  }

  let body: Record<string, unknown>;
  try {
    body = (await req.json()) as Record<string, unknown>;
  } catch {
    return jsonResponse({ error: "Invalid JSON body" }, 400, corsHeaders);
  }

  const action = typeof body.action === "string" ? body.action.trim() : "";
  const conversationId =
    typeof body.conversationId === "string" ? body.conversationId.trim() : "";

  if (!isValidUuid(conversationId)) {
    return jsonResponse({ error: "شناسه گفتگو معتبر نیست." }, 400, corsHeaders);
  }

  if (action === "mark_read") {
    const nowIso = new Date().toISOString();
    await supabaseAdmin
      .from("support_messages")
      .update({ read_at: nowIso })
      .eq("conversation_id", conversationId)
      .eq("sender_type", "customer")
      .is("read_at", null);

    await supabaseAdmin
      .from("support_conversations")
      .update({ unread_customer_count: 0 })
      .eq("id", conversationId);

    return jsonResponse({ ok: true, read_at: nowIso }, 200, corsHeaders);
  }

  if (action === "update_status") {
    const nextStatus =
      typeof body.status === "string" ? body.status.trim() : "";
    if (!ALLOWED_STATUSES.includes(nextStatus as SupportConversationStatus)) {
      return jsonResponse({ error: "وضعیت گفتگو معتبر نیست." }, 400, corsHeaders);
    }

    const nowIso = new Date().toISOString();
    const { data: updated, error: updateErr } = await supabaseAdmin
      .from("support_conversations")
      .update({
        status: nextStatus,
        assigned_admin_id: user.id,
        closed_at: nextStatus === "closed" ? nowIso : null,
      })
      .eq("id", conversationId)
      .select(
        "id, customer_id, customer_name, customer_phone, initial_problem, status, assigned_admin_id, last_message_preview, unread_customer_count, created_at, updated_at, last_message_at, closed_at"
      )
      .single();

    if (updateErr || !updated) {
      return jsonResponse({ error: "خطا در تغییر وضعیت گفتگو." }, 500, corsHeaders);
    }
    return jsonResponse({ conversation: updated }, 200, corsHeaders);
  }

  if (action === "reply") {
    const msgCheck = validateMessageText(body.messageText);
    if (!msgCheck.ok) {
      return jsonResponse({ error: msgCheck.error }, 400, corsHeaders);
    }
    const clientMessageId =
      typeof body.clientMessageId === "string" &&
      body.clientMessageId.trim().length >= 8
        ? body.clientMessageId.trim().slice(0, 128)
        : crypto.randomUUID();

    const nowIso = new Date().toISOString();
    const { data: replyMsg, error: replyErr } = await supabaseAdmin
      .from("support_messages")
      .upsert(
        {
          conversation_id: conversationId,
          sender_type: "admin",
          sender_id: user.id,
          client_message_id: clientMessageId,
          message_text: msgCheck.text,
          created_at: nowIso,
          delivered_at: nowIso,
        },
        { onConflict: "conversation_id,client_message_id" }
      )
      .select(
        "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
      )
      .single();

    if (replyErr || !replyMsg) {
      return jsonResponse({ error: "خطا در ثبت پاسخ پشتیبانی." }, 500, corsHeaders);
    }

    // Mark unread customer messages read when admin replies
    await supabaseAdmin
      .from("support_messages")
      .update({ read_at: nowIso })
      .eq("conversation_id", conversationId)
      .eq("sender_type", "customer")
      .is("read_at", null);

    const requestedStatus =
      typeof body.nextStatus === "string" &&
      ALLOWED_STATUSES.includes(body.nextStatus.trim() as SupportConversationStatus)
        ? body.nextStatus.trim()
        : "answered";

    await supabaseAdmin
      .from("support_conversations")
      .update({
        status: requestedStatus,
        assigned_admin_id: user.id,
        unread_customer_count: 0,
        closed_at: requestedStatus === "closed" ? nowIso : null,
      })
      .eq("id", conversationId);

    return jsonResponse({ message: replyMsg }, 201, corsHeaders);
  }

  return jsonResponse({ error: "عملیات پشتیبانی نامعتبر است." }, 400, corsHeaders);
});
