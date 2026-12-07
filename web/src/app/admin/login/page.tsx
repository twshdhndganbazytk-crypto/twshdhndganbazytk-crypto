"use client";

import { useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import { AlertCircle, Lock, Mail, ShieldCheck } from "lucide-react";
import { createSupabaseBrowserClient } from "@/lib/supabase/client";
import { getPublicSupabaseConfig } from "@/lib/supabase/config";

export default function AdminLoginPage() {
  const router = useRouter();
  const config = getPublicSupabaseConfig();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setErrorMsg(null);

    const supabase = createSupabaseBrowserClient();
    if (!supabase) {
      setErrorMsg(
        "پیکربندی Supabase در متغیرهای محیطی وب‌سایت تکمیل نشده است."
      );
      return;
    }

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !password) {
      setErrorMsg("لطفاً ایمیل و رمز عبور مدیر را وارد کنید.");
      return;
    }

    setLoading(true);
    try {
      const { data, error } = await supabase.auth.signInWithPassword({
        email: trimmedEmail,
        password,
      });

      if (error || !data.user) {
        setErrorMsg("ایمیل یا رمز عبور نادرست است.");
        return;
      }

      // Server-verified role check in public.admin_users (never trust client metadata)
      const { data: adminRow, error: adminErr } = await supabase
        .from("admin_users")
        .select("user_id, role, is_active")
        .eq("user_id", data.user.id)
        .eq("is_active", true)
        .maybeSingle();

      if (adminErr || !adminRow) {
        await supabase.auth.signOut();
        setErrorMsg("این حساب کاربری مجوز دسترسی به پنل مدیریت پشتیبانی را ندارد.");
        return;
      }

      router.replace("/admin/support");
      router.refresh();
    } catch {
      setErrorMsg("خطا در برقراری ارتباط با سرویس احراز هویت.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-tak1-bg px-4 py-12">
      {/* Subtle radial glow accents */}
      <div className="pointer-events-none absolute -top-32 right-1/4 h-96 w-96 rounded-full bg-tak1-blue/15 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-32 left-1/4 h-96 w-96 rounded-full bg-tak1-purple/15 blur-3xl" />

      <div className="relative z-10 w-full max-w-md rounded-3xl border border-tak1-border bg-tak1-surface/95 p-8 shadow-2xl backdrop-blur">
        <div className="mb-6 flex flex-col items-center text-center">
          <div className="mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-br from-tak1-gold via-tak1-blue to-tak1-purple shadow-lg shadow-tak1-blue/25">
            <ShieldCheck className="h-7 w-7 text-white" />
          </div>
          <h1 className="text-xl font-bold text-white">
            ورود مدیر پشتیبانی همراه تک۱
          </h1>
          <p className="mt-1.5 text-sm text-slate-400">
            دسترسی اختصاصی مدیریت و پاسخ‌گویی آنلاین به پیام‌های کاربران
          </p>
        </div>

        {!config.isConfigured && (
          <div className="mb-5 rounded-2xl border border-amber-500/40 bg-amber-500/10 p-3.5 text-xs leading-6 text-amber-200">
            متغیرهای <code className="font-mono">NEXT_PUBLIC_SUPABASE_URL</code> و{" "}
            <code className="font-mono">NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY</code>{" "}
            هنوز تنظیم نشده‌اند.
          </div>
        )}

        {errorMsg && (
          <div className="mb-5 flex items-start gap-2.5 rounded-2xl border border-rose-500/40 bg-rose-500/10 p-3.5 text-sm text-rose-200">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
            <span>{errorMsg}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label
              htmlFor="admin-email"
              className="mb-1.5 block text-xs font-medium text-slate-300"
            >
              ایمیل مدیر
            </label>
            <div className="relative">
              <Mail className="pointer-events-none absolute right-3.5 top-3.5 h-4 w-4 text-slate-400" />
              <input
                id="admin-email"
                type="email"
                dir="ltr"
                required
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="admin@yourdomain.com"
                className="w-full rounded-xl border border-tak1-border bg-tak1-card py-2.5 pl-4 pr-10 text-sm text-white placeholder-slate-500 outline-none transition focus:border-tak1-blue focus:ring-2 focus:ring-tak1-blue/30"
              />
            </div>
          </div>

          <div>
            <label
              htmlFor="admin-password"
              className="mb-1.5 block text-xs font-medium text-slate-300"
            >
              رمز عبور
            </label>
            <div className="relative">
              <Lock className="pointer-events-none absolute right-3.5 top-3.5 h-4 w-4 text-slate-400" />
              <input
                id="admin-password"
                type="password"
                dir="ltr"
                required
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className="w-full rounded-xl border border-tak1-border bg-tak1-card py-2.5 pl-4 pr-10 text-sm text-white placeholder-slate-500 outline-none transition focus:border-tak1-blue focus:ring-2 focus:ring-tak1-blue/30"
              />
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="mt-2 flex w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-l from-tak1-blue to-tak1-purple px-4 py-3 text-sm font-bold text-white shadow-lg shadow-tak1-blue/20 transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {loading ? "در حال بررسی..." : "ورود به پنل پشتیبانی"}
          </button>
        </form>

        <p className="mt-6 text-center text-xs leading-5 text-slate-500">
          ثبت‌نام عمومی برای امنیت پنل غیرفعال است. حساب مدیر باید از طریق
          Supabase Auth و جدول <span className="font-mono">admin_users</span> تعریف شود.
        </p>
      </div>
    </main>
  );
}
