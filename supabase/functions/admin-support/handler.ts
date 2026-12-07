import type { DbRow, SupportDbClient } from "../_shared/db.ts";
import {
  ALLOWED_STATUSES,
  consumeRateLimit,
  isPgUniqueViolation,
  isValidUuid,
  jsonResponse,
  resolveCorsPolicy,
  sha256Hex,
  type SupportConversationStatus,
  validateMessageText,
} from "../_shared/security.ts";

export interface AdminSupportEnv {
  allowedWebOrigins?: string;
}

const ADMIN_RATE_WINDOW_SECONDS = 60;
const ADMIN_RATE_MAX_REQUESTS = 120;
const VALID_ADMIN_ROLES = new Set(["support_admin", "super_admin"]);

const CONVERSATION_COLUMNS =
  "id, customer_id, customer_name, customer_phone, initial_problem, status, assigned_admin_id, last_message_preview, unread_customer_count, created_at, updated_at, last_message_at, closed_at";
const MESSAGE_COLUMNS =
  "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at";

async function insertAdminReplyIdempotently(
  db: SupportDbClient,
  params: {
    conversationId: string;
    adminUserId: string;
    clientMessageId: string;
    messageText: string;
    nowIso: string;
  }
): Promise<{
  message: DbRow | null;
  created: boolean;
  error: string | null;
}> {
  const { data: existing, error: existingErr } = await db
    .from("support_messages")
    .select(MESSAGE_COLUMNS)
    .eq("conversation_id", params.conversationId)
    .eq("client_message_id", params.clientMessageId)
    .maybeSingle();

  if (existingErr) {
    return {
      message: null,
      created: false,
      error: "خطا در بررسی یکتایی پاسخ پشتیبانی.",
    };
  }
  if (existing) {
    return { message: existing, created: false, error: null };
  }

  const { data: inserted, error: insertErr } = await db
    .from("support_messages")
    .insert({
      conversation_id: params.conversationId,
      sender_type: "admin",
      sender_id: params.adminUserId,
      client_message_id: params.clientMessageId,
      message_text: params.messageText,
      created_at: params.nowIso,
      delivered_at: params.nowIso,
    })
    .select(MESSAGE_COLUMNS)
    .single();

  if (!insertErr && inserted) {
    return { message: inserted, created: true, error: null };
  }

  if (isPgUniqueViolation(insertErr)) {
    const { data: raced, error: racedErr } = await db
      .from("support_messages")
      .select(MESSAGE_COLUMNS)
      .eq("conversation_id", params.conversationId)
      .eq("client_message_id", params.clientMessageId)
      .maybeSingle();

    if (!racedErr && raced) {
      return { message: raced, created: false, error: null };
    }
  }

  return {
    message: null,
    created: false,
    error: "خطا در ثبت پاسخ پشتیبانی.",
  };
}

