"use client";

import { useEffect, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  browserSupportsWebAuthn,
  startAuthentication,
  startRegistration,
  WebAuthnError,
} from "@simplewebauthn/browser";
import {
  AlertCircle,
  CheckCircle2,
  Fingerprint,
  KeyRound,
  ShieldCheck,
  Smartphone,
} from "lucide-react";

interface PasskeyAuthViewProps {
  isConfigured: boolean;
  hasEnrolledPasskey: boolean;
  hasActiveAdmin: boolean;
  hasBootstrapSecret: boolean;
  migrationRequired: boolean;
  schemaErrorCode?: string;
  oauthError?: string;
}

function mapOAuthErrorToPersian(code?: string): string | null {
  switch (code) {
    case "provider_disabled":
      return "ورود با Google هنوز در بخش Authentication ← Providers در داشبورد Supabase فعال نشده است. Google را فعال کنید و آدرس بازگشت /api/admin/oauth/callback را در URL Configuration ثبت نمایید.";
    case "not_admin":
      return "این حساب Google به‌عنوان مدیر فعال در جدول public.admin_users ثبت نشده است.";
    case "oauth_denied":
      return "فرآیند ورود با حساب Google لغو شد.";
    case "exchange_failed":
    case "missing_code":
    case "oauth_start_failed":
      return "اتصال به احراز هویت Google کامل نشد. تنظیمات Redirect URL را در Supabase بررسی کرده و دوباره تلاش کنید.";
    case "db_error":
    case "not_configured":
      return "خطا در بررسی مجوز مدیر در سرور Supabase.";
    default:
      return null;
  }
}

function mapWebAuthnErrorToPersian(err: unknown): string {
  if (err instanceof WebAuthnError) {
    if (err.code === "ERROR_CEREMONY_ABORTED" || err.name === "AbortError") {
      return "فرایند کلید عبور لغو شد.";
    }
    if (err.name === "NotAllowedError") {
      return "درخواست کلید عبور توسط کاربر لغو شد یا زمان آن به پایان رسید.";
    }
    if (err.name === "InvalidStateError") {
      return "این کلید عبور قبلاً روی این دستگاه ثبت شده است.";
    }
    if (err.name === "SecurityError") {
      return "مرورگر اجازه اجرای WebAuthn را نداد (آدرس باید HTTPS یا localhost معتبر باشد).";
    }
  }
  if (err instanceof Error && err.message.trim()) {
    return err.message.trim();
  }
  return "احراز هویت با کلید عبور ناموفق بود.";
}

