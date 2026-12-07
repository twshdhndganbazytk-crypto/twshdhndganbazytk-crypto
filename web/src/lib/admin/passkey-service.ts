import {
  generateAuthenticationOptions,
  generateRegistrationOptions,
  verifyAuthenticationResponse,
  verifyRegistrationResponse,
  type AuthenticationResponseJSON,
  type AuthenticatorTransport,
  type RegistrationResponseJSON,
} from "@simplewebauthn/server";
import type { SupabaseClient } from "@supabase/supabase-js";
import type { WebAuthnRpConfig } from "./request-security.ts";
import {
  createPersistentAdminSession,
  resolveBootstrapAdminUser,
  verifyAdminSessionCookieAgainstDb,
} from "./auth-service.ts";
import { isValidUuid, timingSafeEqualStrings } from "./session-token.ts";

export interface PasskeyAuthzResult {
  mode: "authenticated_admin" | "initial_bootstrap";
  userId: string;
  email: string;
  displayName: string;
}

const VALID_TRANSPORTS = new Set<string>([
  "ble",
  "cable",
  "hybrid",
  "internal",
  "nfc",
  "smart-card",
  "usb",
]);

function normalizeTransports(
  raw: unknown
): AuthenticatorTransport[] | undefined {
  if (!Array.isArray(raw)) return undefined;
  const list = raw
    .map((item) => String(item).trim())
    .filter((t) => VALID_TRANSPORTS.has(t)) as AuthenticatorTransport[];
  return list.length > 0 ? list : undefined;
}

export function sanitizePasskeyLabel(raw: unknown): string {
  const cleaned = typeof raw === "string" ? raw.trim() : "";
  if (cleaned.length >= 1 && cleaned.length <= 80) {
    return cleaned;
  }
  return "کلید عبور مدیر";
}

export async function enforceAdminEndpointRateLimit(
  supabaseAdmin: SupabaseClient,
  bucketKey: string,
  windowSeconds: number,
  maxRequests: number
): Promise<{ allowed: boolean; retryAfterSeconds: number }> {
  const { data, error } = await supabaseAdmin.rpc("consume_support_rate_limit", {
    p_bucket_key: bucketKey,
    p_window_seconds: windowSeconds,
    p_max_requests: maxRequests,
  });

  if (!error && data != null) {
    const row = (Array.isArray(data) ? data[0] : data) as
      | { allowed?: boolean; retry_after_seconds?: number }
      | undefined;
    if (row && typeof row.allowed === "boolean") {
      return {
        allowed: row.allowed,
        retryAfterSeconds: Number(row.retry_after_seconds ?? 0),
      };
    }
  }

  // Fallback in-memory sliding counter if migration 0002 RPC is absent
  const g = globalThis as typeof globalThis & {
    __tak1AdminRateMap?: Map<string, { windowStartMs: number; count: number }>;
  };
  if (!g.__tak1AdminRateMap) {
    g.__tak1AdminRateMap = new Map();
  }
  const nowMs = Date.now();
  const windowMs = windowSeconds * 1000;
  const current = g.__tak1AdminRateMap.get(bucketKey);

  if (!current || nowMs - current.windowStartMs >= windowMs) {
    g.__tak1AdminRateMap.set(bucketKey, { windowStartMs: nowMs, count: 1 });
    return { allowed: true, retryAfterSeconds: 0 };
  }
  if (current.count >= maxRequests) {
    const retryAfterSeconds = Math.max(
      1,
      Math.ceil((current.windowStartMs + windowMs - nowMs) / 1000)
    );
    return { allowed: false, retryAfterSeconds };
  }
  current.count += 1;
  return { allowed: true, retryAfterSeconds: 0 };
}

export async function authorizePasskeyRegistration(params: {
  supabaseAdmin: SupabaseClient;
  sessionCookieValue?: string | null;
  setupCode?: unknown;
  configuredSetupSecret?: string;
}): Promise<
  | { ok: true; authz: PasskeyAuthzResult }
  | { ok: false; status: 400 | 401 | 403 | 500; error: string }
