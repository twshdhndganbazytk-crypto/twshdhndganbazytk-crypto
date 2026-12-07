import { NextResponse, type NextRequest } from "next/server";
import { requireAuthenticatedAdminFromRequest } from "@/lib/admin/server-auth";
import {
  adminUnauthorizedResponse,
  attachRefreshedSessionCookieIfNeeded,
} from "@/lib/admin/api-response";
import { verifySameOriginMutation } from "@/lib/admin/request-security";
import {
  getServerAdminSupabaseJwt,
  getServerSupabaseConfig,
  invalidateServerAdminSupabaseJwt,
} from "@/lib/admin/supabase-admin";

export async function POST(req: NextRequest) {
  if (!verifySameOriginMutation(req)) {
    return NextResponse.json(
      { error: "درخواست نامعتبر است." },
      { status: 403, headers: { "Cache-Control": "no-store" } }
    );
  }

  const auth = await requireAuthenticatedAdminFromRequest(req);
  if (!auth.ok) {
    return adminUnauthorizedResponse(req, auth);
  }

  let body: Record<string, unknown>;
  try {
    const parsed = await req.json();
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return NextResponse.json(
        { error: "بدنه درخواست نامعتبر است." },
        { status: 400, headers: { "Cache-Control": "no-store" } }
      );
    }
    body = parsed as Record<string, unknown>;
  } catch {
    return NextResponse.json(
      { error: "بدنه درخواست نامعتبر است." },
      { status: 400, headers: { "Cache-Control": "no-store" } }
    );
  }

  const cfg = getServerSupabaseConfig();
  if (!cfg.isServiceConfigured) {
    return NextResponse.json(
      { error: "پیکربندی سروری Supabase کامل نیست." },
      { status: 500, headers: { "Cache-Control": "no-store" } }
    );
  }

  const edgeUrl = `${cfg.url}/functions/v1/admin-support`;

  for (let attempt = 0; attempt < 2; attempt++) {
    const jwt = await getServerAdminSupabaseJwt(
      auth.admin.userId,
      auth.admin.email
    );
    if (!jwt) {
      return NextResponse.json(
        { error: "امکان احراز هویت سروری با Supabase Auth برقرار نشد." },
        { status: 500, headers: { "Cache-Control": "no-store" } }
      );
    }

    const edgeRes = await fetch(edgeUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        apikey: cfg.publishableKey,
        Authorization: `Bearer ${jwt}`,
      },
      body: JSON.stringify(body),
      cache: "no-store",
    });

    if (edgeRes.status === 401 && attempt === 0) {
      invalidateServerAdminSupabaseJwt(auth.admin.userId);
      continue;
    }

    const text = await edgeRes.text();
    let parsedJson: unknown = {};
    try {
      parsedJson = text ? JSON.parse(text) : {};
    } catch {
      parsedJson = { error: "پاسخ نامعتبر از سرویس پشتیبانی." };
    }

    const res = NextResponse.json(parsedJson, {
      status: edgeRes.status,
      headers: { "Cache-Control": "no-store" },
    });
    return attachRefreshedSessionCookieIfNeeded(req, res, auth);
  }

  return NextResponse.json(
    { error: "خطا در اجرای عملیات پشتیبانی." },
    { status: 500, headers: { "Cache-Control": "no-store" } }
  );
}
