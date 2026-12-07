import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { createHash, generateKeyPairSync, sign } from "node:crypto";
import type { SupabaseClient } from "@supabase/supabase-js";
import type { NextRequest } from "next/server";
import {
  ADMIN_SESSION_COOKIE_NAME,
  ADMIN_SESSION_TTL_SECONDS,
  sha256Hex,
  signAdminSessionCookieValue,
  verifyAdminSessionCookieValue,
} from "../admin/session-token.ts";
import {
  buildAdminSessionCookieOptions,
  resolveWebAuthnRpConfig,
  verifySameOriginMutation,
} from "../admin/request-security.ts";
import {
  authorizeGoogleOAuthAdminAndCreateSession,
  createPersistentAdminSession,
  inspectAdminLoginStatusWithClient,
  resolveBootstrapAdminUser,
  verifyAdminSessionCookieAgainstDb,
} from "../admin/auth-service.ts";
import {
  authorizePasskeyRegistration,
  beginPasskeyAuthentication,
  beginPasskeyRegistration,
  completePasskeyAuthentication,
  completePasskeyRegistration,
} from "../admin/passkey-service.ts";

const ADMIN_ID = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
const INACTIVE_ADMIN_ID = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";
const NON_ADMIN_ID = "cccccccc-cccc-4ccc-8ccc-cccccccccccc";
const RP_ID = "tak1-support.onrender.com";
const RP_ORIGIN = `https://${RP_ID}`;

type Row = Record<string, unknown>;

class MockAdminSupabase {
  tables: Record<string, Row[]> = {
    admin_users: [],
    admin_passkeys: [],
    admin_webauthn_challenges: [],
    admin_sessions: [],
  };
  authUsers = new Map<string, { id: string; email: string }>();
  rateMap = new Map<string, number>();

  auth = {
    admin: {
      getUserById: async (uid: string) => {
        const user = this.authUsers.get(uid) ?? null;
        if (!user) {
          return { data: { user: null }, error: { message: "User not found" } };
        }
        return { data: { user }, error: null };
      },
    },
  };

  async rpc(fn: string, args: Record<string, unknown>) {
    if (fn === "consume_support_rate_limit") {
      const key = String(args.p_bucket_key ?? "");
      const max = Number(args.p_max_requests ?? 20);
      const next = (this.rateMap.get(key) ?? 0) + 1;
      this.rateMap.set(key, next);
      return {
        data: [
          {
            allowed: next <= max,
            current_count: Math.min(next, max),
            retry_after_seconds: next > max ? 60 : 0,
          },
        ],
        error: null,
      };
    }
    return { data: null, error: { code: "PGRST202", message: "missing" } };
  }

