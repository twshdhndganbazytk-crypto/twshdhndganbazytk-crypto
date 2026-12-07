import { NextResponse, type NextRequest } from "next/server";
import { createServerClient } from "@supabase/ssr";
import { getServerSupabaseConfig } from "@/lib/admin/supabase-admin";
import {
  isSecureRequest,
  resolveWebAuthnRpConfig,
} from "@/lib/admin/request-security";

export const dynamic = "force-dynamic";

export async function GET(req: NextRequest) {
  const { expectedOrigin } = resolveWebAuthnRpConfig(req);
  const cfg = getServerSupabaseConfig();
  if (!cfg.isPublicConfigured || !cfg.isServiceConfigured) {
    return NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=not_configured`
    );
  }

  const pendingCookies: Array<{
    name: string;
    value: string;
    options?: Record<string, unknown>;
  }> = [];

  const supabase = createServerClient(cfg.url, cfg.publishableKey, {
    cookies: {
      getAll() {
        return req.cookies.getAll();
      },
      setAll(
        cookiesToSet: Array<{
          name: string;
          value: string;
          options?: Record<string, unknown>;
        }>
      ) {
        for (const item of cookiesToSet) {
          pendingCookies.push(item);
        }
      },
    },
  });

  const redirectTo = `${expectedOrigin}/api/admin/oauth/callback`;
  const { data, error } = await supabase.auth.signInWithOAuth({
    provider: "google",
    options: {
      redirectTo,
      queryParams: {
        prompt: "select_account",
      },
    },
  });

  if (error || !data?.url) {
    const code = error?.message?.toLowerCase().includes("provider")
      ? "provider_disabled"
      : "oauth_start_failed";
    return NextResponse.redirect(
      `${expectedOrigin}/admin/login?oauth_error=${code}`
    );
  }

  const secure = isSecureRequest(req);
  const response = NextResponse.redirect(data.url);
  response.headers.set("Cache-Control", "no-store");
  for (const item of pendingCookies) {
    response.cookies.set(item.name, item.value, {
      ...(item.options ?? {}),
      httpOnly: true,
      sameSite: "lax",
      secure,
      path: "/",
    });
  }
  return response;
}
