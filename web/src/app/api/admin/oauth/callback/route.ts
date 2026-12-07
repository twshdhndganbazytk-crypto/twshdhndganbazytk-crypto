import { NextResponse, type NextRequest } from "next/server";
import { createServerClient } from "@supabase/ssr";
import { authorizeGoogleOAuthAdminAndCreateSession } from "@/lib/admin/auth-service";
import {
  createSupabaseAdminClient,
  getServerSupabaseConfig,
} from "@/lib/admin/supabase-admin";
import {
  buildAdminSessionCookieOptions,
  resolveWebAuthnRpConfig,
} from "@/lib/admin/request-security";
import { ADMIN_SESSION_COOKIE_NAME } from "@/lib/admin/session-token";

export const dynamic = "force-dynamic";

function clearSupabaseAuthCookies(req: NextRequest, res: NextResponse) {
  for (const cookie of req.cookies.getAll()) {
    if (cookie.name.startsWith("sb-")) {
      res.cookies.set(cookie.name, "", {
        httpOnly: true,
        sameSite: "lax",
        path: "/",
        maxAge: 0,
      });
    }
  }
}

export async function GET(req: NextRequest) {
  const { expectedOrigin } = resolveWebAuthnRpConfig(req);
  const cfg = getServerSupabaseConfig();
  const supabaseAdmin = createSupabaseAdminClient();

  if (!cfg.isPublicConfigured || !supabaseAdmin) {
    return NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=not_configured`
    );
  }

  const providerError = req.nextUrl.searchParams.get("error");
  if (providerError) {
    const desc = (
      req.nextUrl.searchParams.get("error_description") ?? ""
    ).toLowerCase();
    const mapped = desc.includes("provider")
      ? "provider_disabled"
      : "oauth_denied";
    const res = NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=${mapped}`
    );
    clearSupabaseAuthCookies(req, res);
    return res;
  }

  const code = req.nextUrl.searchParams.get("code")?.trim() ?? "";
  if (!code) {
    const res = NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=missing_code`
    );
    clearSupabaseAuthCookies(req, res);
    return res;
  }

  const supabase = createServerClient(cfg.url, cfg.publishableKey, {
    cookies: {
      getAll() {
        return req.cookies.getAll();
      },
      setAll() {
        // Temporary Supabase Auth cookies are intentionally not persisted;
        // we issue our own HttpOnly server-verified admin session cookie below.
      },
    },
  });

  const { data, error } = await supabase.auth.exchangeCodeForSession(code);
  if (error || !data?.user?.id) {
    const res = NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=exchange_failed`
    );
    clearSupabaseAuthCookies(req, res);
    return res;
  }

  const authz = await authorizeGoogleOAuthAdminAndCreateSession(
    supabaseAdmin,
    data.user.id,
    req.headers.get("user-agent") ?? ""
  );

  if (!authz.ok) {
    const res = NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=${authz.reason}`
    );
    clearSupabaseAuthCookies(req, res);
    return res;
  }

  const response = NextResponse.redirect(`${expectedOrigin}/admin/support`);
  response.headers.set("Cache-Control", "no-store");
  clearSupabaseAuthCookies(req, response);
  response.cookies.set(
    ADMIN_SESSION_COOKIE_NAME,
    authz.session.cookieValue,
    buildAdminSessionCookieOptions(req, authz.session.maxAgeSeconds)
  );
  return response;
}
