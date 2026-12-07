import type { SupabaseClient } from "@supabase/supabase-js";
import {
  ADMIN_SESSION_SLIDING_THRESHOLD_SECONDS,
  ADMIN_SESSION_TTL_SECONDS,
  sha256Hex,
  signAdminSessionCookieValue,
  timingSafeEqualStrings,
  verifyAdminSessionCookieValue,
} from "./session-token.ts";

export interface AuthenticatedAdmin {
  userId: string;
  email: string;
  role: "support_admin" | "super_admin";
  displayName: string;
  sessionId: string;
}

export type AdminSessionVerificationResult =
  | {
      ok: true;
      admin: AuthenticatedAdmin;
      refreshedCookie?: {
        value: string;
        maxAgeSeconds: number;
      };
    }
  | {
      ok: false;
      status: 401 | 403 | 500;
      error: string;
      clearCookie: boolean;
    };

export interface AdminLoginStatus {
  isConfigured: boolean;
  hasEnrolledPasskey: boolean;
  hasActiveAdmin: boolean;
  hasBootstrapSecret: boolean;
  migrationRequired: boolean;
  schemaErrorCode?: string;
}

const VALID_ADMIN_ROLES = new Set(["support_admin", "super_admin"]);

export async function verifyAdminSessionCookieAgainstDb(
  cookieValue: string | undefined | null,
  supabaseAdmin: SupabaseClient,
  nowMs = Date.now()
): Promise<AdminSessionVerificationResult> {
  if (!cookieValue) {
    return {
      ok: false,
      status: 401,
      error: "نشست مدیر یافت نشد.",
      clearCookie: false,
    };
  }

  const nowEpoch = Math.floor(nowMs / 1000);
  const claims = await verifyAdminSessionCookieValue(
    cookieValue,
    undefined,
    nowEpoch
  );
  if (!claims) {
    return {
      ok: false,
      status: 401,
      error: "نشست مدیر نامعتبر یا منقضی شده است.",
      clearCookie: true,
    };
  }

  const tokenHash = await sha256Hex(cookieValue);
  const { data: sessionRow, error: sessionErr } = await supabaseAdmin
    .from("admin_sessions")
    .select("id, user_id, token_hash, expires_at, revoked_at")
    .eq("id", claims.sid)
    .eq("user_id", claims.uid)
    .maybeSingle();

  if (sessionErr) {
    return {
      ok: false,
      status: 500,
      error: "خطا در بررسی وضعیت نشست مدیر.",
      clearCookie: false,
    };
  }

  if (
    !sessionRow ||
    (sessionRow.revoked_at ?? null) !== null ||
    !timingSafeEqualStrings(String(sessionRow.token_hash ?? ""), tokenHash)
  ) {
    return {
      ok: false,
      status: 401,
      error: "نشست مدیر لغو شده یا نامعتبر است.",
      clearCookie: true,
    };
  }

  const expiresAtMs = Date.parse(String(sessionRow.expires_at ?? ""));
  if (Number.isNaN(expiresAtMs) || expiresAtMs <= nowMs) {
    return {
      ok: false,
      status: 401,
      error: "نشست مدیر منقضی شده است.",
      clearCookie: true,
    };
  }

  const { data: adminRow, error: adminErr } = await supabaseAdmin
    .from("admin_users")
    .select("user_id, role, is_active, display_name")
    .eq("user_id", claims.uid)
    .eq("is_active", true)
    .maybeSingle();

  if (adminErr) {
    return {
      ok: false,
      status: 500,
      error: "خطا در بررسی مجوز مدیر.",
      clearCookie: false,
    };
  }

  if (!adminRow || !VALID_ADMIN_ROLES.has(String(adminRow.role ?? ""))) {
    return {
      ok: false,
      status: 403,
      error: "این حساب کاربری مجوز فعال مدیریت پشتیبانی را ندارد.",
      clearCookie: true,
    };
  }

  const { data: authRes, error: authErr } =
    await supabaseAdmin.auth.admin.getUserById(claims.uid);

  if (authErr || !authRes?.user) {
    return {
      ok: false,
      status: 401,
      error: "حساب کاربری مدیر در سامانه احراز هویت یافت نشد.",
      clearCookie: true,
    };
  }

  const remainingSeconds = Math.floor((expiresAtMs - nowMs) / 1000);
  let refreshedCookie:
    | { value: string; maxAgeSeconds: number }
    | undefined = undefined;

  if (remainingSeconds < ADMIN_SESSION_SLIDING_THRESHOLD_SECONDS) {
    const newExp = nowEpoch + ADMIN_SESSION_TTL_SECONDS;
    const newCookieValue = await signAdminSessionCookieValue({
      sid: claims.sid,
      uid: claims.uid,
      iat: nowEpoch,
      exp: newExp,
    });
    const newHash = await sha256Hex(newCookieValue);
    const { error: slideErr } = await supabaseAdmin
      .from("admin_sessions")
      .update({
        token_hash: newHash,
        last_seen_at: new Date(nowMs).toISOString(),
        expires_at: new Date(newExp * 1000).toISOString(),
      })
      .eq("id", claims.sid)
      .is("revoked_at", null);

    if (!slideErr) {
      refreshedCookie = {
        value: newCookieValue,
        maxAgeSeconds: ADMIN_SESSION_TTL_SECONDS,
      };
    }
  } else {
    await supabaseAdmin
      .from("admin_sessions")
      .update({ last_seen_at: new Date(nowMs).toISOString() })
      .eq("id", claims.sid);
  }

  const email = authRes.user.email ?? "";
  return {
    ok: true,
    admin: {
      userId: claims.uid,
      email,
      role: adminRow.role as "support_admin" | "super_admin",
      displayName: String(adminRow.display_name || email || "مدیر پشتیبانی"),
      sessionId: claims.sid,
    },
    refreshedCookie,
  };
}