> {
  // Path 1: Authenticated active administrator adding another passkey device
  if (params.sessionCookieValue) {
    const sessionCheck = await verifyAdminSessionCookieAgainstDb(
      params.sessionCookieValue,
      params.supabaseAdmin
    );
    if (sessionCheck.ok) {
      return {
        ok: true,
        authz: {
          mode: "authenticated_admin",
          userId: sessionCheck.admin.userId,
          email: sessionCheck.admin.email,
          displayName: sessionCheck.admin.displayName,
        },
      };
    }
  }

  // Path 2: One-time initial enrollment ONLY when zero active-admin passkeys exist
  const { data: activeAdmins, error: adminsErr } = await params.supabaseAdmin
    .from("admin_users")
    .select("user_id")
    .eq("is_active", true)
    .in("role", ["support_admin", "super_admin"]);

  if (adminsErr) {
    return { ok: false, status: 500, error: "خطا در بررسی مدیران فعال." };
  }

  const activeIds = (activeAdmins ?? []).map((a) => String(a.user_id));
  if (activeIds.length === 0) {
    return {
      ok: false,
      status: 403,
      error:
        "هیچ مدیر فعالی در جدول public.admin_users ثبت نشده است.",
    };
  }

  // Use regular GET select instead of head:true so postgrest-js preserves 404/PGRST205 errors
  const { data: existingPasskeys, error: countErr } =
    await params.supabaseAdmin
      .from("admin_passkeys")
      .select("id")
      .in("user_id", activeIds)
      .limit(1);

  if (countErr) {
    const code = String((countErr as { code?: string }).code ?? "");
    const isMissingTable = code === "PGRST205" || code === "42P01";
    return {
      ok: false,
      status: 500,
      error: isMissingTable
        ? "جداول Passkey هنوز در Supabase ساخته نشده‌اند. لطفاً فایل 202612070003_tak1_admin_passkeys.sql را در SQL Editor اجرا کنید."
        : `خطا در بررسی کلیدهای عبور ثبت‌شده (${code || "DB"}).`,
    };
  }

  if ((existingPasskeys?.length ?? 0) > 0) {
    return {
      ok: false,
      status: 403,
      error:
        "ثبت‌نام اولیه کلید عبور قفل شده است. برای افزودن کلید جدید ابتدا با کلید عبور فعلی وارد شوید.",
    };
  }

  const expectedSecret = (
    params.configuredSetupSecret ??
    process.env.ADMIN_PASSKEY_SETUP_SECRET ??
    ""
  ).trim();

  if (expectedSecret.length > 0) {
    if (expectedSecret.length < 8) {
      return {
        ok: false,
        status: 403,
        error:
          "مقدار ADMIN_PASSKEY_SETUP_SECRET باید حداقل ۸ کاراکتر باشد یا برای ثبت بدون کد، خالی گذاشته شود.",
      };
    }

    const suppliedCode =
      typeof params.setupCode === "string" ? params.setupCode.trim() : "";
    if (!suppliedCode || !timingSafeEqualStrings(suppliedCode, expectedSecret)) {
      return {
        ok: false,
        status: 403,
        error: "کد راه‌اندازی یک‌بارمصرف معتبر نیست.",
      };
    }
  }

  const bootstrap = await resolveBootstrapAdminUser(params.supabaseAdmin);
  if (!bootstrap.ok) {
    return {
      ok: false,
      status: bootstrap.status,
      error: bootstrap.error,
    };
  }

  return {
    ok: true,
    authz: {
      mode: "initial_bootstrap",
      userId: bootstrap.userId,
      email: bootstrap.email,
      displayName: bootstrap.displayName,
    },
  };
}

