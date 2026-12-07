import { describe, it } from "node:test";
import assert from "node:assert/strict";
import type {
  AuthUserSummary,
  DbError,
  DbFilterBuilder,
  DbResult,
  DbRow,
  DbTableClient,
  SupportDbClient,
} from "../_shared/db.ts";
import { signHs256Jwt } from "../_shared/security.ts";
import { handleSupportSessionRequest } from "../support-session/handler.ts";
import { handleSupportMessagesRequest } from "../support-messages/handler.ts";
import { handleAdminSupportRequest } from "../admin-support/handler.ts";

const SESSION_SECRET = "unit-test-support-session-secret-0123456789abcdef";
const RT_SECRET = "unit-test-supabase-jwt-secret-0123456789abcdef";
const ALLOWED_ORIGINS = "https://admin.tak1.ir, http://localhost:3000";

const CUSTOMER_A = "11111111-1111-4111-8111-111111111111";
const CUSTOMER_B = "22222222-2222-4222-8222-222222222222";
const SECRET_A = "secret-token-for-customer-a-at-least-32-chars";
const SECRET_B = "secret-token-for-customer-b-at-least-32-chars";

const ADMIN_USER_ID = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
const NORMAL_USER_ID = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";
const INACTIVE_ADMIN_ID = "cccccccc-cccc-4ccc-8ccc-cccccccccccc";

interface InMemoryFault {
  table: string;
  op: "select" | "insert" | "update" | "upsert";
  error: DbError;
}

class InMemorySupportDb implements SupportDbClient {
  tables: Record<string, DbRow[]> = {
    support_customer_sessions: [],
    support_rate_limits: [],
    support_conversations: [],
    support_messages: [],
    support_push_tokens: [],
    admin_users: [],
  };
  authTokens = new Map<string, AuthUserSummary>();
  rpcMissing = false;
  nextFault: InMemoryFault | null = null;
  private seq = 1;

  private consumeFault(
    table: string,
    op: "select" | "insert" | "update" | "upsert"
  ): DbError | null {
    if (
      this.nextFault &&
      this.nextFault.table === table &&
      this.nextFault.op === op
    ) {
      const err = this.nextFault.error;
      this.nextFault = null;
      return err;
    }
    return null;
  }

  private nextUuid(prefix: string): string {
    const tail = String(this.seq++).padStart(12, "0");
    return `${prefix}-0000-4000-8000-${tail}`;
  }

  auth = {
    getUser: async (jwt?: string) => {
      if (!jwt) {
        return {
          data: { user: null },
          error: { message: "Missing bearer token" },
        };
      }
      const user = this.authTokens.get(jwt) ?? null;
      if (!user) {
        return {
          data: { user: null },
          error: { message: "Invalid JWT" },
        };
      }
      return { data: { user }, error: null };
    },
  };

  async rpc(
    fn: string,
    args: Record<string, unknown> = {}
  ): Promise<DbResult<unknown>> {
    if (fn !== "consume_support_rate_limit" || this.rpcMissing) {
      return {
        data: null,
        error: { code: "PGRST202", message: "Function consume_support_rate_limit not found" },
      };
    }

    const bucketKey = String(args.p_bucket_key ?? "");
    const windowSec = Math.max(Number(args.p_window_seconds ?? 60), 1);
    const maxReq = Math.max(Number(args.p_max_requests ?? 25), 1);
    const nowMs = Date.now();
    const nowIso = new Date(nowMs).toISOString();

    const rows = this.tables.support_rate_limits;
    let row = rows.find((r) => r.bucket_key === bucketKey);
    if (!row) {
      row = { bucket_key: bucketKey, window_start: nowIso, request_count: 1 };
      rows.push(row);
      return {
        data: [{ allowed: true, current_count: 1, retry_after_seconds: 0 }],
        error: null,
      };
    }

    const startMs = Date.parse(String(row.window_start));
    if (startMs + windowSec * 1000 <= nowMs) {
      row.window_start = nowIso;
      row.request_count = 1;
      return {
        data: [{ allowed: true, current_count: 1, retry_after_seconds: 0 }],
        error: null,
      };
    }

    const count = Number(row.request_count);
    if (count >= maxReq) {
      const elapsedSec = (nowMs - startMs) / 1000;
      const retry = Math.max(1, Math.ceil(windowSec - elapsedSec));
      return {
        data: [{ allowed: false, current_count: count, retry_after_seconds: retry }],
        error: null,
      };
    }

    row.request_count = count + 1;
    return {
      data: [{ allowed: true, current_count: count + 1, retry_after_seconds: 0 }],
      error: null,
    };
  }

