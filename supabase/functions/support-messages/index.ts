import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import {
  buildCorsHeaders,
  isValidUuid,
  jsonResponse,
  sha256Hex,
  SupportSessionClaims,
  validateMessageText,
  verifyHs256Jwt,
} from "../_shared/security.ts";

const RATE_WINDOW_MS = 60_000;
const RATE_MAX_MESSAGES = 40;

async function enforceMessageRateLimit(
  supabaseAdmin: ReturnType<typeof createClient>,
  bucketKey: string
): Promise<boolean> {
  const now = new Date();
  const { data } = await supabaseAdmin
    .from("support_rate_limits")
    .select("bucket_key, window_start, request_count")
    .eq("bucket_key", bucketKey)
    .maybeSingle();

  if (!data) {
    await supabaseAdmin.from("support_rate_limits").insert({
      bucket_key: bucketKey,
      window_start: now.toISOString(),
      request_count: 1,
    });
    return true;
  }

  const windowStartMs = new Date(data.window_start).getTime();
  if (now.getTime() - windowStartMs >= RATE_WINDOW_MS) {
    await supabaseAdmin
      .from("support_rate_limits")
      .update({ window_start: now.toISOString(), request_count: 1 })
      .eq("bucket_key", bucketKey);
    return true;
  }

  if (data.request_count >= RATE_MAX_MESSAGES) {
    return false;
  }

  await supabaseAdmin
    .from("support_rate_limits")
    .update({ request_count: data.request_count + 1 })
    .eq("bucket_key", bucketKey);
  return true;
}

Deno.serve(async (req: Request) => {
  const corsHeaders = buildCorsHeaders(
    req.headers.get("origin"),
    Deno.env.get("ALLOWED_WEB_ORIGINS")
  );

  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const sessionSecret = Deno.env.get("SUPPORT_SESSION_SECRET") ?? "";

  if (!supabaseUrl || !serviceRoleKey || !sessionSecret) {
    return jsonResponse(
      { error: "Support messaging service is not configured." },
      500,
      corsHeaders
    );
  }

  const authHeader = req.headers.get("authorization") ?? "";
  const bearerToken = authHeader.startsWith("Bearer ")
    ? authHeader.slice(7).trim()
    : "";
  const claims = await verifyHs256Jwt<SupportSessionClaims>(
    bearerToken,
    sessionSecret
  );

  if (!claims || claims.scope !== "support_customer" || !isValidUuid(claims.customerId)) {
    return jsonResponse(
      { error: "توکن جلسه پشتیبانی نامعتبر یا منقضی شده است." },
      401,
      corsHeaders
    );
  }

  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  if (req.method === "GET") {
    const url = new URL(req.url);
    const conversationId = url.searchParams.get("conversationId")?.trim() ?? "";
    const sinceIso = url.searchParams.get("since")?.trim() ?? "";

    if (!isValidUuid(conversationId)) {
      return jsonResponse({ error: "شناسه گفتگو معتبر نیست." }, 400, corsHeaders);
    }

    const { data: conv } = await supabaseAdmin
      .from("support_conversations")
      .select("id, customer_id, status, closed_at, updated_at, last_message_at")
      .eq("id", conversationId)
      .maybeSingle();

    if (!conv || conv.customer_id !== claims.customerId) {
      return jsonResponse({ error: "گفتگوی مجاز یافت نشد." }, 403, corsHeaders);
    }

    let query = supabaseAdmin
      .from("support_messages")
      .select(
        "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
      )
      .eq("conversation_id", conversationId)
      .order("created_at", { ascending: true });

    if (sinceIso && !Number.isNaN(Date.parse(sinceIso))) {
      query = query.gte("created_at", sinceIso);
    }

    const { data: messages, error } = await query;
    if (error) {
      return jsonResponse({ error: "خطا در دریافت پیام‌ها" }, 500, corsHeaders);
    }

    return jsonResponse(
      {
        conversation: conv,
        messages: messages ?? [],
      },
      200,
      corsHeaders
    );
  }

  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405, corsHeaders);
  }

  let body: Record<string, unknown>;
  try {
    body = (await req.json()) as Record<string, unknown>;
  } catch {
    return jsonResponse({ error: "Invalid JSON body" }, 400, corsHeaders);
  }

  const action = typeof body.action === "string" ? body.action.trim() : "send";

  if (action === "register_push_token") {
    const fcmToken =
      typeof body.fcmToken === "string" ? body.fcmToken.trim() : "";
    if (fcmToken.length < 20 || fcmToken.length > 512) {
      return jsonResponse({ error: "توکن اعلان نامعتبر است." }, 400, corsHeaders);
    }
    await supabaseAdmin.from("support_push_tokens").upsert(
      {
        customer_id: claims.customerId,
        fcm_token: fcmToken,
        platform: "android",
        updated_at: new Date().toISOString(),
      },
      { onConflict: "customer_id" }
    );
    return jsonResponse({ ok: true }, 200, corsHeaders);
  }

  const conversationId =
    typeof body.conversationId === "string" ? body.conversationId.trim() : "";
  if (!isValidUuid(conversationId)) {
    return jsonResponse({ error: "شناسه گفتگو معتبر نیست." }, 400, corsHeaders);
  }

  const { data: conv } = await supabaseAdmin
    .from("support_conversations")
    .select("id, customer_id, status")
    .eq("id", conversationId)
    .maybeSingle();

  if (!conv || conv.customer_id !== claims.customerId) {
    return jsonResponse(
      { error: "اجازه دسترسی به این گفتگو وجود ندارد." },
      403,
      corsHeaders
    );
  }

  if (action === "mark_read") {
    const nowIso = new Date().toISOString();
    await supabaseAdmin
      .from("support_messages")
      .update({ read_at: nowIso })
      .eq("conversation_id", conversationId)
      .eq("sender_type", "admin")
      .is("read_at", null);

    return jsonResponse({ ok: true, read_at: nowIso }, 200, corsHeaders);
  }

  if (action !== "send") {
    return jsonResponse({ error: "عملیات نامعتبر است." }, 400, corsHeaders);
  }

  if (conv.status === "closed") {
    return jsonResponse(
      { error: "این گفتگو توسط پشتیبانی بسته شده است و امکان ارسال پیام جدید وجود ندارد." },
      409,
      corsHeaders
    );
  }

  const allowed = await enforceMessageRateLimit(
    supabaseAdmin,
    `msg:${await sha256Hex(claims.customerId)}`
  );
  if (!allowed) {
    return jsonResponse(
      { error: "تعداد پیام‌های ارسالی در دقیقه بیش از حد مجاز است." },
      429,
      corsHeaders
    );
  }

  const msgCheck = validateMessageText(body.messageText);
  if (!msgCheck.ok) {
    return jsonResponse({ error: msgCheck.error }, 400, corsHeaders);
  }

  const clientMessageId =
    typeof body.clientMessageId === "string" ? body.clientMessageId.trim() : "";
  if (clientMessageId.length < 8 || clientMessageId.length > 128) {
    return jsonResponse({ error: "شناسه یکتای پیام نامعتبر است." }, 400, corsHeaders);
  }

  const nowIso = new Date().toISOString();
  const { data: inserted, error: insertErr } = await supabaseAdmin
    .from("support_messages")
    .upsert(
      {
        conversation_id: conversationId,
        sender_type: "customer",
        sender_id: claims.customerId,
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

  if (insertErr || !inserted) {
    return jsonResponse({ error: "خطا در ذخیره پیام در سرور." }, 500, corsHeaders);
  }

  return jsonResponse({ message: inserted }, 201, corsHeaders);
});