export async function beginPasskeyRegistration(params: {
  supabaseAdmin: SupabaseClient;
  rp: WebAuthnRpConfig;
  authz: PasskeyAuthzResult;
}) {
  let existingRows: Array<{ credential_id: string; transports?: unknown }> = [];
  const { data: primaryRows, error: listErr } = await params.supabaseAdmin
    .from("admin_passkeys")
    .select("credential_id, transports")
    .eq("user_id", params.authz.userId);

  if (listErr) {
    const code = String((listErr as { code?: string }).code ?? "");
    const message = String((listErr as { message?: string }).message ?? "");
    console.error("[tak1-passkey] list existing passkeys failed:", code, message);

    if (code === "PGRST204" || code === "42703") {
      const { data: fallbackRows, error: fallbackErr } =
        await params.supabaseAdmin
          .from("admin_passkeys")
          .select("credential_id")
          .eq("user_id", params.authz.userId);
      if (fallbackErr) {
        throw new Error(
          `خطا در خواندن کلیدهای عبور قبلی مدیر (${String((fallbackErr as { code?: string }).code ?? "DB")}).`
        );
      }
      existingRows = (fallbackRows ?? []) as Array<{ credential_id: string }>;
    } else if (code === "PGRST205" || code === "42P01") {
      throw new Error(
        "جدول admin_passkeys در Supabase یافت نشد. لطفاً Migration 202612070003_tak1_admin_passkeys.sql را در SQL Editor اجرا کنید."
      );
    } else {
      throw new Error(
        `خطا در خواندن کلیدهای عبور قبلی مدیر (${code || "DB"}).`
      );
    }
  } else {
    existingRows = (primaryRows ?? []) as Array<{
      credential_id: string;
      transports?: unknown;
    }>;
  }

  const excludeCredentials = existingRows.map((row) => ({
    id: String(row.credential_id),
    transports: normalizeTransports(row.transports),
  }));

  const options = await generateRegistrationOptions({
    rpName: params.rp.rpName,
    rpID: params.rp.rpID,
    userID: new TextEncoder().encode(params.authz.userId),
    userName: params.authz.email || "admin@tak1.support",
    userDisplayName: params.authz.displayName,
    attestationType: "none",
    excludeCredentials,
    authenticatorSelection: {
      residentKey: "preferred",
      userVerification: "preferred",
    },
    timeout: 60_000,
  });

  const challengeId = crypto.randomUUID();
  const expiresAt = new Date(Date.now() + 5 * 60_000).toISOString();

  const { error: challengeErr } = await params.supabaseAdmin
    .from("admin_webauthn_challenges")
    .insert({
      id: challengeId,
      challenge: options.challenge,
      purpose: "registration",
      user_id: params.authz.userId,
      expires_at: expiresAt,
    });

  if (challengeErr) {
    throw new Error("خطا در ذخیره چالش امنیتی WebAuthn.");
  }

  return { challengeId, options };
}

export async function completePasskeyRegistration(params: {
  supabaseAdmin: SupabaseClient;
  rp: WebAuthnRpConfig;
  authz: PasskeyAuthzResult;
  challengeId: string;
  attestationResponse: RegistrationResponseJSON;
  deviceLabel: string;
  userAgent: string;
}): Promise<
  | {
      ok: true;
      passkeyId: string;
      label: string;
      session?: { cookieValue: string; maxAgeSeconds: number };
    }
  | { ok: false; status: 400 | 401 | 409 | 500; error: string }