  from(table: string): DbTableClient {
    const db = this;

    const createBuilder = (
      mode: "select" | "insert" | "update" | "upsert",
      payload?: DbRow | DbRow[],
      options?: { onConflict?: string }
    ): DbFilterBuilder<DbRow[] | null> => {
      const filters: Array<(r: DbRow) => boolean> = [];
      let orderCol: string | null = null;
      let orderAsc = true;
      let limitVal: number | null = null;
      let expectSingle: "single" | "maybeSingle" | null = null;

      const execute = async (): Promise<DbResult<unknown>> => {
        const fault = db.consumeFault(table, mode);
        if (fault) {
          return { data: null, error: fault };
        }

        const rows = db.tables[table];
        if (!rows) {
          return { data: null, error: { message: `Unknown table ${table}` } };
        }

        if (mode === "select") {
          let matched = rows
            .filter((r) => filters.every((fn) => fn(r)))
            .map((r) => ({ ...r }));
          if (orderCol) {
            const col = orderCol;
            matched.sort((a, b) => {
              const av = String(a[col] ?? "");
              const bv = String(b[col] ?? "");
              return orderAsc ? av.localeCompare(bv) : bv.localeCompare(av);
            });
          }
          if (limitVal !== null) {
            matched = matched.slice(0, limitVal);
          }
          if (expectSingle === "single") {
            if (matched.length !== 1) {
              return { data: null, error: { code: "PGRST116", message: "Row not found" } };
            }
            return { data: matched[0], error: null };
          }
          if (expectSingle === "maybeSingle") {
            return { data: matched[0] ?? null, error: null };
          }
          return { data: matched, error: null };
        }

        if (mode === "insert") {
          const items = Array.isArray(payload) ? payload : [payload!];
          const inserted: DbRow[] = [];
          for (const rawItem of items) {
            const item: DbRow = { ...rawItem };
            if (table === "support_customer_sessions") {
              if (rows.some((r) => r.customer_id === item.customer_id)) {
                return {
                  data: null,
                  error: { code: "23505", message: "duplicate customer_id" },
                };
              }
            }
            if (table === "support_rate_limits") {
              if (rows.some((r) => r.bucket_key === item.bucket_key)) {
                return {
                  data: null,
                  error: { code: "23505", message: "duplicate bucket_key" },
                };
              }
            }
            if (table === "support_conversations") {
              if (
                rows.some(
                  (r) => r.client_creation_key === item.client_creation_key
                )
              ) {
                return {
                  data: null,
                  error: { code: "23505", message: "duplicate client_creation_key" },
                };
              }
              item.id = item.id ?? db.nextUuid("c0000000");
            }
            if (table === "support_messages") {
              if (
                rows.some(
                  (r) =>
                    r.conversation_id === item.conversation_id &&
                    r.client_message_id === item.client_message_id
                )
              ) {
                return {
                  data: null,
                  error: {
                    code: "23505",
                    message: "duplicate uq_support_messages_client_id",
                  },
                };
              }
              item.id = item.id ?? db.nextUuid("a0000000");
              item.read_at = item.read_at ?? null;
            }
            rows.push(item);
            inserted.push({ ...item });
          }
          if (expectSingle === "single") {
            return { data: inserted[0], error: null };
          }
          if (expectSingle === "maybeSingle") {
            return { data: inserted[0] ?? null, error: null };
          }
          return { data: inserted, error: null };
        }

        if (mode === "upsert") {
          const items = Array.isArray(payload) ? payload : [payload!];
          const conflictCols = (options?.onConflict ?? "")
            .split(",")
            .map((s) => s.trim())
            .filter(Boolean);
          const out: DbRow[] = [];
          for (const rawItem of items) {
            const existing =
              conflictCols.length > 0
                ? rows.find((r) =>
                    conflictCols.every((c) => r[c] === rawItem[c])
                  )
                : undefined;
            if (existing) {
              Object.assign(existing, rawItem);
              out.push({ ...existing });
            } else {
              const item: DbRow = { ...rawItem };
              if (table === "support_messages") {
                item.id = item.id ?? db.nextUuid("a0000000");
                item.read_at = item.read_at ?? null;
              }
              rows.push(item);
              out.push({ ...item });
            }
          }
          if (expectSingle === "single") {
            return { data: out[0], error: null };
          }
          if (expectSingle === "maybeSingle") {
            return { data: out[0] ?? null, error: null };
          }
          return { data: out, error: null };
        }

        // update
        const matched = rows.filter((r) => filters.every((fn) => fn(r)));
        for (const row of matched) {
          Object.assign(row, payload);
        }
        const copies = matched.map((r) => ({ ...r }));
        if (expectSingle === "single") {
          if (copies.length !== 1) {
            return { data: null, error: { code: "PGRST116", message: "Row not found" } };
          }
          return { data: copies[0], error: null };
        }
        if (expectSingle === "maybeSingle") {
          return { data: copies[0] ?? null, error: null };
        }
        return { data: copies, error: null };
      };

      const builder: DbFilterBuilder<DbRow[] | null> = {
        eq(col, val) {
          filters.push((r) => r[col] === val);
          return builder;
        },
        is(col, val) {
          filters.push((r) => (r[col] ?? null) === val);
          return builder;
        },
        gte(col, val) {
          filters.push((r) => String(r[col] ?? "") >= String(val));
          return builder;
        },
        order(col, opts) {
          orderCol = col;
          orderAsc = opts?.ascending !== false;
          return builder;
        },
        limit(count) {
          limitVal = count;
          return builder;
        },
        select() {
          return builder;
        },
        single() {
          expectSingle = "single";
          return execute() as PromiseLike<DbResult<DbRow | null>>;
        },
        maybeSingle() {
          expectSingle = "maybeSingle";
          return execute() as PromiseLike<DbResult<DbRow | null>>;
        },
        then<TResult1 = DbResult<DbRow[] | null>, TResult2 = never>(
          onfulfilled?:
            | ((value: DbResult<DbRow[] | null>) => TResult1 | PromiseLike<TResult1>)
            | null,
          onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null
        ): PromiseLike<TResult1 | TResult2> {
          return (execute() as Promise<DbResult<DbRow[] | null>>).then(
            onfulfilled,
            onrejected
          );
        },
      };

      return builder;
    };

    return {
      select: () => createBuilder("select"),
      insert: (v) => createBuilder("insert", v),
      update: (v) => createBuilder("update", v),
      upsert: (v, opts) => createBuilder("upsert", v, opts),
    };
  }
}