  from(table: string) {
    const db = this;

    const buildQuery = (
      mode: "select" | "insert" | "update" | "delete",
      payload?: Row,
      selectOptions?: { count?: string; head?: boolean }
    ) => {
      const filters: Array<(r: Row) => boolean> = [];
      let orderCol: string | null = null;
      let orderAsc = true;
      let rowLimit: number | null = null;
      let singleMode: "single" | "maybeSingle" | null = null;

      const exec = async (): Promise<{
        data: unknown;
        count?: number | null;
        error: { code?: string; message: string } | null;
      }> => {
        const rows = db.tables[table];
        if (!rows) {
          return {
            data: null,
            error: {
              code: "PGRST205",
              message: `Could not find the table 'public.${table}' in the schema cache`,
            },
          };
        }

        if (mode === "select") {
          let matched = rows
            .filter((r) => filters.every((f) => f(r)))
            .map((r) => ({ ...r }));
          if (orderCol) {
            const c = orderCol;
            matched.sort((a, b) => {
              const av = String(a[c] ?? "");
              const bv = String(b[c] ?? "");
              return orderAsc ? av.localeCompare(bv) : bv.localeCompare(av);
            });
          }
          if (rowLimit !== null) {
            matched = matched.slice(0, rowLimit);
          }
          if (selectOptions?.head) {
            return { data: null, count: matched.length, error: null };
          }
          if (singleMode === "single") {
            return matched.length === 1
              ? { data: matched[0], error: null }
              : { data: null, error: { code: "PGRST116", message: "Not found" } };
          }
          if (singleMode === "maybeSingle") {
            return { data: matched[0] ?? null, error: null };
          }
          return { data: matched, count: matched.length, error: null };
        }

        if (mode === "insert") {
          const row = { ...(payload ?? {}) };
          if (table === "admin_passkeys") {
            if (rows.some((r) => r.credential_id === row.credential_id)) {
              return {
                data: null,
                error: { code: "23505", message: "duplicate credential_id" },
              };
            }
          }
          rows.push(row);
          return { data: [row], error: null };
        }

        if (mode === "update") {
          const matched = rows.filter((r) => filters.every((f) => f(r)));
          for (const row of matched) {
            Object.assign(row, payload);
          }
          if (singleMode === "maybeSingle") {
            return { data: matched[0] ? { ...matched[0] } : null, error: null };
          }
          if (singleMode === "single") {
            return matched.length === 1
              ? { data: { ...matched[0] }, error: null }
              : { data: null, error: { code: "PGRST116", message: "Not found" } };
          }
          return { data: matched.map((r) => ({ ...r })), error: null };
        }

        // delete
        const remaining = rows.filter((r) => !filters.every((f) => f(r)));
        db.tables[table] = remaining;
        return { data: null, error: null };
      };

      const builder = {
        eq(col: string, val: unknown) {
          filters.push((r) => r[col] === val);
          return builder;
        },
        in(col: string, vals: unknown[]) {
          filters.push((r) => vals.includes(r[col]));
          return builder;
        },
        is(col: string, val: unknown) {
          filters.push((r) => (r[col] ?? null) === val);
          return builder;
        },
        gt(col: string, val: string) {
          filters.push((r) => String(r[col] ?? "") > val);
          return builder;
        },
        order(col: string, opts?: { ascending?: boolean }) {
          orderCol = col;
          orderAsc = opts?.ascending !== false;
          return builder;
        },
        limit(n: number) {
          rowLimit = n;
          return builder;
        },
        select(_cols?: string, opts?: { count?: string; head?: boolean }) {
          if (opts) selectOptions = opts;
          return builder;
        },
        single() {
          singleMode = "single";
          return exec();
        },
        maybeSingle() {
          singleMode = "maybeSingle";
          return exec();
        },
        then(
          onfulfilled?: ((value: unknown) => unknown) | null,
          onrejected?: ((reason: unknown) => unknown) | null
        ) {
          return exec().then(onfulfilled ?? undefined, onrejected ?? undefined);
        },
      };

      return builder;
    };

    return {
      select: (_cols?: string, opts?: { count?: string; head?: boolean }) =>
        buildQuery("select", undefined, opts),
      insert: (v: Row) => buildQuery("insert", v),
      update: (v: Row) => buildQuery("update", v),
      delete: () => buildQuery("delete"),
    };
  }
}

function encodeEc2P256CoseKey(x: Buffer, y: Buffer): string {
  const header = Buffer.from([
    0xa5, // map(5)
    0x01, 0x02, // 1: EC2
    0x03, 0x26, // 3: ES256 (-7)
    0x20, 0x01, // -1: P-256 (1)
    0x21, 0x58, 0x20, // -2: bytes(32)
  ]);
  const yPrefix = Buffer.from([0x22, 0x58, 0x20]); // -3: bytes(32)
  return Buffer.concat([header, x, yPrefix, y]).toString("base64url");
}

function seedAdminFixtures(mock: MockAdminSupabase) {
  mock.authUsers.set(ADMIN_ID, { id: ADMIN_ID, email: "owner@tak1.ir" });
  mock.authUsers.set(INACTIVE_ADMIN_ID, {
    id: INACTIVE_ADMIN_ID,
    email: "disabled@tak1.ir",
  });
  mock.authUsers.set(NON_ADMIN_ID, {
    id: NON_ADMIN_ID,
    email: "random@example.com",
  });

  mock.tables.admin_users.push(
    {
      user_id: ADMIN_ID,
      role: "super_admin",
      is_active: true,
      display_name: "پشتیبانی همراه تک۱",
      created_at: "2026-12-07T08:00:00.000Z",
    },
    {
      user_id: INACTIVE_ADMIN_ID,
      role: "support_admin",
      is_active: false,
      display_name: "مدیر غیرفعال",
      created_at: "2026-12-07T09:00:00.000Z",
    }
  );
}