export async function createPersistentAdminSession(
  supabaseAdmin: SupabaseClient,
  userId: string,
  userAgent: string,
  nowMs = Date.now()
): Promise<{
  sessionId: string;
  cookieValue: string;
  maxAgeSeconds: number;
}> {
  const sessionId = crypto.randomUUID();
  const nowEpoch = Math.floor(nowMs / 1000);
  const exp = nowEpoch + ADMIN_SESSION_TTL_SECONDS;

  const cookieValue = await signAdminSessionCookieValue({
    sid: sessionId,
    uid: userId,
    iat: nowEpoch,
    exp,
  });
  const tokenHash = await sha256Hex(cookieValue);

  const { error } = await supabaseAdmin.from("admin_sessions").insert({
    id: sessionId,
    user_id: userId,
    token_hash: tokenHash,
    user_agent: userAgent.slice(0, 240),
    created_at: new Date(nowMs).toISOString(),
    last_seen_at: new Date(nowMs).toISOString(),
    expires_at: new Date(exp * 1000).toISOString(),
  });

  if (error) {
    throw new Error("خطا در ایجاد نشست پایدار مدیر در پایگاه‌داده.");
  }

  return {
    sessionId,
    cookieValue,
    maxAgeSeconds: ADMIN_SESSION_TTL_SECONDS,
  };
}

export async function authorizeGoogleOAuthAdminAndCreateSession(
  supabaseAdmin: SupabaseClient,
  userId: string,
  userAgent: string,
  nowMs = Date.now()
): Promise<
  | {
      ok: true;
      session: {
        sessionId: string;
        cookieValue: string;
        maxAgeSeconds: number;
      };
    }
  | { ok: false; reason: "not_admin" | "db_error" }
> {
  const { data: adminRow, error } = await supabaseAdmin
    .from("admin_users")
    .select("user_id, role, is_active")
    .eq("user_id", userId)
    .eq("is_active", true)
    .maybeSingle();

  if (error) {
    return { ok: false, reason: "db_error" };
  }

  if (!adminRow || !VALID_ADMIN_ROLES.has(String(adminRow.role ?? ""))) {
    return { ok: false, reason: "not_admin" };
  }

  try {
    const session = await createPersistentAdminSession(
      supabaseAdmin,
      userId,
      userAgent,
      nowMs
    );
    return { ok: true, session };
  } catch {
    return { ok: false, reason: "db_error" };
  }
}

