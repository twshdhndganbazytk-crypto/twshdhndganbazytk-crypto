import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import {
  buildCorsHeaders,
  issueSupportTokens,
  isValidUuid,
  jsonResponse,
  sha256Hex,
  timingSafeEqualStrings,
  validateStartFormPayload,
} from "../_shared/security.ts";

const RATE_WINDOW_MS = 60_000;
const RATE_MAX_REQUESTS = 25;

async function enforceRateLimit(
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

  if (data.request_count >= RATE_MAX_REQUESTS) {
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
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405, corsHeaders);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const sessionSecret = Deno.env.get("SUPPORT_SESSION_SECRET") ?? "";
  const supabaseJwtSecret = Deno.env.get("SUPPORT_SUPABASE_JWT_SECRET") ?? "";

  if (!supabaseUrl || !serviceRoleKey || !sessionSecret) {
    return jsonResponse(
      { error: "Support session service is not fully configured." },
      500,
      corsHeaders
    );
  }

  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  let body: Record<string, unknown>;
  try {
    body = (await req.json()) as Record<string, unknown>;
  } catch {
    return jsonResponse({ error: "Invalid JSON body" }, 400, corsHeaders);
  }

  const action = typeof body.action === "string" ? body.action.trim() : "";
  const customerId = typeof body.customerId === "string" ? body.customerId.trim() : "";
  const customerSecret =
    typeof body.customerSecret === "string" ? body.customerSecret.trim() : "";

  if (!isValidUuid(customerId) || customerSecret.length < 32 || customerSecret.length > 256) {
    return jsonResponse(
      { error: "احراز هویت جلسه پشتیبانی نامعتبر است." },
      401,
      corsHeaders
    );
  }

  const clientIp =
    req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() || "unknown";
  const rateBucket = `session:${await sha256Hex(`${clientIp}:${customerId}`)}`;
  const allowed = await enforceRateLimit(supabaseAdmin, rateBucket);
  if (!allowed) {
    return jsonResponse(
      { error: "تعداد درخواست‌ها بیش از حد مجاز است. لطفاً کمی صبر کنید." },
      429,
      corsHeaders
    );
  }

  const secretHash = await sha256Hex(`${customerId}:${customerSecret}:${sessionSecret}`);

  // Verify existing session or register first-time installation identity
  const { data: existingSession } = await supabaseAdmin
    .from("support_customer_sessions")
    .select("customer_id, secret_hash")
    .eq("customer_id", customerId)
    .maybeSingle();

  if (existingSession) {
    if (!timingSafeEqualStrings(existingSession.secret_hash, secretHash)) {
      return jsonResponse(
        { error: "دسترسی به این شناسه مشتری مجاز نیست." },
        403,
        corsHeaders
      );
    }
    await supabaseAdmin
      .from("support_customer_sessions")
      .update({ last_seen_at: new Date().toISOString() })
      .eq("customer_id", customerId);
  } else {
    if (action !== "start") {
      return jsonResponse(
        { error: "جلسه پشتیبانی یافت نشد." },
        401,
        corsHeaders
      );
    }
    const { error: insertSessionErr } = await supabaseAdmin
      .from("support_customer_sessions")
      .insert({
        customer_id: customerId,
        secret_hash: secretHash,
      });
    if (insertSessionErr) {
      return jsonResponse(
        { error: "خطا در ثبت جلسه پشتیبانی" },
        500,
        corsHeaders
      );
    }
  }

  const tokens = await issueSupportTokens({
    customerId,
    sessionSecret,
    supabaseJwtSecret: supabaseJwtSecret || undefined,
  });

  if (action === "refresh") {
    const { data: conversations, error: convErr } = await supabaseAdmin
      .from("support_conversations")
      .select(
        "id, customer_id, customer_name, customer_phone, initial_problem, status, created_at, updated_at, last_message_at, closed_at"
      )
      .eq("customer_id", customerId)
      .order("last_message_at", { ascending: false });

    if (convErr) {
      return jsonResponse({ error: "خطا در بازیابی گفتگوها" }, 500, corsHeaders);
    }

    const requestedConversationId =
      typeof body.conversationId === "string" ? body.conversationId.trim() : "";
    let messages: unknown[] = [];

    if (isValidUuid(requestedConversationId)) {
      const ownsConversation = (conversations ?? []).some(
        (c) => c.id === requestedConversationId
      );
      if (ownsConversation) {
        const { data: msgRows } = await supabaseAdmin
          .from("support_messages")
          .select(
            "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
          )
          .eq("conversation_id", requestedConversationId)
          .order("created_at", { ascending: true });
        messages = msgRows ?? [];
      }
    }

    return jsonResponse(
      {
        ...tokens,
        conversations: conversations ?? [],
        messages,
      },
      200,
      corsHeaders
    );
  }

  if (action !== "start") {
    return jsonResponse({ error: "عملیات پشتیبانی نامعتبر است." }, 400, corsHeaders);
  }

  const formCheck = validateStartFormPayload({
    fullName: body.fullName,
    contactPhone: body.contactPhone,
    shortProblem: body.shortProblem,
  });
  if (!formCheck.ok) {
    return jsonResponse({ error: formCheck.error }, 400, corsHeaders);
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
      corsHeaders
    );
  }

  // Idempotent lookup: retry of interrupted creation returns existing conversation
  const { data: existingConv } = await supabaseAdmin
    .from("support_conversations")
    .select(
      "id, customer_id, customer_name, customer_phone, initial_problem, status, created_at, updated_at, last_message_at, closed_at"
    )
    .eq("client_creation_key", clientCreationKey)
    .maybeSingle();

  if (existingConv) {
    if (existingConv.customer_id !== customerId) {
      return jsonResponse({ error: "دسترسی غیرمجاز به گفتگو." }, 403, corsHeaders);
    }
    const { data: existingMsgs } = await supabaseAdmin
      .from("support_messages")
      .select(
        "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
      )
      .eq("conversation_id", existingConv.id)
      .order("created_at", { ascending: true });

    return jsonResponse(
      {
        ...tokens,
        conversation: existingConv,
        messages: existingMsgs ?? [],
      },
      200,
      corsHeaders
    );
  }

  const nowIso = new Date().toISOString();
  const { data: createdConv, error: createConvErr } = await supabaseAdmin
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
    .select(
      "id, customer_id, customer_name, customer_phone, initial_problem, status, created_at, updated_at, last_message_at, closed_at"
    )
    .single();

  if (createConvErr || !createdConv) {
    return jsonResponse(
      { error: "خطا در ایجاد گفتگوی پشتیبانی در سرور" },
      500,
      corsHeaders
    );
  }

  const { data: firstMsg, error: firstMsgErr } = await supabaseAdmin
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
    .select(
      "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
    )
    .single();

  if (firstMsgErr) {
    return jsonResponse(
      { error: "گفتگو ایجاد شد اما ثبت پیام اولیه با خطا مواجه شد." },
      500,
      corsHeaders
    );
  }

  return jsonResponse(
    {
      ...tokens,
      conversation: createdConv,
      messages: firstMsg ? [firstMsg] : [],
    },
    201,
    corsHeaders
  );
});
