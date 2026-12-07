import { redirect } from "next/navigation";
import { getAuthenticatedAdminFromServerCookies } from "@/lib/admin/server-auth";
import {
  createSupabaseAdminClient,
  getServerSupabaseConfig,
} from "@/lib/admin/supabase-admin";
import type { SupportConversation } from "@/lib/types";
import SupportAdminDashboard from "@/components/SupportAdminDashboard";

export const dynamic = "force-dynamic";

export default async function AdminSupportPage() {
  const config = getServerSupabaseConfig();

  if (!config.isServiceConfigured) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-tak1-bg p-6">
        <div className="max-w-lg rounded-3xl border border-amber-500/35 bg-tak1-surface p-8 text-center shadow-2xl">
          <h1 className="text-xl font-bold text-tak1-gold">
            پیکربندی Supabase لازم است
          </h1>
          <p className="mt-3 text-sm leading-7 text-slate-300">
            برای فعال‌سازی داشبورد پشتیبانی همراه تک۱، متغیرهای{" "}
            <code className="rounded bg-tak1-card px-1.5 py-0.5 font-mono text-xs text-tak1-blue">
              NEXT_PUBLIC_SUPABASE_URL
            </code>
            ،{" "}
            <code className="rounded bg-tak1-card px-1.5 py-0.5 font-mono text-xs text-tak1-blue">
              NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY
            </code>{" "}
            و{" "}
            <code className="rounded bg-tak1-card px-1.5 py-0.5 font-mono text-xs text-tak1-blue">
              SUPABASE_SERVICE_ROLE_KEY
            </code>{" "}
            را در متغیرهای محیطی سرور (Render) تنظیم کنید.
          </p>
        </div>
      </main>
    );
  }

  const auth = await getAuthenticatedAdminFromServerCookies();
  if (!auth.ok) {
    redirect("/admin/login");
  }

  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) {
    redirect("/admin/login");
  }

  const [{ data: conversationsData }, { count: customerMessagesCount }] =
    await Promise.all([
      supabaseAdmin
        .from("support_conversations")
        .select(
          "id, customer_id, customer_name, customer_phone, initial_problem, status, assigned_admin_id, last_message_preview, unread_customer_count, created_at, updated_at, last_message_at, closed_at"
        )
        .order("last_message_at", { ascending: false })
        .limit(200),
      supabaseAdmin
        .from("support_messages")
        .select("id", { count: "exact", head: true })
        .eq("sender_type", "customer"),
    ]);

  return (
    <SupportAdminDashboard
      adminDisplayName={auth.admin.displayName}
      adminRole={auth.admin.role}
      initialConversations={(conversationsData ?? []) as SupportConversation[]}
      initialTotalCustomerMessages={customerMessagesCount ?? 0}
    />
  );
}