export default function PasskeyAuthView({
  isConfigured,
  hasEnrolledPasskey,
  hasActiveAdmin,
  hasBootstrapSecret,
  migrationRequired,
  schemaErrorCode,
  oauthError,
}: PasskeyAuthViewProps) {
  const router = useRouter();

  const [webAuthnSupported, setWebAuthnSupported] = useState(true);
  const [setupCode, setSetupCode] = useState("");
  const [deviceLabel, setDeviceLabel] = useState("دستگاه اصلی مدیر");
  const [showPasskeyOption, setShowPasskeyOption] = useState(false);
  const [busy, setBusy] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(() =>
    mapOAuthErrorToPersian(oauthError)
  );
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  useEffect(() => {
    setWebAuthnSupported(browserSupportsWebAuthn());
    if (typeof window !== "undefined") {
      const url = new URL(window.location.href);
      const urlSetup = url.searchParams.get("setup")?.trim() ?? "";
      if (urlSetup) {
        setSetupCode(urlSetup);
        url.searchParams.delete("setup");
        window.history.replaceState({}, "", url.pathname + url.search);
      }
    }
  }, []);

  async function handlePasskeySignIn() {
    setErrorMsg(null);
    setStatusMsg(null);
    if (!webAuthnSupported) {
      setErrorMsg(
        "این مرورگر یا محیط از کلیدهای عبور (WebAuthn Passkey) پشتیبانی نمی‌کند."
      );
      return;
    }

    setBusy(true);
    try {
      const optRes = await fetch("/api/admin/passkey/auth/options", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
      });
      const optData = (await optRes.json()) as {
        challengeId?: string;
        options?: Parameters<typeof startAuthentication>[0]["optionsJSON"];
        error?: string;
      };
      if (!optRes.ok || !optData.challengeId || !optData.options) {
        throw new Error(optData.error || "خطا در دریافت چالش ورود Passkey.");
      }

      const assertionResponse = await startAuthentication({
        optionsJSON: optData.options,
      });

      const verifyRes = await fetch("/api/admin/passkey/auth/verify", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          challengeId: optData.challengeId,
          assertionResponse,
        }),
      });
      const verifyData = (await verifyRes.json()) as {
        ok?: boolean;
        error?: string;
      };
      if (!verifyRes.ok || !verifyData.ok) {
        throw new Error(verifyData.error || "تایید کلید عبور ناموفق بود.");
      }

      setStatusMsg("احراز هویت با موفقیت انجام شد. در حال ورود به پنل...");
      router.replace("/admin/support");
      router.refresh();
    } catch (err) {
      setErrorMsg(mapWebAuthnErrorToPersian(err));
    } finally {
      setBusy(false);
    }
  }

  async function handleInitialEnrollment(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setErrorMsg(null);
    setStatusMsg(null);

    if (!webAuthnSupported) {
      setErrorMsg(
        "این مرورگر یا محیط از کلیدهای عبور (WebAuthn Passkey) پشتیبانی نمی‌کند."
      );
      return;
    }
    const cleanCode = setupCode.trim();
    if (hasBootstrapSecret && !cleanCode) {
      setErrorMsg("لطفاً کد راه‌اندازی یک‌بارمصرف را وارد کنید.");
      return;
    }

    setBusy(true);
    try {
      const optRes = await fetch("/api/admin/passkey/register/options", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          ...(hasBootstrapSecret ? { setupCode: cleanCode } : {}),
          deviceLabel: deviceLabel.trim(),
        }),
      });
      const optData = (await optRes.json()) as {
        challengeId?: string;
        options?: Parameters<typeof startRegistration>[0]["optionsJSON"];
        error?: string;
      };
      if (!optRes.ok || !optData.challengeId || !optData.options) {
        throw new Error(optData.error || "خطا در آماده‌سازی ثبت کلید عبور.");
      }

      const attestationResponse = await startRegistration({
        optionsJSON: optData.options,
      });

      const verifyRes = await fetch("/api/admin/passkey/register/verify", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          ...(hasBootstrapSecret ? { setupCode: cleanCode } : {}),
          challengeId: optData.challengeId,
          attestationResponse,
          deviceLabel: deviceLabel.trim(),
        }),
      });
      const verifyData = (await verifyRes.json()) as {
        ok?: boolean;
        error?: string;
      };
      if (!verifyRes.ok || !verifyData.ok) {
        throw new Error(verifyData.error || "ثبت اولیه کلید عبور ناموفق بود.");
      }

      setStatusMsg("اولین کلید عبور مدیر ثبت شد. در حال ورود به داشبورد...");
      router.replace("/admin/support");
      router.refresh();
    } catch (err) {
      setErrorMsg(mapWebAuthnErrorToPersian(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-tak1-bg px-4 py-12">
      <div className="pointer-events-none absolute -top-32 right-1/4 h-96 w-96 rounded-full bg-tak1-blue/15 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-32 left-1/4 h-96 w-96 rounded-full bg-tak1-purple/15 blur-3xl" />

      <div className="relative z-10 w-full max-w-md rounded-3xl border border-tak1-border bg-tak1-surface/95 p-8 shadow-2xl backdrop-blur">
        <div className="mb-6 flex flex-col items-center text-center">
          <div className="mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-br from-tak1-gold via-tak1-blue to-tak1-purple shadow-lg shadow-tak1-blue/25">
            <ShieldCheck className="h-7 w-7 text-white" />
          </div>
          <h1 className="text-xl font-bold text-white">
            پنل مدیریت پشتیبانی همراه تک۱
          </h1>
          <p className="mt-1.5 text-sm text-slate-400">
            ورود مستقیم مدیران تاییدشده بدون وارد کردن رمز عبور و کد
          </p>
        </div>

        {!isConfigured ? (
          <div className="rounded-2xl border border-amber-500/40 bg-amber-500/10 p-4 text-xs leading-6 text-amber-200">
            متغیرهای سروری Supabase (<code className="font-mono">NEXT_PUBLIC_SUPABASE_URL</code>،{" "}
            <code className="font-mono">NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY</code> و{" "}
            <code className="font-mono">SUPABASE_SERVICE_ROLE_KEY</code>) هنوز پیکربندی
            نشده‌اند.
          </div>
        ) : migrationRequired ? (
          <div className="rounded-2xl border border-amber-500/40 bg-amber-500/10 p-4 text-xs leading-6 text-amber-200">
            <p className="font-bold text-amber-100">
              جداول Passkey هنوز در پایگاه‌داده Supabase ساخته نشده‌اند
              {schemaErrorCode ? ` (${schemaErrorCode})` : ""}.
            </p>
            <p className="mt-2">
              فایل{" "}
              <code className="font-mono text-white">
                supabase/migrations/202612070003_tak1_admin_passkeys.sql
              </code>{" "}
              را در بخش <strong>SQL Editor</strong> پروژه Supabase خود اجرا کنید
              و سپس این صفحه را تازه‌سازی نمایید.
            </p>
          </div>
        ) : !hasActiveAdmin ? (
          <div className="rounded-2xl border border-amber-500/40 bg-amber-500/10 p-4 text-xs leading-6 text-amber-200">
            هنوز هیچ مدیر فعالی در جدول{" "}
            <code className="font-mono">public.admin_users</code> ثبت نشده است.
            ابتدا حساب مدیر را در Supabase بسازید و در جدول{" "}
            <code className="font-mono">admin_users</code> فعال کنید.
          </div>
        ) : (
          <>
            {!webAuthnSupported && (
              <div className="mb-4 rounded-2xl border border-rose-500/40 bg-rose-500/10 p-3.5 text-xs leading-6 text-rose-200">
                مرورگر فعلی از WebAuthn Passkey پشتیبانی نمی‌کند. لطفاً از مرورگر
                به‌روز در HTTPS یا localhost استفاده کنید.
              </div>
            )}

            {errorMsg && (
              <div className="mb-4 flex items-start gap-2.5 rounded-2xl border border-rose-500/40 bg-rose-500/10 p-3.5 text-sm text-rose-200">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                <span>{errorMsg}</span>
              </div>
            )}

            {statusMsg && (
              <div className="mb-4 flex items-start gap-2.5 rounded-2xl border border-emerald-500/40 bg-emerald-500/10 p-3.5 text-sm text-emerald-200">
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                <span>{statusMsg}</span>
              </div>
            )}

            <div className="space-y-4">
              <div className="rounded-2xl border border-tak1-blue/30 bg-tak1-blue/10 p-3.5 text-xs leading-6 text-blue-200">
                بدون نیاز به رمز عبور، کد یا پنجره گذرکلید: فقط با یک کلیک روی
                دکمه زیر با حساب Google خودتان وارد شوید. نشست شما تا ۳۰ روز
                به‌صورت پایدار حفظ می‌شود.
              </div>

              <a
                href="/api/admin/oauth/google"
                className="flex w-full items-center justify-center gap-2.5 rounded-xl bg-gradient-to-l from-tak1-blue to-tak1-purple px-4 py-3.5 text-sm font-bold text-white shadow-lg shadow-tak1-blue/25 transition hover:brightness-110"
              >
                <ShieldCheck className="h-5 w-5" />
                <span>ورود مستقیم با حساب Google</span>
              </a>

              <div className="pt-2 text-center">
                <button
                  type="button"
                  onClick={() => setShowPasskeyOption((prev) => !prev)}
                  className="text-xs text-slate-400 underline-offset-4 transition hover:text-slate-200 hover:underline"
                >
                  {showPasskeyOption
                    ? "بستن گزینه Passkey"
                    : "یا ورود / ثبت با Passkey (اختیاری)"}
                </button>
              </div>
            </div>

            {showPasskeyOption && (
              <div className="mt-4 border-t border-tak1-border pt-4">
                {hasEnrolledPasskey ? (
                  <button
                    type="button"
                    disabled={busy || !webAuthnSupported}
                    onClick={() => void handlePasskeySignIn()}
                    className="flex w-full items-center justify-center gap-2.5 rounded-xl border border-tak1-border bg-tak1-card px-4 py-3 text-sm font-semibold text-slate-200 transition hover:border-tak1-blue hover:text-white disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    <Fingerprint className="h-5 w-5 text-tak1-blue" />
                    <span>
                      {busy
                        ? "در انتظار تایید دستگاه..."
                        : "ورود با Passkey ثبت‌شده"}
                    </span>
                  </button>
                ) : !hasBootstrapSecret ? (
                  <form onSubmit={handleInitialEnrollment} className="space-y-3">
                    <button
                      type="submit"
                      disabled={busy || !webAuthnSupported}
                      className="flex w-full items-center justify-center gap-2 rounded-xl border border-tak1-border bg-tak1-card px-4 py-3 text-sm font-semibold text-slate-200 transition hover:border-tak1-blue hover:text-white disabled:cursor-not-allowed disabled:opacity-60"
                    >
                      <Fingerprint className="h-5 w-5 text-tak1-blue" />
                      <span>
                        {busy
                          ? "در حال ثبت کلید عبور..."
                          : "ثبت و ورود با Passkey"}
                      </span>
                    </button>
                  </form>
                ) : (
                  <form onSubmit={handleInitialEnrollment} className="space-y-4">
                    <div className="rounded-2xl border border-tak1-blue/30 bg-tak1-blue/10 p-3.5 text-xs leading-6 text-blue-200">
                      چون متغیر{" "}
                      <code className="font-mono">ADMIN_PASSKEY_SETUP_SECRET</code>{" "}
                      تنظیم شده است، برای ثبت Passkey کد راه‌اندازی را وارد کنید.
                    </div>

                    <div>
                      <label
                        htmlFor="setup-code"
                        className="mb-1.5 block text-xs font-medium text-slate-300"
                      >
                        کد راه‌اندازی یک‌بارمصرف سرور
                      </label>
                      <div className="relative">
                        <KeyRound className="pointer-events-none absolute right-3.5 top-3.5 h-4 w-4 text-slate-400" />
                        <input
                          id="setup-code"
                          type="password"
                          dir="ltr"
                          required
                          autoComplete="off"
                          value={setupCode}
                          onChange={(e) => setSetupCode(e.target.value)}
                          placeholder="ADMIN_PASSKEY_SETUP_SECRET"
                          className="w-full rounded-xl border border-tak1-border bg-tak1-card py-2.5 pl-4 pr-10 text-sm text-white placeholder-slate-500 outline-none transition focus:border-tak1-blue focus:ring-2 focus:ring-tak1-blue/30"
                        />
                      </div>
                    </div>

                    <div>
                      <label
                        htmlFor="device-label"
                        className="mb-1.5 block text-xs font-medium text-slate-300"
                      >
                        نام دستگاه کلید عبور (اختیاری)
                      </label>
                      <div className="relative">
                        <Smartphone className="pointer-events-none absolute right-3.5 top-3.5 h-4 w-4 text-slate-400" />
                        <input
                          id="device-label"
                          type="text"
                          maxLength={80}
                          value={deviceLabel}
                          onChange={(e) => setDeviceLabel(e.target.value)}
                          placeholder="مثلاً گوشی یا لپ‌تاپ مدیر"
                          className="w-full rounded-xl border border-tak1-border bg-tak1-card py-2.5 pl-4 pr-10 text-sm text-white placeholder-slate-500 outline-none transition focus:border-tak1-blue focus:ring-2 focus:ring-tak1-blue/30"
                        />
                      </div>
                    </div>

                    <button
                      type="submit"
                      disabled={busy || !webAuthnSupported}
                      className="mt-2 flex w-full items-center justify-center gap-2 rounded-xl border border-tak1-border bg-tak1-card px-4 py-3 text-sm font-semibold text-white transition hover:border-tak1-blue disabled:cursor-not-allowed disabled:opacity-60"
                    >
                      <Fingerprint className="h-5 w-5 text-tak1-blue" />
                      <span>
                        {busy
                          ? "در حال ثبت کلید عبور..."
                          : "ثبت اولین کلید عبور (Passkey)"}
                      </span>
                    </button>
                  </form>
                )}
              </div>
            )}
          </>
        )}

        <p className="mt-6 text-center text-xs leading-5 text-slate-500">
          ورود با ایمیل و رمز عبور غیرفعال شده است. دسترسی فقط برای مدیران فعال در{" "}
          <span className="font-mono">admin_users</span> مجاز است.
        </p>
      </div>
    </main>
  );
}