export async function handleAdminSupportRequest(
  req: Request,
  db: SupportDbClient,
  env: AdminSupportEnv
): Promise<Response> {
  const cors = resolveCorsPolicy(
    req.headers.get("origin"),
    env.allowedWebOrigins
  );

  if (!cors.allowed) {
    return jsonResponse({ error: "منشأ درخواست مجاز نیست." }, 403, cors.headers);
  }
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: cors.headers });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405, cors.headers);
  }

  const authHeader = req.headers.get("authorization") ?? "";
  const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!jwt) {
    return jsonResponse(
      { error: "احراز هویت مدیر الزامی است." },
      401,
      cors.headers
    );
  }

  // Verify user JWT with Supabase Auth and verify active record in public.admin_users
  const {
    data: { user },
    error: authError,
  } = await db.auth.getUser(jwt);

  if (authError || !user) {
    return jsonResponse(
      { error: "نشست کاربری معتبر نیست." },
      401,
      cors.headers
    );
  }

  const { data: adminRecord, error: adminErr } = await db
    .from("admin_users")
    .select("user_id, role, is_active")
    .eq("user_id", user.id)
    .eq("is_active", true)
    .maybeSingle();

  if (adminErr) {
    return jsonResponse(
      { error: "خطا در بررسی مجوز مدیریت پشتیبانی." },
      500,
      cors.headers
    );
  }

  if (
    !adminRecord ||
    !VALID_ADMIN_ROLES.has(String(adminRecord.role ?? ""))
  ) {
    return jsonResponse(
      { error: "شما دسترسی مدیریت پشتیبانی را ندارید." },
      403,
      cors.headers
    );
  }

  const rateResult = await consumeRateLimit(
    db,
    `admin:${await sha256Hex(user.id)}`,
    ADMIN_RATE_WINDOW_SECONDS,
    ADMIN_RATE_MAX_REQUESTS
  );
  if (!rateResult.ok) {
    return jsonResponse({ error: rateResult.error }, 500, cors.headers);
  }
  if (!rateResult.allowed) {
    return jsonResponse(
      { error: "تعداد درخواست‌های مدیر بیش از حد مجاز است." },
      429,
      cors.headers,
      { "Retry-After": String(rateResult.retryAfterSeconds) }
    );
  }

  let body: Record<string, unknown>;
  try {
    const parsed = await req.json();
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return jsonResponse({ error: "Invalid JSON body" }, 400, cors.headers);
    }
    body = parsed as Record<string, unknown>;
  } catch {
    return jsonResponse({ error: "Invalid JSON body" }, 400, cors.headers);
  }

  const action = typeof body.action === "string" ? body.action.trim() : "";
  const conversationId =
    typeof body.conversationId === "string" ? body.conversationId.trim() : "";

  if (!isValidUuid(conversationId)) {
    return jsonResponse(
      { error: "شناسه گفتگو معتبر نیست." },
      400,
      cors.headers
    );
  }

  const { data: conv, error: convLookupErr } = await db
    .from("support_conversations")
    .select("id, status")
    .eq("id", conversationId)
    .maybeSingle();

  if (convLookupErr) {
    return jsonResponse(
      { error: "خطا در بررسی اطلاعات گفتگو." },
      500,
      cors.headers
    );
  }
  if (!conv) {
    return jsonResponse(
      { error: "گفتگوی مورد نظر یافت نشد." },
      404,
      cors.headers
    );
  }

  if (action === "mark_read") {
    const nowIso = new Date().toISOString();
    const { error: msgReadErr } = await db
      .from("support_messages")
      .update({ read_at: nowIso })
      .eq("conversation_id", conversationId)
      .eq("sender_type", "customer")
      .is("read_at", null);

    if (msgReadErr) {
      return jsonResponse(
        { error: "خطا در ثبت وضعیت خوانده‌شدن پیام‌های مشتری." },
        500,
        cors.headers
      );
    }

    const { error: convUnreadErr } = await db
      .from("support_conversations")
      .update({ unread_customer_count: 0 })
      .eq("id", conversationId);

    if (convUnreadErr) {
      return jsonResponse(
        { error: "خطا در صفر کردن شمارنده پیام‌های خوانده‌نشده." },
        500,
        cors.headers
      );
    }

    return jsonResponse({ ok: true, read_at: nowIso }, 200, cors.headers);
  }

  if (action === "update_status") {
    const nextStatus =
      typeof body.status === "string" ? body.status.trim() : "";
    if (!ALLOWED_STATUSES.includes(nextStatus as SupportConversationStatus)) {
      return jsonResponse(
        { error: "وضعیت گفتگو معتبر نیست." },
        400,
        cors.headers
      );
    }

    const nowIso = new Date().toISOString();
    const { data: updated, error: updateErr } = await db
      .from("support_conversations")
      .update({
        status: nextStatus,
        assigned_admin_id: user.id,
        closed_at: nextStatus === "closed" ? nowIso : null,
      })
      .eq("id", conversationId)
      .select(CONVERSATION_COLUMNS)
      .single();

    if (updateErr || !updated) {
      return jsonResponse(
        { error: "خطا در تغییر وضعیت گفتگو." },
        500,
        cors.headers
      );
    }
    return jsonResponse({ conversation: updated }, 200, cors.headers);
  }

  if (action === "reply") {
    if (conv.status === "closed") {
      return jsonResponse(
        {
          error:
            "این گفتگو بسته شده است. برای ارسال پاسخ ابتدا وضعیت آن را بازگشایی کنید.",
        },
        409,
        cors.headers
      );
    }

    const msgCheck = validateMessageText(body.messageText);
    if (!msgCheck.ok) {
      return jsonResponse({ error: msgCheck.error }, 400, cors.headers);
    }

    let clientMessageId: string;
    if (body.clientMessageId !== undefined && body.clientMessageId !== null) {
      const rawClientId =
        typeof body.clientMessageId === "string"
          ? body.clientMessageId.trim()
          : "";
      if (rawClientId.length < 8 || rawClientId.length > 128) {
        return jsonResponse(
          { error: "شناسه یکتای پیام مدیر نامعتبر است." },
          400,
          cors.headers
        );
      }
      clientMessageId = rawClientId;
    } else {
      clientMessageId = crypto.randomUUID();
    }

    const requestedStatusRaw =
      typeof body.nextStatus === "string" ? body.nextStatus.trim() : "";
    if (
      body.nextStatus !== undefined &&
      body.nextStatus !== null &&
      !ALLOWED_STATUSES.includes(requestedStatusRaw as SupportConversationStatus)
    ) {
      return jsonResponse(
        { error: "وضعیت بعدی گفتگو معتبر نیست." },
        400,
        cors.headers
      );
    }
    const requestedStatus: SupportConversationStatus = requestedStatusRaw
      ? (requestedStatusRaw as SupportConversationStatus)
      : "answered";

    const nowIso = new Date().toISOString();
    const replyResult = await insertAdminReplyIdempotently(db, {
      conversationId,
      adminUserId: user.id,
      clientMessageId,
      messageText: msgCheck.text,
      nowIso,
    });

    if (replyResult.error || !replyResult.message) {
      return jsonResponse(
        { error: replyResult.error ?? "خطا در ثبت پاسخ پشتیبانی." },
        500,
        cors.headers
      );
    }

    // Mark unread customer messages read when admin replies
    const { error: readUpdateErr } = await db
      .from("support_messages")
      .update({ read_at: nowIso })
      .eq("conversation_id", conversationId)
      .eq("sender_type", "customer")
      .is("read_at", null);

    if (readUpdateErr) {
      return jsonResponse(
        { error: "پاسخ ثبت شد اما به‌روزرسانی وضعیت خواندن پیام‌ها با خطا مواجه شد." },
        500,
        cors.headers
      );
    }

    const { error: convUpdateErr } = await db
      .from("support_conversations")
      .update({
        status: requestedStatus,
        assigned_admin_id: user.id,
        unread_customer_count: 0,
        closed_at: requestedStatus === "closed" ? nowIso : null,
      })
      .eq("id", conversationId);

    if (convUpdateErr) {
      return jsonResponse(
        { error: "پاسخ ثبت شد اما به‌روزرسانی وضعیت گفتگو با خطا مواجه شد." },
        500,
        cors.headers
      );
    }

    return jsonResponse(
      { message: replyResult.message },
      replyResult.created ? 201 : 200,
      cors.headers
    );
  }

  return jsonResponse(
    { error: "عملیات پشتیبانی نامعتبر است." },
    400,
    cors.headers
  );
}