function seedAdmins(db: InMemorySupportDb) {
  db.authTokens.set("admin-jwt", {
    id: ADMIN_USER_ID,
    email: "owner@tak1.ir",
  });
  db.authTokens.set("normal-jwt", {
    id: NORMAL_USER_ID,
    email: "user@example.com",
  });
  db.authTokens.set("inactive-admin-jwt", {
    id: INACTIVE_ADMIN_ID,
    email: "oldadmin@tak1.ir",
  });

  db.tables.admin_users.push(
    {
      user_id: ADMIN_USER_ID,
      role: "super_admin",
      is_active: true,
      display_name: "پشتیبانی همراه تک۱",
    },
    {
      user_id: INACTIVE_ADMIN_ID,
      role: "support_admin",
      is_active: false,
      display_name: "مدیر غیرفعال",
    }
  );
}

describe("TAK1 Support Center Edge Functions Integration & Security", () => {
  it("enforces strict CORS across all 3 Edge Functions and never leaks wildcard *", async () => {
    const db = new InMemorySupportDb();

    // Disallowed browser origin rejected (even OPTIONS)
    const badPreflight = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "OPTIONS",
        headers: { origin: "https://attacker.example" },
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(badPreflight.status, 403);
    assert.equal(badPreflight.headers.get("access-control-allow-origin"), null);

    // Empty ALLOWED_WEB_ORIGINS rejects browser origins (no * fallback)
    const emptyCors = await handleSupportSessionRequest(
      new Request("https://fn.test/support-session", {
        method: "POST",
        headers: { origin: "https://admin.tak1.ir" },
      }),
      db,
      { sessionSecret: SESSION_SECRET, allowedWebOrigins: "" }
    );
    assert.equal(emptyCors.status, 403);
    assert.equal(emptyCors.headers.get("access-control-allow-origin"), null);

    // Allowed browser origin succeeds on OPTIONS & reflects exact origin
    const goodPreflight = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "OPTIONS",
        headers: { origin: "https://admin.tak1.ir" },
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(goodPreflight.status, 200);
    assert.equal(
      goodPreflight.headers.get("access-control-allow-origin"),
      "https://admin.tak1.ir"
    );
    assert.equal(goodPreflight.headers.get("vary"), "Origin");

    // Native Android OkHttp request without Origin header works without *
    const androidReq = await handleSupportMessagesRequest(
      new Request("https://fn.test/support-messages", { method: "GET" }),
      db,
      { sessionSecret: SESSION_SECRET, allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(androidReq.status, 401);
    assert.equal(androidReq.headers.get("access-control-allow-origin"), null);
  });

  it("handles support-session start, concurrency-safe idempotency, cross-customer isolation, and refresh", async () => {
    const db = new InMemorySupportDb();
    const body = {
      action: "start",
      customerId: CUSTOMER_A,
      customerSecret: SECRET_A,
      clientCreationKey: "conv-create-key-0001",
      clientMessageId: "first-msg-key-0001",
      fullName: "علی احمدی",
      contactPhone: "۰۹۱۲۳۴۵۶۷۸۹",
      shortProblem: "برنامه بعد از تغییر تم کرش می‌کند.",
    };

    // Fire 3 concurrent start requests with identical idempotency keys
    const concurrentStarts = await Promise.all([
      handleSupportSessionRequest(
        new Request("https://fn.test/support-session", {
          method: "POST",
          headers: { "content-type": "application/json", "x-forwarded-for": "1.2.3.4" },
          body: JSON.stringify(body),
        }),
        db,
        { sessionSecret: SESSION_SECRET, supabaseJwtSecret: RT_SECRET }
      ),
      handleSupportSessionRequest(
        new Request("https://fn.test/support-session", {
          method: "POST",
          headers: { "content-type": "application/json", "x-forwarded-for": "1.2.3.4" },
          body: JSON.stringify(body),
        }),
        db,
        { sessionSecret: SESSION_SECRET, supabaseJwtSecret: RT_SECRET }
      ),
      handleSupportSessionRequest(
        new Request("https://fn.test/support-session", {
          method: "POST",
          headers: { "content-type": "application/json", "x-forwarded-for": "1.2.3.4" },
          body: JSON.stringify(body),
        }),
        db,
        { sessionSecret: SESSION_SECRET, supabaseJwtSecret: RT_SECRET }
      ),
    ]);

    for (const res of concurrentStarts) {
      assert.ok(res.status === 200 || res.status === 201);
      const json = (await res.json()) as Record<string, unknown>;
      assert.equal(typeof json.sessionToken, "string");
      assert.equal(typeof json.realtimeJwt, "string");
      assert.equal(json.expiresInSeconds, 7200);
    }

    assert.equal(db.tables.support_customer_sessions.length, 1);
    assert.equal(db.tables.support_conversations.length, 1);
    assert.equal(db.tables.support_messages.length, 1);

    const convId = String(db.tables.support_conversations[0].id);

    // Wrong secret for CUSTOMER_A is rejected with 403
    const wrongSecretRes = await handleSupportSessionRequest(
      new Request("https://fn.test/support-session", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          action: "refresh",
          customerId: CUSTOMER_A,
          customerSecret: "wrong-secret-token-with-at-least-32-characters",
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(wrongSecretRes.status, 403);

    // Another customer cannot hijack existing clientCreationKey
    const hijackRes = await handleSupportSessionRequest(
      new Request("https://fn.test/support-session", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          ...body,
          customerId: CUSTOMER_B,
          customerSecret: SECRET_B,
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(hijackRes.status, 403);

    // Valid refresh returns conversations & messages
    const refreshRes = await handleSupportSessionRequest(
      new Request("https://fn.test/support-session", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          action: "refresh",
          customerId: CUSTOMER_A,
          customerSecret: SECRET_A,
          conversationId: convId,
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(refreshRes.status, 200);
    const refreshJson = (await refreshRes.json()) as {
      conversations: DbRow[];
      messages: DbRow[];
    };
    assert.equal(refreshJson.conversations.length, 1);
    assert.equal(refreshJson.messages.length, 1);
  });

  it("enforces atomic rate limits under parallel requests (RPC + CAS fallback)", async () => {
    const db = new InMemorySupportDb();
    // Pre-register customer A
    await handleSupportSessionRequest(
      new Request("https://fn.test/support-session", {
        method: "POST",
        headers: { "content-type": "application/json", "x-forwarded-for": "9.9.9.9" },
        body: JSON.stringify({
          action: "start",
          customerId: CUSTOMER_A,
          customerSecret: SECRET_A,
          clientCreationKey: "rate-test-conv-0001",
          clientMessageId: "rate-test-msg-0001",
          fullName: "مهدی کریمی",
          contactPhone: "09121112233",
          shortProblem: "تست محدودیت نرخ درخواست هم‌زمان",
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );

    // Clear rate limits and send 30 concurrent refreshes (limit is 25/60s)
    db.tables.support_rate_limits = [];
    const results = await Promise.all(
      Array.from({ length: 30 }, () =>
        handleSupportSessionRequest(
          new Request("https://fn.test/support-session", {
            method: "POST",
            headers: { "content-type": "application/json", "x-forwarded-for": "9.9.9.9" },
            body: JSON.stringify({
              action: "refresh",
              customerId: CUSTOMER_A,
              customerSecret: SECRET_A,
            }),
          }),
          db,
          { sessionSecret: SESSION_SECRET }
        )
      )
    );
    const okCount = results.filter((r) => r.status === 200).length;
    const limited = results.filter((r) => r.status === 429);
    assert.equal(okCount, 25);
    assert.equal(limited.length, 5);
    assert.ok(Number(limited[0].headers.get("retry-after")) >= 1);

    // Also test CAS fallback when RPC is missing
    db.rpcMissing = true;
    db.tables.support_rate_limits = [];
    const casResults = await Promise.all(
      Array.from({ length: 27 }, () =>
        handleSupportSessionRequest(
          new Request("https://fn.test/support-session", {
            method: "POST",
            headers: { "content-type": "application/json", "x-forwarded-for": "8.8.8.8" },
            body: JSON.stringify({
              action: "refresh",
              customerId: CUSTOMER_A,
              customerSecret: SECRET_A,
            }),
          }),
          db,
          { sessionSecret: SESSION_SECRET }
        )
      )
    );
    assert.equal(casResults.filter((r) => r.status === 200).length, 25);
    assert.equal(casResults.filter((r) => r.status === 429).length, 2);
  });

  it("blocks closed conversations for BOTH customer and admin, verifies RBAC, and checks DB errors", async () => {
    const db = new InMemorySupportDb();
    seedAdmins(db);

    const startRes = await handleSupportSessionRequest(
      new Request("https://fn.test/support-session", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          action: "start",
          customerId: CUSTOMER_A,
          customerSecret: SECRET_A,
          clientCreationKey: "conv-closed-test-0001",
          clientMessageId: "msg-closed-init-0001",
          fullName: "زهرا موسوی",
          contactPhone: "09351234567",
          shortProblem: "اعلان یادآورها با تاخیر می‌آید.",
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    const startJson = (await startRes.json()) as {
      sessionToken: string;
      conversation: { id: string };
    };
    const convId = startJson.conversation.id;
    const customerAToken = startJson.sessionToken;

    const now = Math.floor(Date.now() / 1000);
    const customerBToken = await signHs256Jwt(
      {
        customerId: CUSTOMER_B,
        scope: "support_customer",
        iat: now,
        exp: now + 3600,
      },
      SESSION_SECRET
    );
    const expiredToken = await signHs256Jwt(
      {
        customerId: CUSTOMER_A,
        scope: "support_customer",
        iat: now - 7200,
        exp: now - 60,
      },
      SESSION_SECRET
    );

    // 1. Expired customer token -> 401
    const expiredRes = await handleSupportMessagesRequest(
      new Request(`https://fn.test/support-messages?conversationId=${convId}`, {
        method: "GET",
        headers: { authorization: `Bearer ${expiredToken}` },
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(expiredRes.status, 401);

    // 2. Customer B accessing Customer A conversation -> 403
    const crossCustomerGet = await handleSupportMessagesRequest(
      new Request(`https://fn.test/support-messages?conversationId=${convId}`, {
        method: "GET",
        headers: { authorization: `Bearer ${customerBToken}` },
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(crossCustomerGet.status, 403);

    // 3. Non-admin Auth user & inactive admin -> 403 on admin-support
    const nonAdminRes = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer normal-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "reply",
          conversationId: convId,
          messageText: "تلاش غیرمجاز",
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(nonAdminRes.status, 403);

    const inactiveAdminRes = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer inactive-admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "mark_read",
          conversationId: convId,
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(inactiveAdminRes.status, 403);

    // 4. Customer idempotent follow-up send (same clientMessageId twice -> 1 message row)
    const msgPayload = {
      action: "send",
      conversationId: convId,
      messageText: "مدل گوشی من شیائومی است.",
      clientMessageId: "cust-followup-0001",
    };
    const send1 = await handleSupportMessagesRequest(
      new Request("https://fn.test/support-messages", {
        method: "POST",
        headers: {
          authorization: `Bearer ${customerAToken}`,
          "content-type": "application/json",
        },
        body: JSON.stringify(msgPayload),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(send1.status, 201);

    const send2 = await handleSupportMessagesRequest(
      new Request("https://fn.test/support-messages", {
        method: "POST",
        headers: {
          authorization: `Bearer ${customerAToken}`,
          "content-type": "application/json",
        },
        body: JSON.stringify(msgPayload),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(send2.status, 200);
    assert.equal(db.tables.support_messages.length, 2);

    // 5. Active admin closes the conversation
    const closeRes = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "update_status",
          conversationId: convId,
          status: "closed",
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(closeRes.status, 200);

    // 6. Both Customer AND Admin are blocked (409) from sending messages while closed
    const customerSendClosed = await handleSupportMessagesRequest(
      new Request("https://fn.test/support-messages", {
        method: "POST",
        headers: {
          authorization: `Bearer ${customerAToken}`,
          "content-type": "application/json",
        },
        body: JSON.stringify({
          action: "send",
          conversationId: convId,
          messageText: "پیام در گفتگوی بسته",
          clientMessageId: "cust-closed-0001",
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(customerSendClosed.status, 409);

    const adminReplyClosed = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "reply",
          conversationId: convId,
          messageText: "پاسخ مدیر در گفتگوی بسته",
          clientMessageId: "admin-closed-0001",
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(adminReplyClosed.status, 409);
    assert.equal(db.tables.support_messages.length, 2);

    // 7. Reopening restores admin ability to reply
    const reopenRes = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "update_status",
          conversationId: convId,
          status: "in_progress",
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(reopenRes.status, 200);

    const adminReplyOpen = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "reply",
          conversationId: convId,
          messageText: "لطفاً به نسخه جدید به‌روزرسانی کنید.",
          clientMessageId: "admin-open-reply-0001",
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(adminReplyOpen.status, 201);
    assert.equal(db.tables.support_messages.length, 3);

    // 8. Database errors are never silently swallowed
    db.nextFault = {
      table: "support_push_tokens",
      op: "upsert",
      error: { message: "simulated push token db outage" },
    };
    const pushErrRes = await handleSupportMessagesRequest(
      new Request("https://fn.test/support-messages", {
        method: "POST",
        headers: {
          authorization: `Bearer ${customerAToken}`,
          "content-type": "application/json",
        },
        body: JSON.stringify({
          action: "register_push_token",
          fcmToken: "fcm-device-token-0123456789abcdef",
        }),
      }),
      db,
      { sessionSecret: SESSION_SECRET }
    );
    assert.equal(pushErrRes.status, 500);

    db.nextFault = {
      table: "support_messages",
      op: "update",
      error: { message: "simulated mark_read outage" },
    };
    const markErrRes = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "mark_read",
          conversationId: convId,
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(markErrRes.status, 500);

    // 9. Missing conversation returns 404 for admin
    const missingConvRes = await handleAdminSupportRequest(
      new Request("https://fn.test/admin-support", {
        method: "POST",
        headers: {
          authorization: "Bearer admin-jwt",
          "content-type": "application/json",
          origin: "https://admin.tak1.ir",
        },
        body: JSON.stringify({
          action: "mark_read",
          conversationId: "99999999-9999-4999-8999-999999999999",
        }),
      }),
      db,
      { allowedWebOrigins: ALLOWED_ORIGINS }
    );
    assert.equal(missingConvRes.status, 404);
  });
});