> {
  if (!isValidUuid(params.challengeId)) {
    return { ok: false, status: 400, error: "شناسه چالش نامعتبر است." };
  }

  const nowIso = new Date().toISOString();
  const { data: challengeRow, error: challengeErr } = await params.supabaseAdmin
    .from("admin_webauthn_challenges")
    .update({ used_at: nowIso })
    .eq("id", params.challengeId)
    .eq("purpose", "registration")
    .eq("user_id", params.authz.userId)
    .is("used_at", null)
    .gt("expires_at", nowIso)
    .select("id, challenge, user_id")
    .maybeSingle();

  if (challengeErr) {
    return { ok: false, status: 500, error: "خطا در بررسی چالش ثبت کلید." };
  }
  if (!challengeRow) {
    return {
      ok: false,
      status: 401,
      error: "چالش ثبت کلید عبور منقضی یا قبلاً استفاده شده است.",
    };
  }

  let verification;
  try {
    verification = await verifyRegistrationResponse({
      response: params.attestationResponse,
      expectedChallenge: String(challengeRow.challenge),
      expectedOrigin: params.rp.expectedOrigin,
      expectedRPID: params.rp.rpID,
      requireUserPresence: true,
      requireUserVerification: false,
    });
  } catch {
    return {
      ok: false,
      status: 400,
      error: "تایید امضای کلید عبور (Passkey) ناموفق بود.",
    };
  }

  if (!verification.verified || !verification.registrationInfo) {
    return {
      ok: false,
      status: 400,
      error: "کلید عبور توسط مرورگر یا دستگاه تایید نشد.",
    };
  }

  const { credential, credentialDeviceType, credentialBackedUp } =
    verification.registrationInfo;

  if (params.authz.mode === "initial_bootstrap") {
    const { data: raceCheck, error: raceErr } = await params.supabaseAdmin
      .from("admin_passkeys")
      .select("id")
      .limit(1);
    if (raceErr) {
      return {
        ok: false,
        status: 500,
        error: "خطا در بررسی وضعیت کلیدهای عبور ثبت‌شده.",
      };
    }
    if ((raceCheck?.length ?? 0) > 0) {
      return {
        ok: false,
        status: 409,
        error: "کلید عبور اولیه قبلاً ثبت شده و ثبت‌نام قفل شده است.",
      };
    }
  }

  const passkeyId = crypto.randomUUID();
  const publicKeyB64 = Buffer.from(credential.publicKey).toString("base64url");

  const { error: insertErr } = await params.supabaseAdmin
    .from("admin_passkeys")
    .insert({
      id: passkeyId,
      user_id: params.authz.userId,
      credential_id: credential.id,
      public_key: publicKeyB64,
      counter: credential.counter,
      transports: credential.transports ?? [],
      device_type: credentialDeviceType,
      backed_up: credentialBackedUp,
      label: params.deviceLabel,
      last_used_at: nowIso,
    });

  if (insertErr) {
    const code = (insertErr as { code?: string }).code;
    if (code === "23505") {
      return {
        ok: false,
        status: 409,
        error: "این کلید عبور قبلاً ثبت شده است.",
      };
    }
    return {
      ok: false,
      status: 500,
      error: "خطا در ذخیره کلید عبور در پایگاه‌داده.",
    };
  }

  const session = await createPersistentAdminSession(
    params.supabaseAdmin,
    params.authz.userId,
    params.userAgent
  );

  return {
    ok: true,
    passkeyId,
    label: params.deviceLabel,
    session: {
      cookieValue: session.cookieValue,
      maxAgeSeconds: session.maxAgeSeconds,
    },
  };
}

export async function beginPasskeyAuthentication(params: {
  supabaseAdmin: SupabaseClient;
  rp: WebAuthnRpConfig;
}): Promise<
  | { ok: true; challengeId: string; options: Awaited<ReturnType<typeof generateAuthenticationOptions>> }
  | { ok: false; status: 404 | 500; error: string }
> {
  const { data: activeAdmins, error: adminsErr } = await params.supabaseAdmin
    .from("admin_users")
    .select("user_id")
    .eq("is_active", true)
    .in("role", ["support_admin", "super_admin"]);

  if (adminsErr) {
    return { ok: false, status: 500, error: "خطا در بررسی مدیران فعال." };
  }

  const activeIds = (activeAdmins ?? []).map((a) => String(a.user_id));
  if (activeIds.length === 0) {
    return {
      ok: false,
      status: 404,
      error: "هیچ مدیر فعالی برای ورود یافت نشد.",
    };
  }

  const { data: passkeys, error: pkErr } = await params.supabaseAdmin
    .from("admin_passkeys")
    .select("credential_id, transports")
    .in("user_id", activeIds);

  if (pkErr) {
    return { ok: false, status: 500, error: "خطا در بازیابی کلیدهای عبور." };
  }

  if (!passkeys || passkeys.length === 0) {
    return {
      ok: false,
      status: 404,
      error: "هنوز هیچ کلید عبوری ثبت نشده است.",
    };
  }

  const options = await generateAuthenticationOptions({
    rpID: params.rp.rpID,
    userVerification: "preferred",
    allowCredentials: passkeys.map((p) => ({
      id: String(p.credential_id),
      transports: normalizeTransports(p.transports),
    })),
    timeout: 60_000,
  });

  const challengeId = crypto.randomUUID();
  const expiresAt = new Date(Date.now() + 5 * 60_000).toISOString();

  const { error: challengeErr } = await params.supabaseAdmin
    .from("admin_webauthn_challenges")
    .insert({
      id: challengeId,
      challenge: options.challenge,
      purpose: "authentication",
      user_id: null,
      expires_at: expiresAt,
    });

  if (challengeErr) {
    return { ok: false, status: 500, error: "خطا در ایجاد چالش احراز هویت." };
  }

  return { ok: true, challengeId, options };
}

