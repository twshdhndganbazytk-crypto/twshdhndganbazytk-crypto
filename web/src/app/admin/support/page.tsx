import { redirect } from "next/navigation";
import { createSupabaseServerClient } from "@/lib/supabase/server";
import { getPublicSupabaseConfig } from "@/lib/supabase/config";
import type { SupportConversation } from "@/lib/types";
import SupportAdminDashboard from "@/components/SupportAdminDashboard";

export const dynamic = "force-dynamic";

export default async function AdminSupportPage() {
  const config = getPublicSupabaseConfig();

  if (!config.isConfigured) {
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
            </code>{" "}
            و{" "}
            <code className="rounded bg-tak1-card px-1.5 py-0.5 font-mono text-xs text-tak1-blue">
              NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY
            </code>{" "}
            را در محیط Vercel یا <code className="font-mono text-xs">.env.local</code>{" "}
            تنظیم کنید و با حساب مدیر ثبت‌شده وارد شوید.
          </p>
        </div>
      </main>
    );
  }

  const supabase = await createSupabaseServerClient();
  if (!supabase) {
    redirect("/admin/login");
  }

  const {
    data: { user },
  } = await supabase.auth.getUser();

  if (!user) {
    redirect("/admin/login");
  }

  const { data: adminRecord } = await supabase
    .from("admin_users")
    .select("user_id, role, display_name, is_active")
    .eq("user_id", user.id)
    .eq("is_active", true)
    .maybeSingle();

  if (!adminRecord) {
    redirect("/admin/login");
  }

  const [{ data: conversationsData }, { count: customerMessagesCount }] =
    await Promise.all([
      supabase
        .from("support_conversations")
        .select(
          "id, customer_id, customer_name, customer_phone, initial_problem, status, assigned_admin_id, last_message_preview, unread_customer_count, created_at, updated_at, last_message_at, closed_at"
        )
        .order("last_message_at", { ascending: false })
        .limit(200),
      supabase
        .from("support_messages")
        .select("id", { count: "exact", head: true })
        .eq("sender_type", "customer"),
    ]);

  return (
    <SupportAdminDashboard
      adminEmail={user.email ?? ""}
      adminDisplayName={adminRecord.display_name || user.email || "مدیر پشتیبانی"}
      adminRole={adminRecord.role}
      initialConversations={(conversationsData ?? []) as SupportConversation[]}
      initialTotalCustomerMessages={customerMessagesCount ?? 0}
    />
  );
}
