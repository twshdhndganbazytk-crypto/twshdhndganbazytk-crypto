import { NextResponse, type NextRequest } from "next/server";
import {
  ADMIN_SESSION_COOKIE_NAME,
  verifyAdminSessionCookieValue,
} from "@/lib/admin/session-token";
import { getServerSupabaseConfig } from "@/lib/admin/supabase-admin";

export async function middleware(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const cfg = getServerSupabaseConfig();

  if (!cfg.isServiceConfigured) {
    return NextResponse.next();
  }

  const isLoginPage = pathname === "/admin/login";
  const isProtectedAdminPage = pathname.startsWith("/admin") && !isLoginPage;

  if (!isProtectedAdminPage) {
    return NextResponse.next();
  }

  const cookieValue = request.cookies.get(ADMIN_SESSION_COOKIE_NAME)?.value;
  const claims = await verifyAdminSessionCookieValue(cookieValue);

  if (!claims) {
    const loginUrl = request.nextUrl.clone();
    loginUrl.pathname = "/admin/login";
    const response = NextResponse.redirect(loginUrl);
    if (cookieValue) {
      response.cookies.delete(ADMIN_SESSION_COOKIE_NAME);
    }
    return response;
  }

  return NextResponse.next();
}

export const config = {
  matcher: ["/admin/:path*"],
};
