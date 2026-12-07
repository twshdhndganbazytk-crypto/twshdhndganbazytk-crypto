import type { DbRow, SupportDbClient } from "../_shared/db.ts";
import {
  consumeRateLimit,
  isPgUniqueViolation,
  issueSupportTokens,
  isValidUuid,
  jsonResponse,
  resolveCorsPolicy,
  sha256Hex,
  timingSafeEqualStrings,
  validateStartFormPayload,
} from "../_shared/security.ts";

export interface SupportSessionEnv {
  sessionSecret: string;
  supabaseJwtSecret?: string;
  allowedWebOrigins?: string;
}

const RATE_WINDOW_SECONDS = 60;
const RATE_MAX_REQUESTS = 25;

const CONVERSATION_COLUMNS =
  "id, customer_id, customer_name, customer_phone, initial_problem, status, created_at, updated_at, last_message_at, closed_at";
const MESSAGE_COLUMNS =
  "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at";

async function loadConversationMessages(
  db: SupportDbClient,
  conversationId: string
): Promise<{ messages: DbRow[]; error: string | null }> {
  const { data: msgRows, error: msgErr } = await db
    .from("support_messages")
    .select(MESSAGE_COLUMNS)
    .eq("conversation_id", conversationId)
    .order("created_at", { ascending: true });

  if (msgErr) {
    return { messages: [], error: "خطا در بازیابی پیام‌های گفتگو." };
  }
  return { messages: msgRows ?? [], error: null };
}