describe("Passwordless WebAuthn Passkey & Persistent Cookie Session Security", () => {
  it("signs and verifies HttpOnly session cookies and rejects tampering or expiry", async () => {
    const secret = "test-admin-session-secret-with-32-plus-characters";
    const now = 1_765_000_000;
    const token = await signAdminSessionCookieValue(
      {
        sid: "11111111-1111-4111-8111-111111111111",
        uid: ADMIN_ID,
        iat: now,
        exp: now + 3600,
      },
      secret
    );

    const valid = await verifyAdminSessionCookieValue(token, secret, now + 100);
    assert.ok(valid);
    assert.equal(valid?.uid, ADMIN_ID);

    // Expired
    const expired = await verifyAdminSessionCookieValue(token, secret, now + 3601);
    assert.equal(expired, null);

    // Tampered
    const tampered = token.slice(0, -4) + "ZZZZ";
    assert.equal(
      await verifyAdminSessionCookieValue(tampered, secret, now + 100),
      null
    );

    // Wrong secret
    assert.equal(
      await verifyAdminSessionCookieValue(token, "wrong-secret-value-000000", now + 100),
      null
    );
  });

  it("enforces HttpOnly, Secure, SameSite cookies and CSRF origin checks behind Render proxy", () => {
    const req = {
      headers: new Headers({
        host: "internal:10000",
        "x-forwarded-host": RP_ID,
        "x-forwarded-proto": "https",
        origin: RP_ORIGIN,
      }),
      nextUrl: {
        protocol: "http:",
        host: "localhost:10000",
      },
    } as unknown as NextRequest;

    const rp = resolveWebAuthnRpConfig(req);
    assert.equal(rp.rpID, RP_ID);
    assert.equal(rp.expectedOrigin, RP_ORIGIN);
    assert.equal(verifySameOriginMutation(req), true);

    const cookieOpts = buildAdminSessionCookieOptions(req, ADMIN_SESSION_TTL_SECONDS);
    assert.equal(cookieOpts.httpOnly, true);
    assert.equal(cookieOpts.secure, true);
    assert.equal(cookieOpts.sameSite, "lax");
    assert.equal(cookieOpts.maxAge, ADMIN_SESSION_TTL_SECONDS);

    // Cross-site forged origin is rejected
    const csrfReq = {
      headers: new Headers({
        "x-forwarded-host": RP_ID,
        "x-forwarded-proto": "https",
        origin: "https://evil.example",
      }),
      nextUrl: {
        protocol: "https:",
        host: RP_ID,
      },
    } as unknown as NextRequest;
    assert.equal(verifySameOriginMutation(csrfReq), false);
  });

  it("persists admin sessions across requests and rejects expired, revoked, inactive, or non-admin users", async () => {
    const mock = new MockAdminSupabase();
    seedAdminFixtures(mock);
    const client = mock as unknown as SupabaseClient;

    const created = await createPersistentAdminSession(
      client,
      ADMIN_ID,
      "TestBrowser/1.0"
    );
    assert.equal(mock.tables.admin_sessions.length, 1);

    // Valid active session & active admin succeeds
    const okCheck = await verifyAdminSessionCookieAgainstDb(
      created.cookieValue,
      client
    );
    assert.equal(okCheck.ok, true);
    if (okCheck.ok) {
      assert.equal(okCheck.admin.userId, ADMIN_ID);
      assert.equal(okCheck.admin.role, "super_admin");
    }

    // Deactivating administrator immediately blocks access (403 + clearCookie)
    mock.tables.admin_users[0].is_active = false;
    const deactivatedCheck = await verifyAdminSessionCookieAgainstDb(
      created.cookieValue,
      client
    );
    assert.equal(deactivatedCheck.ok, false);
    if (!deactivatedCheck.ok) {
      assert.equal(deactivatedCheck.status, 403);
      assert.equal(deactivatedCheck.clearCookie, true);
    }
    mock.tables.admin_users[0].is_active = true;

    // Revoking session blocks reuse (401 + clearCookie)
    mock.tables.admin_sessions[0].revoked_at = new Date().toISOString();
    const revokedCheck = await verifyAdminSessionCookieAgainstDb(
      created.cookieValue,
      client
    );
    assert.equal(revokedCheck.ok, false);
    if (!revokedCheck.ok) {
      assert.equal(revokedCheck.status, 401);
      assert.equal(revokedCheck.clearCookie, true);
    }

    // Non-admin user cannot hold a session even if token signed
    const fakeAdminSess = await createPersistentAdminSession(
      client,
      NON_ADMIN_ID,
      "TestBrowser/1.0"
    );
    const nonAdminCheck = await verifyAdminSessionCookieAgainstDb(
      fakeAdminSess.cookieValue,
      client
    );
    assert.equal(nonAdminCheck.ok, false);
    if (!nonAdminCheck.ok) {
      assert.equal(nonAdminCheck.status, 403);
    }

    // Sliding renewal triggers when less than 15 days remain
    const fresh = await createPersistentAdminSession(
      client,
      ADMIN_ID,
      "TestBrowser/1.0",
      Date.now()
    );
    const twentyDaysLaterMs = Date.now() + 20 * 24 * 60 * 60 * 1000;
    const expRow = mock.tables.admin_sessions.find(
      (s) => s.id === fresh.sessionId
    )!;
    // Set token hash check valid at +20 days (still <30 days, <15 days left)
    const renewed = await verifyAdminSessionCookieAgainstDb(
      fresh.cookieValue,
      client,
      twentyDaysLaterMs
    );
    assert.equal(renewed.ok, true);
    if (renewed.ok) {
      assert.ok(renewed.refreshedCookie);
      assert.notEqual(expRow.token_hash, await sha256Hex(fresh.cookieValue));
    }
  });

  it("gates initial Passkey enrollment behind setup secret, locks once enrolled, and verifies real WebAuthn P-256 login", async () => {
    const mock = new MockAdminSupabase();
    seedAdminFixtures(mock);
    const client = mock as unknown as SupabaseClient;
    const setupSecret = "tak1-one-time-bootstrap-secret-999";

    const beforeStatus = await inspectAdminLoginStatusWithClient(client);
    assert.equal(beforeStatus.hasActiveAdmin, true);
    assert.equal(beforeStatus.hasEnrolledPasskey, false);

    // Wrong setup code rejected
    const badBootstrap = await authorizePasskeyRegistration({
      supabaseAdmin: client,
      setupCode: "wrong-code",
      configuredSetupSecret: setupSecret,
    });
    assert.equal(badBootstrap.ok, false);
    if (!badBootstrap.ok) {
      assert.equal(badBootstrap.status, 403);
    }

    // Valid setup code authorized when 0 passkeys exist
    const goodBootstrap = await authorizePasskeyRegistration({
      supabaseAdmin: client,
      setupCode: setupSecret,
      configuredSetupSecret: setupSecret,
    });
    assert.equal(goodBootstrap.ok, true);

    const bootstrapUser = await resolveBootstrapAdminUser(client);
    assert.equal(bootstrapUser.ok, true);

    const rp = {
      rpID: RP_ID,
      rpName: "مرکز پشتیبانی همراه تک۱",
      expectedOrigin: RP_ORIGIN,
    };

    if (goodBootstrap.ok) {
      const regOpts = await beginPasskeyRegistration({
        supabaseAdmin: client,
        rp,
        authz: goodBootstrap.authz,
      });
      assert.ok(regOpts.challengeId);
      assert.equal(regOpts.options.rp.id, RP_ID);
      assert.equal(mock.tables.admin_webauthn_challenges.length, 1);

      // Expired/missing challenge fails cleanly
      const badComplete = await completePasskeyRegistration({
        supabaseAdmin: client,
        rp,
        authz: goodBootstrap.authz,
        challengeId: "99999999-9999-4999-8999-999999999999",
        attestationResponse: {} as never,
        deviceLabel: "Test",
        userAgent: "Test",
      });
      assert.equal(badComplete.ok, false);
    }

    // Seed an enrolled P-256 Passkey for ADMIN_ID (simulating verified device passkey)
    const { privateKey, publicKey } = generateKeyPairSync("ec", {
      namedCurve: "P-256",
    });
    const jwk = publicKey.export({ format: "jwk" }) as { x: string; y: string };
    const cosePubKey = encodeEc2P256CoseKey(
      Buffer.from(jwk.x, "base64url"),
      Buffer.from(jwk.y, "base64url")
    );
    const credId = Buffer.from("tak1-admin-passkey-cred-01").toString(
      "base64url"
    );

    mock.tables.admin_passkeys.push({
      id: "dddddddd-dddd-4ddd-8ddd-dddddddddddd",
      user_id: ADMIN_ID,
      credential_id: credId,
      public_key: cosePubKey,
      counter: 0,
      transports: ["internal"],
      device_type: "multiDevice",
      backed_up: true,
      label: "مک‌بوک مدیر",
      created_at: new Date().toISOString(),
    });

    // Public initial bootstrap is now PERMANENTLY LOCKED even with valid setupCode
    const lockedBootstrap = await authorizePasskeyRegistration({
      supabaseAdmin: client,
      setupCode: setupSecret,
      configuredSetupSecret: setupSecret,
    });
    assert.equal(lockedBootstrap.ok, false);
    if (!lockedBootstrap.ok) {
      assert.equal(lockedBootstrap.status, 403);
    }

    // Begin passwordless authentication
    const authOpts = await beginPasskeyAuthentication({
      supabaseAdmin: client,
      rp,
    });
    assert.equal(authOpts.ok, true);
    if (!authOpts.ok) return;

    // Sign real WebAuthn P-256 assertion
    const clientDataJSON = Buffer.from(
      JSON.stringify({
        type: "webauthn.get",
        challenge: authOpts.options.challenge,
        origin: RP_ORIGIN,
        crossOrigin: false,
      })
    );
    const rpIdHash = createHash("sha256").update(RP_ID).digest();
    const flags = Buffer.from([0x05]); // User Present (0x01) + User Verified (0x04)
    const counterBuf = Buffer.alloc(4);
    counterBuf.writeUInt32BE(1, 0);
    const authenticatorData = Buffer.concat([rpIdHash, flags, counterBuf]);
    const clientDataHash = createHash("sha256").update(clientDataJSON).digest();
    const signature = sign(
      "sha256",
      Buffer.concat([authenticatorData, clientDataHash]),
      privateKey
    );

    const assertionResponse = {
      id: credId,
      rawId: credId,
      type: "public-key" as const,
      response: {
        clientDataJSON: clientDataJSON.toString("base64url"),
        authenticatorData: authenticatorData.toString("base64url"),
        signature: signature.toString("base64url"),
        userHandle: Buffer.from(ADMIN_ID).toString("base64url"),
      },
      clientExtensionResults: {},
      authenticatorAttachment: "platform" as const,
    };

    const verifyAuth = await completePasskeyAuthentication({
      supabaseAdmin: client,
      rp,
      challengeId: authOpts.challengeId,
      assertionResponse,
      userAgent: "Chrome/132",
    });
    assert.equal(
      verifyAuth.ok,
      true,
      verifyAuth.ok ? "" : `verifyAuth failed (${verifyAuth.status}): ${verifyAuth.error}`
    );
    if (verifyAuth.ok) {
      assert.equal(verifyAuth.userId, ADMIN_ID);
      assert.ok(verifyAuth.session.cookieValue.length > 20);
      assert.equal(mock.tables.admin_passkeys[0].counter, 1);

      // Replaying the same challenge MUST fail
      const replay = await completePasskeyAuthentication({
        supabaseAdmin: client,
        rp,
        challengeId: authOpts.challengeId,
        assertionResponse,
        userAgent: "Chrome/132",
      });
      assert.equal(replay.ok, false);
      if (!replay.ok) {
        assert.equal(replay.status, 401);
      }

      // Session issued by Passkey login passes DB check
      const sessCheck = await verifyAdminSessionCookieAgainstDb(
        verifyAuth.session.cookieValue,
        client
      );
      assert.equal(sessCheck.ok, true);
      assert.ok(ADMIN_SESSION_COOKIE_NAME);

      // Authenticated admin can enroll a second device Passkey
      const addDeviceAuthz = await authorizePasskeyRegistration({
        supabaseAdmin: client,
        sessionCookieValue: verifyAuth.session.cookieValue,
      });
      assert.equal(addDeviceAuthz.ok, true);
      if (addDeviceAuthz.ok) {
        assert.equal(addDeviceAuthz.authz.mode, "authenticated_admin");
      }
    }

    // Inactive administrator's passkey login is rejected with 403
    mock.tables.admin_users[0].is_active = false;
    const authOpts2 = await beginPasskeyAuthentication({
      supabaseAdmin: client,
      rp,
    });
    // Because activeIds is empty when only admin is disabled, beginPasskeyAuthentication returns 404
    assert.equal(authOpts2.ok, false);
  });

  it("supports zero-secret one-tap first-run Passkey claim when setup secret is unset, and detects missing migration", async () => {
    const mock = new MockAdminSupabase();
    seedAdminFixtures(mock);
    const client = mock as unknown as SupabaseClient;

    // Missing admin_passkeys table surfaces migrationRequired=true cleanly
    const missingMock = new MockAdminSupabase();
    seedAdminFixtures(missingMock);
    delete (missingMock.tables as Record<string, unknown>).admin_passkeys;
    const missingStatus = await inspectAdminLoginStatusWithClient(
      missingMock as unknown as SupabaseClient
    );
    assert.equal(missingStatus.migrationRequired, true);
    assert.equal(missingStatus.schemaErrorCode, "PGRST205");

    // When ADMIN_PASSKEY_SETUP_SECRET is unset (""), initial Passkey claim needs zero setup code
    const prevSecret = process.env.ADMIN_PASSKEY_SETUP_SECRET;
    process.env.ADMIN_PASSKEY_SETUP_SECRET = "";
    try {
      const zeroCodeAuthz = await authorizePasskeyRegistration({
        supabaseAdmin: client,
        configuredSetupSecret: "",
      });
      assert.equal(zeroCodeAuthz.ok, true);
      if (zeroCodeAuthz.ok) {
        assert.equal(zeroCodeAuthz.authz.mode, "initial_bootstrap");
        assert.equal(zeroCodeAuthz.authz.userId, ADMIN_ID);
      }

      // Once a Passkey exists, unauthenticated registration is permanently locked even without setup secret
      mock.tables.admin_passkeys.push({
        id: "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee",
        user_id: ADMIN_ID,
        credential_id: "cred-1",
        public_key: "pk-1",
        counter: 0,
        transports: ["internal"],
        label: "Primary",
      });
      const lockedAfterClaim = await authorizePasskeyRegistration({
        supabaseAdmin: client,
        configuredSetupSecret: "",
      });
      assert.equal(lockedAfterClaim.ok, false);
      if (!lockedAfterClaim.ok) {
        assert.equal(lockedAfterClaim.status, 403);
      }
    } finally {
      if (prevSecret === undefined) {
        delete process.env.ADMIN_PASSKEY_SETUP_SECRET;
      } else {
        process.env.ADMIN_PASSKEY_SETUP_SECRET = prevSecret;
      }
    }
  });

  it("authorizes active admin_users via Google OAuth and blocks non-admin or inactive accounts", async () => {
    const mock = new MockAdminSupabase();
    seedAdminFixtures(mock);
    const client = mock as unknown as SupabaseClient;

    // Active admin succeeds and receives persistent HttpOnly session
    const okOAuth = await authorizeGoogleOAuthAdminAndCreateSession(
      client,
      ADMIN_ID,
      "Chrome/132"
    );
    assert.equal(okOAuth.ok, true);
    if (okOAuth.ok) {
      const verified = await verifyAdminSessionCookieAgainstDb(
        okOAuth.session.cookieValue,
        client
      );
      assert.equal(verified.ok, true);
    }

    // Inactive admin blocked
    const inactiveOAuth = await authorizeGoogleOAuthAdminAndCreateSession(
      client,
      INACTIVE_ADMIN_ID,
      "Chrome/132"
    );
    assert.equal(inactiveOAuth.ok, false);
    if (!inactiveOAuth.ok) {
      assert.equal(inactiveOAuth.reason, "not_admin");
    }

    // Non-admin user blocked
    const nonAdminOAuth = await authorizeGoogleOAuthAdminAndCreateSession(
      client,
      NON_ADMIN_ID,
      "Chrome/132"
    );
    assert.equal(nonAdminOAuth.ok, false);
    if (!nonAdminOAuth.ok) {
      assert.equal(nonAdminOAuth.reason, "not_admin");
    }
  });
});
