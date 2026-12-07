import type { NextRequest } from "next/server";
import { cookies } from "next/headers";
import {
  inspectAdminLoginStatusWithClient,
  verifyAdminSessionCookieAgainstDb,
  type AdminLoginStatus,
  type AdminSessionVerificationResult,
} from "./auth-service";
import { ADMIN_SESSION_COOKIE_NAME } from "./session-token";
import { createSupabaseAdminClient } from "./supabase-admin";

export async function requireAuthenticatedAdminFromRequest(
  req: NextRequest
): Promise<AdminSessionVerificationResult> {
  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return {
      ok: false,
      status: 500,
      error: "پیکربندی سروری Supabase کامل نیست.",
      clearCookie: false,
    };
  }
  const cookieValue = req.cookies.get(ADMIN_SESSION_COOKIE_NAME)?.value;
  return await verifyAdminSessionCookieAgainstDb(cookieValue, supabaseAdmin);
}

export async function getAuthenticatedAdminFromServerCookies(): Promise<AdminSessionVerificationResult> {
  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    return {
      ok: false,
      status: 500,
      error: "پیکربندی سروری Supabase کامل نیست.",
      clearCookie: false,
    };
  }
  const cookieStore = await cookies();
  const cookieValue = cookieStore.get(ADMIN_SESSION_COOKIE_NAME)?.value;
  return await verifyAdminSessionCookieAgainstDb(cookieValue, supabaseAdmin);
}

export async function inspectAdminLoginStatus(): Promise<AdminLoginStatus> {
  const supabaseAdmin = createSupabaseAdminClient();
  return await inspectAdminLoginStatusWithClient(supabaseAdmin);
}