export async function handleSupportSessionRequest(
  req: Request,
  db: SupportDbClient,
  env: SupportSessionEnv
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

  if (!env.sessionSecret) {
    return jsonResponse(
      { error: "Support session service is not fully configured." },
      500,
      cors.headers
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
  const customerId =
    typeof body.customerId === "string" ? body.customerId.trim() : "";
  const customerSecret =
    typeof body.customerSecret === "string" ? body.customerSecret.trim() : "";

  if (
    !isValidUuid(customerId) ||
    customerSecret.length < 32 ||
    customerSecret.length > 256
  ) {
    return jsonResponse(
      { error: "احراز هویت جلسه پشتیبانی نامعتبر است." },
      401,
      cors.headers
    );
  }

  const clientIp =
    req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ||
    req.headers.get("x-real-ip")?.trim() ||
    "unknown";
  const rateBucket = `session:${await sha256Hex(`${clientIp}:${customerId}`)}`;
  const rateResult = await consumeRateLimit(
    db,
    rateBucket,
    RATE_WINDOW_SECONDS,
    RATE_MAX_REQUESTS
  );
  if (!rateResult.ok) {
    return jsonResponse({ error: rateResult.error }, 500, cors.headers);
  }
  if (!rateResult.allowed) {
    return jsonResponse(
      { error: "تعداد درخواست‌ها بیش از حد مجاز است. لطفاً کمی صبر کنید." },
      429,
      cors.headers,
      { "Retry-After": String(rateResult.retryAfterSeconds) }
    );
  }

  const secretHash = await sha256Hex(
    `${customerId}:${customerSecret}:${env.sessionSecret}`
  );

  // Verify existing session or register first-time installation identity
  const { data: existingSession, error: sessionSelectErr } = await db
    .from("support_customer_sessions")
    .select("customer_id, secret_hash")
    .eq("customer_id", customerId)
    .maybeSingle();

  if (sessionSelectErr) {
    return jsonResponse(
      { error: "خطا در بررسی وضعیت جلسه پشتیبانی." },
      500,
      cors.headers
    );
  }

  let verifiedSession = existingSession;

  if (!verifiedSession) {
    if (action !== "start") {
      return jsonResponse(
        { error: "جلسه پشتیبانی یافت نشد." },
        401,
        cors.headers
      );
    }
    const { error: insertSessionErr } = await db
      .from("support_customer_sessions")
      .insert({
        customer_id: customerId,
        secret_hash: secretHash,
      });

    if (insertSessionErr) {
      if (isPgUniqueViolation(insertSessionErr)) {
        const { data: racedSession, error: racedErr } = await db
          .from("support_customer_sessions")
          .select("customer_id, secret_hash")
          .eq("customer_id", customerId)
          .maybeSingle();
        if (racedErr || !racedSession) {
          return jsonResponse(
            { error: "خطا در ثبت جلسه پشتیبانی." },
            500,
            cors.headers
          );
        }
        verifiedSession = racedSession;
      } else {
        return jsonResponse(
          { error: "خطا در ثبت جلسه پشتیبانی." },
          500,
          cors.headers
        );
      }
    }
  }

  if (verifiedSession) {
    const storedHash = String(verifiedSession.secret_hash ?? "");
    if (!timingSafeEqualStrings(storedHash, secretHash)) {
      return jsonResponse(
        { error: "دسترسی به این شناسه مشتری مجاز نیست." },
        403,
        cors.headers
      );
    }
    const { error: touchErr } = await db
      .from("support_customer_sessions")
      .update({ last_seen_at: new Date().toISOString() })
      .eq("customer_id", customerId);

    if (touchErr) {
      return jsonResponse(
        { error: "خطا در به‌روزرسانی جلسه پشتیبانی." },
        500,
        cors.headers
      );
    }
  }

  const tokens = await issueSupportTokens({
    customerId,
    sessionSecret: env.sessionSecret,
    supabaseJwtSecret: env.supabaseJwtSecret || undefined,
  });

  if (action === "refresh") {
    const { data: conversations, error: convErr } = await db
      .from("support_conversations")
      .select(CONVERSATION_COLUMNS)
      .eq("customer_id", customerId)
      .order("last_message_at", { ascending: false });

    if (convErr) {
      return jsonResponse(
        { error: "خطا در بازیابی گفتگوها." },
        500,
        cors.headers
      );
    }

    const requestedConversationId =
      typeof body.conversationId === "string" ? body.conversationId.trim() : "";
    let messages: DbRow[] = [];

    if (isValidUuid(requestedConversationId)) {
      const ownsConversation = (conversations ?? []).some(
        (c) => c.id === requestedConversationId
      );
      if (ownsConversation) {
        const loaded = await loadConversationMessages(
          db,
          requestedConversationId
        );
        if (loaded.error) {
          return jsonResponse({ error: loaded.error }, 500, cors.headers);
        }
        messages = loaded.messages;
      }
    }

    return jsonResponse(
      {
        ...tokens,
        conversations: conversations ?? [],
        messages,
      },
      200,
      cors.headers
    );
  }

  if (action !== "start") {
    return jsonResponse(
      { error: "عملیات پشتیبانی نامعتبر است." },
      400,
      cors.headers
    );
  }

  const formCheck = validateStartFormPayload({
    fullName: body.fullName,
    contactPhone: body.contactPhone,
    shortProblem: body.shortProblem,
  });
  if (!formCheck.ok) {
    return jsonResponse({ error: formCheck.error }, 400, cors.headers);
  }

  const clientCreationKey =
    typeof body.clientCreationKey === "string"
      ? body.clientCreationKey.trim()
      : "";
  const clientMessageId =
    typeof body.clientMessageId === "string" ? body.clientMessageId.trim() : "";
  if (
    clientCreationKey.length < 8 ||
    clientCreationKey.length > 128 ||
    clientMessageId.length < 8 ||
    clientMessageId.length > 128
  ) {
    return jsonResponse(
      { error: "کلید یکتای ایجاد گفتگو نامعتبر است." },
      400,
      cors.headers
    );
  }

  const returnExistingConversation = async (
    conv: DbRow
  ): Promise<Response> => {
    if (conv.customer_id !== customerId) {
      return jsonResponse(
        { error: "دسترسی غیرمجاز به گفتگو." },
        403,
        cors.headers
      );
    }
    const loaded = await loadConversationMessages(db, String(conv.id));
    if (loaded.error) {
      return jsonResponse({ error: loaded.error }, 500, cors.headers);
    }
    return jsonResponse(
      {
        ...tokens,
        conversation: conv,
        messages: loaded.messages,
      },
      200,
      cors.headers
    );
  };

  // Idempotent lookup: retry of interrupted creation returns existing conversation
  const { data: existingConv, error: existingConvErr } = await db
    .from("support_conversations")
    .select(CONVERSATION_COLUMNS)
    .eq("client_creation_key", clientCreationKey)
    .maybeSingle();

  if (existingConvErr) {
    return jsonResponse(
      { error: "خطا در بررسی سوابق گفتگوی پشتیبانی." },
      500,
      cors.headers
    );
  }

  if (existingConv) {
    return await returnExistingConversation(existingConv);
  }

  const nowIso = new Date().toISOString();
  const { data: createdConv, error: createConvErr } = await db
    .from("support_conversations")
    .insert({
      customer_id: customerId,
      client_creation_key: clientCreationKey,
      customer_name: formCheck.fullName,
      customer_phone: formCheck.contactPhone,
      initial_problem: formCheck.shortProblem,
      status: "new",
      last_message_preview: formCheck.shortProblem.slice(0, 120),
      unread_customer_count: 1,
      created_at: nowIso,
      updated_at: nowIso,
      last_message_at: nowIso,
    })
    .select(CONVERSATION_COLUMNS)
    .single();

  if (createConvErr || !createdConv) {
    if (isPgUniqueViolation(createConvErr)) {
      const { data: racedConv, error: racedConvErr } = await db
        .from("support_conversations")
        .select(CONVERSATION_COLUMNS)
        .eq("client_creation_key", clientCreationKey)
        .maybeSingle();
      if (!racedConvErr && racedConv) {
        return await returnExistingConversation(racedConv);
      }
    }
    return jsonResponse(
      { error: "خطا در ایجاد گفتگوی پشتیبانی در سرور." },
      500,
      cors.headers
    );
  }

  const { data: firstMsg, error: firstMsgErr } = await db
    .from("support_messages")
    .upsert(
      {
        conversation_id: createdConv.id,
        sender_type: "customer",
        sender_id: customerId,
        client_message_id: clientMessageId,
        message_text: formCheck.shortProblem,
        created_at: nowIso,
        delivered_at: nowIso,
      },
      { onConflict: "conversation_id,client_message_id" }
    )
    .select(MESSAGE_COLUMNS)
    .single();

  if (firstMsgErr || !firstMsg) {
    return jsonResponse(
      { error: "گفتگو ایجاد شد اما ثبت پیام اولیه با خطا مواجه شد." },
      500,
      cors.headers
    );
  }

  return jsonResponse(
    {
      ...tokens,
      conversation: createdConv,
      messages: [firstMsg],
    },
    201,
    cors.headers
  );
}