export async function inspectAdminLoginStatusWithClient(
  supabaseAdmin: SupabaseClient | null
): Promise<AdminLoginStatus> {
  const hasBootstrapSecret =
    (process.env.ADMIN_PASSKEY_SETUP_SECRET ?? "").trim().length >= 8;

  if (!supabaseAdmin) {
    return {
      isConfigured: false,
      hasEnrolledPasskey: false,
      hasActiveAdmin: false,
      hasBootstrapSecret,
      migrationRequired: false,
    };
  }

  const { data: activeAdmins, error: adminErr } = await supabaseAdmin
    .from("admin_users")
    .select("user_id")
    .eq("is_active", true)
    .in("role", ["support_admin", "super_admin"]);

  if (adminErr) {
    const code = String((adminErr as { code?: string }).code ?? "");
    const missing = code === "PGRST205" || code === "42P01";
    return {
      isConfigured: true,
      hasEnrolledPasskey: false,
      hasActiveAdmin: false,
      hasBootstrapSecret,
      migrationRequired: missing,
      schemaErrorCode: code || undefined,
    };
  }

  const activeAdminIds = (activeAdmins ?? []).map((a) => String(a.user_id));
  if (activeAdminIds.length === 0) {
    return {
      isConfigured: true,
      hasEnrolledPasskey: false,
      hasActiveAdmin: false,
      hasBootstrapSecret,
      migrationRequired: false,
    };
  }

  // Use regular GET select instead of head:true so postgrest-js preserves 404/PGRST205 errors
  const { data: passkeys, error: pkErr } = await supabaseAdmin
    .from("admin_passkeys")
    .select("id")
    .in("user_id", activeAdminIds)
    .limit(1);

  if (pkErr) {
    const code = String((pkErr as { code?: string }).code ?? "");
    return {
      isConfigured: true,
      hasEnrolledPasskey: false,
      hasActiveAdmin: true,
      hasBootstrapSecret,
      migrationRequired: true,
      schemaErrorCode: code || "DB_ERROR",
    };
  }

  return {
    isConfigured: true,
    hasEnrolledPasskey: (passkeys?.length ?? 0) > 0,
    hasActiveAdmin: true,
    hasBootstrapSecret,
    migrationRequired: false,
  };
}

export async function resolveBootstrapAdminUser(
  supabaseAdmin: SupabaseClient
): Promise<
  | { ok: true; userId: string; email: string; displayName: string }
  | { ok: false; status: 403 | 500; error: string }
> {
  const { data: admins, error } = await supabaseAdmin
    .from("admin_users")
    .select("user_id, role, is_active, display_name, created_at")
    .eq("is_active", true)
    .in("role", ["support_admin", "super_admin"])
    .order("created_at", { ascending: true });

  if (error) {
    return { ok: false, status: 500, error: "خطا در خواندن جدول مدیران." };
  }
  if (!admins || admins.length === 0) {
    return {
      ok: false,
      status: 403,
      error:
        "هیچ مدیر فعالی در جدول admin_users ثبت نشده است. لطفاً ابتدا کاربر مدیر را در Supabase فعال کنید.",
    };
  }

  const bootstrapEmail = (process.env.ADMIN_BOOTSTRAP_EMAIL ?? "")
    .trim()
    .toLowerCase();

  if (bootstrapEmail) {
    for (const row of admins) {
      const { data: authRes } = await supabaseAdmin.auth.admin.getUserById(
        String(row.user_id)
      );
      const email = authRes?.user?.email?.trim().toLowerCase() ?? "";
      if (email === bootstrapEmail) {
        return {
          ok: true,
          userId: String(row.user_id),
          email: authRes!.user!.email!,
          displayName: String(
            row.display_name || authRes!.user!.email || "مدیر همراه تک۱"
          ),
        };
      }
    }
    return {
      ok: false,
      status: 403,
      error: "مدیر فعال منطبق با ADMIN_BOOTSTRAP_EMAIL یافت نشد.",
    };
  }

  const chosen = admins.find((a) => a.role === "super_admin") ?? admins[0];
  const { data: authRes, error: authErr } =
    await supabaseAdmin.auth.admin.getUserById(String(chosen.user_id));

  if (authErr || !authRes?.user?.email) {
    return {
      ok: false,
      status: 403,
      error: "حساب مدیر در Supabase Auth یافت نشد.",
    };
  }

  return {
    ok: true,
    userId: String(chosen.user_id),
    email: authRes.user.email,
    displayName: String(
      chosen.display_name || authRes.user.email || "مدیر همراه تک۱"
    ),
  };
}
