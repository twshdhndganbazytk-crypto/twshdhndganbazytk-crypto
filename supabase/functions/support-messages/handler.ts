import type { DbRow, SupportDbClient } from "../_shared/db.ts";
import {
  consumeRateLimit,
  isPgUniqueViolation,
  isValidUuid,
  jsonResponse,
  resolveCorsPolicy,
  sha256Hex,
  type SupportSessionClaims,
  validateMessageText,
  verifyHs256Jwt,
} from "../_shared/security.ts";

export interface SupportMessagesEnv {
  sessionSecret: string;
  allowedWebOrigins?: string;
}

const SEND_RATE_WINDOW_SECONDS = 60;
const SEND_RATE_MAX_MESSAGES = 40;
const READ_RATE_WINDOW_SECONDS = 60;
const READ_RATE_MAX_REQUESTS = 120;

const MESSAGE_COLUMNS =
  "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at";

async function insertCustomerMessageIdempotently(
  db: SupportDbClient,
  params: {
    conversationId: string;
    customerId: string;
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
    return { message: null, created: false, error: "خطا در بررسی یکتایی پیام." };
  }
  if (existing) {
    return { message: existing, created: false, error: null };
  }

  const { data: inserted, error: insertErr } = await db
    .from("support_messages")
    .insert({
      conversation_id: params.conversationId,
      sender_type: "customer",
      sender_id: params.customerId,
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

  return { message: null, created: false, error: "خطا در ذخیره پیام در سرور." };
}

export async function handleSupportMessagesRequest(
  req: Request,
  db: SupportDbClient,
  env: SupportMessagesEnv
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
  if (!env.sessionSecret) {
    return jsonResponse(
      { error: "Support messaging service is not configured." },
      500,
      cors.headers
    );
  }

  const authHeader = req.headers.get("authorization") ?? "";
  const bearerToken = authHeader.startsWith("Bearer ")
    ? authHeader.slice(7).trim()
    : "";
  const claims = await verifyHs256Jwt<SupportSessionClaims>(
    bearerToken,
    env.sessionSecret
  );

  if (
    !claims ||
    claims.scope !== "support_customer" ||
    !isValidUuid(claims.customerId)
  ) {
    return jsonResponse(
      { error: "توکن جلسه پشتیبانی نامعتبر یا منقضی شده است." },
      401,
      cors.headers
    );
  }

  const customerHash = await sha256Hex(claims.customerId);

  if (req.method === "GET") {
    const readLimit = await consumeRateLimit(
      db,
      `msg_read:${customerHash}`,
      READ_RATE_WINDOW_SECONDS,
      READ_RATE_MAX_REQUESTS
    );
    if (!readLimit.ok) {
      return jsonResponse({ error: readLimit.error }, 500, cors.headers);
    }
    if (!readLimit.allowed) {
      return jsonResponse(
        { error: "تعداد درخواست‌های دریافت پیام بیش از حد مجاز است." },
        429,
        cors.headers,
        { "Retry-After": String(readLimit.retryAfterSeconds) }
      );
    }

    const url = new URL(req.url);
    const conversationId = url.searchParams.get("conversationId")?.trim() ?? "";
    const sinceIso = url.searchParams.get("since")?.trim() ?? "";

    if (!isValidUuid(conversationId)) {
      return jsonResponse(
        { error: "شناسه گفتگو معتبر نیست." },
        400,
        cors.headers
      );
    }

    const { data: conv, error: convErr } = await db
      .from("support_conversations")
      .select("id, customer_id, status, closed_at, updated_at, last_message_at")
      .eq("id", conversationId)
      .maybeSingle();

    if (convErr) {
      return jsonResponse(
        { error: "خطا در بررسی وضعیت گفتگوی پشتیبانی." },
        500,
        cors.headers
      );
    }
    if (!conv || conv.customer_id !== claims.customerId) {
      return jsonResponse(
        { error: "گفتگوی مجاز یافت نشد." },
        403,
        cors.headers
      );
    }

    let query = db
      .from("support_messages")
      .select(MESSAGE_COLUMNS)
      .eq("conversation_id", conversationId)
      .order("created_at", { ascending: true });

    if (sinceIso && !Number.isNaN(Date.parse(sinceIso))) {
      query = query.gte("created_at", sinceIso);
    }

    const { data: messages, error: msgErr } = await query;
    if (msgErr) {
      return jsonResponse(
        { error: "خطا در دریافت پیام‌ها." },
        500,
        cors.headers
      );
    }

    return jsonResponse(
      {
        conversation: conv,
        messages: messages ?? [],
      },
      200,
      cors.headers
    );
  }

  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405, cors.headers);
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

  const action = typeof body.action === "string" ? body.action.trim() : "send";

  if (action === "register_push_token") {
    const fcmToken =
      typeof body.fcmToken === "string" ? body.fcmToken.trim() : "";
    if (fcmToken.length < 20 || fcmToken.length > 512) {
      return jsonResponse(
        { error: "توکن اعلان نامعتبر است." },
        400,
        cors.headers
      );
    }
    const { error: pushErr } = await db.from("support_push_tokens").upsert(
      {
        customer_id: claims.customerId,
        fcm_token: fcmToken,
        platform: "android",
        updated_at: new Date().toISOString(),
      },
      { onConflict: "customer_id" }
    );
    if (pushErr) {
      return jsonResponse(
        { error: "خطا در ثبت توکن اعلان." },
        500,
        cors.headers
      );
    }
    return jsonResponse({ ok: true }, 200, cors.headers);
  }

  const conversationId =
    typeof body.conversationId === "string" ? body.conversationId.trim() : "";
  if (!isValidUuid(conversationId)) {
    return jsonResponse(
      { error: "شناسه گفتگو معتبر نیست." },
      400,
      cors.headers
    );
  }

  const { data: conv, error: convErr } = await db
    .from("support_conversations")
    .select("id, customer_id, status")
    .eq("id", conversationId)
    .maybeSingle();

  if (convErr) {
    return jsonResponse(
      { error: "خطا در بررسی اطلاعات گفتگو." },
      500,
      cors.headers
    );
  }

  if (!conv || conv.customer_id !== claims.customerId) {
    return jsonResponse(
      { error: "اجازه دسترسی به این گفتگو وجود ندارد." },
      403,
      cors.headers
    );
  }

  if (action === "mark_read") {
    const nowIso = new Date().toISOString();
    const { error: markErr } = await db
      .from("support_messages")
      .update({ read_at: nowIso })
      .eq("conversation_id", conversationId)
      .eq("sender_type", "admin")
      .is("read_at", null);

    if (markErr) {
      return jsonResponse(
        { error: "خطا در ثبت وضعیت خوانده‌شدن پیام‌ها." },
        500,
        cors.headers
      );
    }

    return jsonResponse({ ok: true, read_at: nowIso }, 200, cors.headers);
  }

  if (action !== "send") {
    return jsonResponse({ error: "عملیات نامعتبر است." }, 400, cors.headers);
  }

  if (conv.status === "closed") {
    return jsonResponse(
      {
        error:
          "این گفتگو توسط پشتیبانی بسته شده است و امکان ارسال پیام جدید وجود ندارد.",
      },
      409,
      cors.headers
    );
  }

  const rateResult = await consumeRateLimit(
    db,
    `msg:${customerHash}`,
    SEND_RATE_WINDOW_SECONDS,
    SEND_RATE_MAX_MESSAGES
  );
  if (!rateResult.ok) {
    return jsonResponse({ error: rateResult.error }, 500, cors.headers);
  }
  if (!rateResult.allowed) {
    return jsonResponse(
      { error: "تعداد پیام‌های ارسالی در دقیقه بیش از حد مجاز است." },
      429,
      cors.headers,
      { "Retry-After": String(rateResult.retryAfterSeconds) }
    );
  }

  const msgCheck = validateMessageText(body.messageText);
  if (!msgCheck.ok) {
    return jsonResponse({ error: msgCheck.error }, 400, cors.headers);
  }

  const clientMessageId =
    typeof body.clientMessageId === "string" ? body.clientMessageId.trim() : "";
  if (clientMessageId.length < 8 || clientMessageId.length > 128) {
    return jsonResponse(
      { error: "شناسه یکتای پیام نامعتبر است." },
      400,
      cors.headers
    );
  }

  const nowIso = new Date().toISOString();
  const result = await insertCustomerMessageIdempotently(db, {
    conversationId,
    customerId: claims.customerId,
    clientMessageId,
    messageText: msgCheck.text,
    nowIso,
  });

  if (result.error || !result.message) {
    return jsonResponse(
      { error: result.error ?? "خطا در ذخیره پیام در سرور." },
      500,
      cors.headers
    );
  }

  return jsonResponse(
    { message: result.message },
    result.created ? 201 : 200,
    cors.headers
  );
}