export async function completePasskeyAuthentication(params: {
  supabaseAdmin: SupabaseClient;
  rp: WebAuthnRpConfig;
  challengeId: string;
  assertionResponse: AuthenticationResponseJSON;
  userAgent: string;
}): Promise<
  | {
      ok: true;
      userId: string;
      session: { cookieValue: string; maxAgeSeconds: number };
    }
  | { ok: false; status: 400 | 401 | 403 | 500; error: string }
> {
  if (
    !isValidUuid(params.challengeId) ||
    !params.assertionResponse ||
    typeof params.assertionResponse.id !== "string"
  ) {
    return {
      ok: false,
      status: 400,
      error: "درخواست احراز هویت Passkey نامعتبر است.",
    };
  }

  const nowIso = new Date().toISOString();
  const { data: challengeRow, error: challengeErr } = await params.supabaseAdmin
    .from("admin_webauthn_challenges")
    .update({ used_at: nowIso })
    .eq("id", params.challengeId)
    .eq("purpose", "authentication")
    .is("used_at", null)
    .gt("expires_at", nowIso)
    .select("id, challenge")
    .maybeSingle();

  if (challengeErr) {
    return {
      ok: false,
      status: 500,
      error: "خطا در بررسی چالش احراز هویت.",
    };
  }
  if (!challengeRow) {
    return {
      ok: false,
      status: 401,
      error: "چالش ورود منقضی یا قبلاً استفاده شده است. لطفاً دوباره تلاش کنید.",
    };
  }

  const { data: passkeyRow, error: pkErr } = await params.supabaseAdmin
    .from("admin_passkeys")
    .select("id, user_id, credential_id, public_key, counter, transports")
    .eq("credential_id", params.assertionResponse.id)
    .maybeSingle();

  if (pkErr) {
    return {
      ok: false,
      status: 500,
      error: "خطا در بررسی کلید عبور ثبت‌شده.",
    };
  }
  if (!passkeyRow) {
    return {
      ok: false,
      status: 401,
      error: "این کلید عبور در سامانه شناسایی نشد.",
    };
  }

  const { data: adminRow, error: adminErr } = await params.supabaseAdmin
    .from("admin_users")
    .select("user_id, role, is_active")
    .eq("user_id", passkeyRow.user_id)
    .eq("is_active", true)
    .in("role", ["support_admin", "super_admin"])
    .maybeSingle();

  if (adminErr) {
    return {
      ok: false,
      status: 500,
      error: "خطا در بررسی وضعیت مدیر.",
    };
  }
  if (!adminRow) {
    return {
      ok: false,
      status: 403,
      error: "حساب مدیر غیرفعال است یا مجوز مدیریت ندارد.",
    };
  }

  let verification;
  try {
    verification = await verifyAuthenticationResponse({
      response: params.assertionResponse,
      expectedChallenge: String(challengeRow.challenge),
      expectedOrigin: params.rp.expectedOrigin,
      expectedRPID: params.rp.rpID,
      requireUserVerification: false,
      credential: {
        id: String(passkeyRow.credential_id),
        publicKey: new Uint8Array(
          Buffer.from(String(passkeyRow.public_key), "base64url")
        ),
        counter: Number(passkeyRow.counter ?? 0),
        transports: normalizeTransports(passkeyRow.transports),
      },
    });
  } catch {
    return {
      ok: false,
      status: 401,
      error: "تایید کلید عبور با شکست مواجه شد.",
    };
  }

  if (!verification.verified) {
    return {
      ok: false,
      status: 401,
      error: "امضای کلید عبور معتبر نیست.",
    };
  }

  const { error: updateErr } = await params.supabaseAdmin
    .from("admin_passkeys")
    .update({
      counter: verification.authenticationInfo.newCounter,
      device_type: verification.authenticationInfo.credentialDeviceType,
      backed_up: verification.authenticationInfo.credentialBackedUp,
      last_used_at: nowIso,
    })
    .eq("id", passkeyRow.id);

  if (updateErr) {
    return {
      ok: false,
      status: 500,
      error: "خطا در به‌روزرسانی وضعیت کلید عبور.",
    };
  }

  const session = await createPersistentAdminSession(
    params.supabaseAdmin,
    String(passkeyRow.user_id),
    params.userAgent
  );

  return {
    ok: true,
    userId: String(passkeyRow.user_id),
    session: {
      cookieValue: session.cookieValue,
      maxAgeSeconds: session.maxAgeSeconds,
    },
  };
}
