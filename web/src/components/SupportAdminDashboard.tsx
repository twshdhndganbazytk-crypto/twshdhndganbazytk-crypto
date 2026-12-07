"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { startRegistration, WebAuthnError } from "@simplewebauthn/browser";
import {
  AlertCircle,
  Check,
  CheckCheck,
  ChevronLeft,
  ChevronRight,
  Clock,
  Fingerprint,
  Inbox,
  KeyRound,
  Lock,
  LogOut,
  MessageSquare,
  Phone,
  Plus,
  RefreshCw,
  Search,
  Send,
  Shield,
  Trash2,
  Unlock,
  User,
  Wifi,
  WifiOff,
  X,
} from "lucide-react";
import {
  computeSupportStats,
  filterSortPaginateConversations,
  formatJalaliDateTime,
  formatPersianTime,
  mergeMessageOrdered,
  upsertConversationOrdered,
} from "@/lib/support-logic";
import {
  STATUS_META,
  type SupportConversation,
  type SupportConversationStatus,
  type SupportMessage,
} from "@/lib/types";

interface SupportAdminDashboardProps {
  adminDisplayName: string;
  adminRole: string;
  initialConversations: SupportConversation[];
  initialTotalCustomerMessages: number;
}

interface EnrolledPasskeyItem {
  id: string;
  label: string;
  device_type: string;
  backed_up: boolean;
  created_at: string;
  last_used_at: string | null;
}

type RealtimeConnectionState = "connecting" | "connected" | "disconnected";

const PAGE_SIZE = 15;

export default function SupportAdminDashboard({
  adminDisplayName,
  adminRole,
  initialConversations,
  initialTotalCustomerMessages,
}: SupportAdminDashboardProps) {
  const router = useRouter();

  const [conversations, setConversations] =
    useState<SupportConversation[]>(initialConversations);
  const [totalCustomerMessages, setTotalCustomerMessages] = useState<number>(
    initialTotalCustomerMessages
  );
  const [selectedId, setSelectedId] = useState<string | null>(
    initialConversations[0]?.id ?? null
  );
  const [messages, setMessages] = useState<SupportMessage[]>([]);
  const [loadingMessages, setLoadingMessages] = useState<boolean>(false);

  const [searchQuery, setSearchQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState<
    "all" | SupportConversationStatus
  >("all");
  const [currentPage, setCurrentPage] = useState(1);

  const [replyText, setReplyText] = useState("");
  const [sendingReply, setSendingReply] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);
  const [realtimeState, setRealtimeState] =
    useState<RealtimeConnectionState>("connecting");
  const [mobileShowChat, setMobileShowChat] = useState(false);

  // Passkey device management modal state
  const [passkeyModalOpen, setPasskeyModalOpen] = useState(false);
  const [enrolledPasskeys, setEnrolledPasskeys] = useState<
    EnrolledPasskeyItem[]
  >([]);
  const [loadingPasskeys, setLoadingPasskeys] = useState(false);
  const [newDeviceLabel, setNewDeviceLabel] = useState("دستگاه پشتیبان مدیر");
  const [addingPasskey, setAddingPasskey] = useState(false);
  const [passkeyModalMsg, setPasskeyModalMsg] = useState<string | null>(null);
  const [passkeyModalErr, setPasskeyModalErr] = useState<string | null>(null);

  const selectedIdRef = useRef<string | null>(selectedId);
  selectedIdRef.current = selectedId;

  const conversationsRef = useRef<SupportConversation[]>(conversations);
  conversationsRef.current = conversations;

  const messagesEndRef = useRef<HTMLDivElement | null>(null);

  const selectedConversation = useMemo(
    () => conversations.find((c) => c.id === selectedId) ?? null,
    [conversations, selectedId]
  );

  const stats = useMemo(
    () => computeSupportStats(conversations, totalCustomerMessages),
    [conversations, totalCustomerMessages]
  );

  const inboxPage = useMemo(
    () =>
      filterSortPaginateConversations(conversations, {
        search: searchQuery,
        statusFilter,
        page: currentPage,
        pageSize: PAGE_SIZE,
      }),
    [conversations, searchQuery, statusFilter, currentPage]
  );

  const handleAuthRedirectIfUnauthorized = useCallback(
    (status: number) => {
      if (status === 401 || status === 403) {
        router.replace("/admin/login");
        router.refresh();
        return true;
      }
      return false;
    },
    [router]
  );

  const callAdminAction = useCallback(
    async (payload: Record<string, unknown>) => {
      const res = await fetch("/api/admin/support/action", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      const json = (await res.json().catch(() => ({}))) as Record<
        string,
        unknown
      >;

      if (!res.ok) {
        if (handleAuthRedirectIfUnauthorized(res.status)) {
          throw new Error("نشست مدیر منقضی شده است.");
        }
        const errText =
          typeof json.error === "string" && json.error.trim()
            ? json.error.trim()
            : "خطا در اجرای عملیات پشتیبانی";
        throw new Error(errText);
      }
      return json;
    },
    [handleAuthRedirectIfUnauthorized]
  );

  const refreshInbox = useCallback(async () => {
    setErrorBanner(null);
    try {
      const res = await fetch("/api/admin/support/inbox", {
        cache: "no-store",
      });
      const json = (await res.json().catch(() => ({}))) as {
        conversations?: SupportConversation[];
        totalCustomerMessages?: number;
        error?: string;
      };
      if (!res.ok) {
        if (handleAuthRedirectIfUnauthorized(res.status)) return;
        setErrorBanner(
          json.error || "خطا در بارگذاری لیست گفتگوها از پایگاه‌داده."
        );
        return;
      }
      if (Array.isArray(json.conversations)) {
        setConversations(json.conversations);
      }
      if (typeof json.totalCustomerMessages === "number") {
        setTotalCustomerMessages(json.totalCustomerMessages);
      }
    } catch {
      setErrorBanner("خطا در برقراری ارتباط با سرور برای بارگذاری گفتگوها.");
    }
  }, [handleAuthRedirectIfUnauthorized]);

  const loadConversationMessages = useCallback(
    async (conversationId: string) => {
      setLoadingMessages(true);
      setErrorBanner(null);
      try {
        const res = await fetch(
          `/api/admin/support/messages?conversationId=${encodeURIComponent(
            conversationId
          )}`,
          { cache: "no-store" }
        );
        const json = (await res.json().catch(() => ({}))) as {
          messages?: SupportMessage[];
          error?: string;
        };
        if (!res.ok) {
          if (handleAuthRedirectIfUnauthorized(res.status)) return;
          setErrorBanner(
            json.error || "بارگذاری تاریخچه پیام‌ها با خطا مواجه شد."
          );
          return;
        }
        setMessages(json.messages ?? []);

        const conv = conversationsRef.current.find(
          (c) => c.id === conversationId
        );
        if (conv && conv.unread_customer_count > 0) {
          await callAdminAction({
            action: "mark_read",
            conversationId,
          }).catch(() => {});
          setConversations((prev) =>
            prev.map((c) =>
              c.id === conversationId ? { ...c, unread_customer_count: 0 } : c
            )
          );
        }
      } finally {
        setLoadingMessages(false);
      }
    },
    [callAdminAction, handleAuthRedirectIfUnauthorized]
  );

  useEffect(() => {
    if (selectedId) {
      void loadConversationMessages(selectedId);
    } else {
      setMessages([]);
    }
  }, [selectedId, loadConversationMessages]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages.length, selectedId]);

  // Server-Authenticated SSE Realtime Stream (no tokens exposed to browser JS)
  useEffect(() => {
    setRealtimeState("connecting");
    const eventSource = new EventSource("/api/admin/support/stream");
    let wasDisconnected = false;

    eventSource.addEventListener("status", (evt) => {
      try {
        const payload = JSON.parse((evt as MessageEvent).data) as {
          state?: RealtimeConnectionState;
        };
        const nextState = payload.state ?? "connecting";
        setRealtimeState(nextState);
        if (nextState === "connected" && wasDisconnected) {
          wasDisconnected = false;
          void refreshInbox();
          if (selectedIdRef.current) {
            void loadConversationMessages(selectedIdRef.current);
          }
        }
        if (nextState === "disconnected") {
          wasDisconnected = true;
        }
      } catch {
        // Ignore malformed status event
      }
    });

    eventSource.addEventListener("conversation", (evt) => {
      try {
        const payload = JSON.parse((evt as MessageEvent).data) as {
          record?: SupportConversation;
        };
        if (payload.record) {
          setConversations((prev) =>
            upsertConversationOrdered(prev, payload.record!)
          );
        }
      } catch {
        // Ignore malformed conversation event
      }
    });

    eventSource.addEventListener("message", (evt) => {
      try {
        const payload = JSON.parse((evt as MessageEvent).data) as {
          eventType?: string;
          record?: SupportMessage;
        };
        const incoming = payload.record;
        if (!incoming) return;

        if (
          payload.eventType === "INSERT" &&
          incoming.sender_type === "customer"
        ) {
          setTotalCustomerMessages((c) => c + 1);
        }
        if (selectedIdRef.current === incoming.conversation_id) {
          setMessages((prev) => mergeMessageOrdered(prev, incoming));
          if (
            payload.eventType === "INSERT" &&
            incoming.sender_type === "customer"
          ) {
            void callAdminAction({
              action: "mark_read",
              conversationId: incoming.conversation_id,
            }).catch(() => {});
          }
        }
      } catch {
        // Ignore malformed message event
      }
    });

    eventSource.addEventListener("auth_revoked", () => {
      eventSource.close();
      router.replace("/admin/login");
      router.refresh();
    });

    eventSource.onerror = () => {
      wasDisconnected = true;
      setRealtimeState("disconnected");
    };

    return () => {
      eventSource.close();
    };
  }, [callAdminAction, loadConversationMessages, refreshInbox, router]);

  async function handleSendReply() {
    if (!selectedId || !replyText.trim() || sendingReply) return;
    if (selectedConversation?.status === "closed") {
      setErrorBanner(
        "این گفتگو بسته شده است. برای ارسال پاسخ جدید ابتدا گفتگو را بازگشایی کنید."
      );
      return;
    }
    const textToSend = replyText.trim();
    if (textToSend.length > 1000) {
      setErrorBanner("طول پیام نباید بیشتر از ۱۰۰۰ کاراکتر باشد.");
      return;
    }

    setSendingReply(true);
    setErrorBanner(null);
    const clientMessageId = crypto.randomUUID();
    try {
      const res = await callAdminAction({
        action: "reply",
        conversationId: selectedId,
        messageText: textToSend,
        clientMessageId,
      });
      setReplyText("");
      if (res.message) {
        setMessages((prev) =>
          mergeMessageOrdered(prev, res.message as SupportMessage)
        );
      }
      await refreshInbox();
    } catch (err) {
      setErrorBanner(
        err instanceof Error ? err.message : "ارسال پاسخ با خطا مواجه شد."
      );
    } finally {
      setSendingReply(false);
    }
  }

  async function handleStatusChange(nextStatus: SupportConversationStatus) {
    if (!selectedId || updatingStatus) return;
    setUpdatingStatus(true);
    setErrorBanner(null);
    try {
      const res = await callAdminAction({
        action: "update_status",
        conversationId: selectedId,
        status: nextStatus,
      });
      if (res.conversation) {
        setConversations((prev) =>
          upsertConversationOrdered(prev, res.conversation as SupportConversation)
        );
      }
    } catch (err) {
      setErrorBanner(
        err instanceof Error ? err.message : "تغییر وضعیت گفتگو ناموفق بود."
      );
    } finally {
      setUpdatingStatus(false);
    }
  }

  async function handleSignOut() {
    await fetch("/api/admin/session/logout", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
    }).catch(() => {});
    router.replace("/admin/login");
    router.refresh();
  }

  const loadEnrolledPasskeys = useCallback(async () => {
    setLoadingPasskeys(true);
    setPasskeyModalErr(null);
    try {
      const res = await fetch("/api/admin/passkey", { cache: "no-store" });
      const json = (await res.json().catch(() => ({}))) as {
        passkeys?: EnrolledPasskeyItem[];
        error?: string;
      };
      if (!res.ok) {
        if (handleAuthRedirectIfUnauthorized(res.status)) return;
        setPasskeyModalErr(json.error || "خطا در دریافت لیست کلیدهای عبور.");
        return;
      }
      setEnrolledPasskeys(json.passkeys ?? []);
    } finally {
      setLoadingPasskeys(false);
    }
  }, [handleAuthRedirectIfUnauthorized]);

  async function handleAddPasskey() {
    setPasskeyModalErr(null);
    setPasskeyModalMsg(null);
    setAddingPasskey(true);
    try {
      const optRes = await fetch("/api/admin/passkey/register/options", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ deviceLabel: newDeviceLabel.trim() }),
      });
      const optData = (await optRes.json()) as {
        challengeId?: string;
        options?: Parameters<typeof startRegistration>[0]["optionsJSON"];
        error?: string;
      };
      if (!optRes.ok || !optData.challengeId || !optData.options) {
        throw new Error(optData.error || "خطا در دریافت چالش ثبت کلید عبور.");
      }

      const attestationResponse = await startRegistration({
        optionsJSON: optData.options,
      });

      const verifyRes = await fetch("/api/admin/passkey/register/verify", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          challengeId: optData.challengeId,
          attestationResponse,
          deviceLabel: newDeviceLabel.trim(),
        }),
      });
      const verifyData = (await verifyRes.json()) as {
        ok?: boolean;
        error?: string;
      };
      if (!verifyRes.ok || !verifyData.ok) {
        throw new Error(verifyData.error || "ثبت کلید عبور جدید ناموفق بود.");
      }

      setPasskeyModalMsg("کلید عبور جدید با موفقیت اضافه شد.");
      await loadEnrolledPasskeys();
    } catch (err) {
      if (err instanceof WebAuthnError && err.name === "NotAllowedError") {
        setPasskeyModalErr("درخواست ثبت کلید عبور توسط کاربر لغو شد.");
      } else {
        setPasskeyModalErr(
          err instanceof Error ? err.message : "خطا در افزودن کلید عبور."
        );
      }
    } finally {
      setAddingPasskey(false);
    }
  }

  async function handleDeletePasskey(passkeyId: string) {
    setPasskeyModalErr(null);
    setPasskeyModalMsg(null);
    const res = await fetch("/api/admin/passkey", {
      method: "DELETE",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passkeyId }),
    });
    const json = (await res.json().catch(() => ({}))) as { error?: string };
    if (!res.ok) {
      setPasskeyModalErr(json.error || "خطا در حذف کلید عبور.");
      return;
    }
    setPasskeyModalMsg("کلید عبور انتخاب‌شده حذف شد.");
    await loadEnrolledPasskeys();
  }

  return (
    <div className="flex min-h-screen flex-col bg-tak1-bg text-slate-100">
      {/* Top Navigation Header */}
      <header className="sticky top-0 z-20 border-b border-tak1-border bg-tak1-surface/95 px-4 py-3 backdrop-blur md:px-6">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-to-br from-tak1-gold via-tak1-blue to-tak1-purple shadow-md shadow-tak1-blue/20">
              <Shield className="h-5 w-5 text-white" />
            </div>
            <div>
              <h1 className="text-base font-bold text-white md:text-lg">
                مرکز پشتیبانی همراه تک۱
              </h1>
              <p className="text-xs text-slate-400">
                مدیریت متمرکز و هم‌زمان گفتگوهای کاربران اپلیکیشن
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {/* Realtime Status Badge */}
            <div
              className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium ${
                realtimeState === "connected"
                  ? "border-emerald-500/35 bg-emerald-500/10 text-emerald-300"
                  : realtimeState === "connecting"
                  ? "border-blue-500/35 bg-blue-500/10 text-blue-300"
                  : "border-rose-500/35 bg-rose-500/10 text-rose-300"
              }`}
            >
              {realtimeState === "connected" ? (
                <Wifi className="h-3.5 w-3.5" />
              ) : (
                <WifiOff className="h-3.5 w-3.5" />
              )}
              <span>
                {realtimeState === "connected"
                  ? "همگام‌سازی زنده متصل"
                  : realtimeState === "connecting"
                  ? "در حال اتصال هم‌زمان..."
                  : "اتصال هم‌زمان قطع شد"}
              </span>
            </div>

            <div className="hidden items-center gap-2 rounded-xl border border-tak1-border bg-tak1-card px-3 py-1.5 text-xs text-slate-300 sm:flex">
              <User className="h-3.5 w-3.5 text-tak1-gold" />
              <span>{adminDisplayName}</span>
              <span className="rounded bg-tak1-elevated px-1.5 py-0.5 text-[10px] text-tak1-blue">
                {adminRole}
              </span>
            </div>

            <button
              type="button"
              onClick={() => {
                setPasskeyModalOpen(true);
                setPasskeyModalMsg(null);
                setPasskeyModalErr(null);
                void loadEnrolledPasskeys();
              }}
              className="inline-flex items-center gap-1.5 rounded-xl border border-tak1-blue/40 bg-tak1-blue/10 px-3 py-2 text-xs font-medium text-blue-200 transition hover:bg-tak1-blue/20"
            >
              <Fingerprint className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">کلیدهای عبور</span>
            </button>

            <button
              type="button"
              onClick={() => void refreshInbox()}
              title="به‌روزرسانی"
              className="inline-flex items-center gap-1.5 rounded-xl border border-tak1-border bg-tak1-card px-3 py-2 text-xs font-medium text-slate-200 transition hover:border-tak1-blue hover:text-white"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">به‌روزرسانی</span>
            </button>

            <button
              type="button"
              onClick={() => void handleSignOut()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-rose-500/30 bg-rose-500/10 px-3 py-2 text-xs font-medium text-rose-300 transition hover:bg-rose-500/20"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>خروج</span>
            </button>
          </div>
        </div>
      </header>

      <div className="mx-auto flex w-full max-w-7xl flex-1 flex-col gap-4 p-4 md:p-6">
        {errorBanner && (
          <div className="flex items-center justify-between gap-3 rounded-2xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-200">
            <div className="flex items-center gap-2">
              <AlertCircle className="h-4 w-4 shrink-0 text-rose-400" />
              <span>{errorBanner}</span>
            </div>
            <button
              type="button"
              onClick={() => setErrorBanner(null)}
              className="text-xs text-rose-300 underline"
            >
              بستن
            </button>
          </div>
        )}

        {/* Real Statistics Overview */}
        <section
          aria-label="آمار پشتیبانی"
          className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6"
        >
          <StatCard label="کل گفتگوها" value={stats.totalConversations} accent="blue" />
          <StatCard label="گفتگوهای جدید" value={stats.newConversations} accent="gold" />
          <StatCard
            label="در انتظار پاسخ"
            value={stats.unansweredConversations}
            accent="rose"
          />
          <StatCard label="گفتگوهای فعال" value={stats.activeConversations} accent="purple" />
          <StatCard label="بسته‌شده" value={stats.closedConversations} accent="slate" />
          <StatCard
            label="کل پیام‌های مشتریان"
            value={stats.totalCustomerMessages}
            accent="emerald"
          />
        </section>

        {/* Main Split Inbox + Chat Area */}
        <div className="grid min-h-[620px] flex-1 grid-cols-1 gap-4 lg:grid-cols-12">
          {/* Conversation Inbox */}
          <aside
            className={`${
              mobileShowChat ? "hidden lg:flex" : "flex"
            } flex-col overflow-hidden rounded-3xl border border-tak1-border bg-tak1-surface lg:col-span-5 xl:col-span-4`}
          >
            <div className="space-y-3 border-b border-tak1-border p-4">
              <div className="relative">
                <Search className="pointer-events-none absolute right-3 top-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => {
                    setSearchQuery(e.target.value);
                    setCurrentPage(1);
                  }}
                  placeholder="جستجو با نام، شماره تماس یا موضوع..."
                  className="w-full rounded-xl border border-tak1-border bg-tak1-card py-2.5 pl-3 pr-9 text-sm text-white placeholder-slate-500 outline-none focus:border-tak1-blue"
                />
              </div>

              <div className="flex flex-wrap gap-1.5">
                <FilterChip
                  active={statusFilter === "all"}
                  label="همه"
                  onClick={() => {
                    setStatusFilter("all");
                    setCurrentPage(1);
                  }}
                />
                {(Object.keys(STATUS_META) as SupportConversationStatus[]).map(
                  (key) => (
                    <FilterChip
                      key={key}
                      active={statusFilter === key}
                      label={STATUS_META[key].label}
                      onClick={() => {
                        setStatusFilter(key);
                        setCurrentPage(1);
                      }}
                    />
                  )
                )}
              </div>
            </div>

            <div className="flex-1 divide-y divide-tak1-border/60 overflow-y-auto">
              {inboxPage.items.length === 0 ? (
                <div className="flex h-64 flex-col items-center justify-center p-6 text-center text-slate-400">
                  <Inbox className="mb-3 h-10 w-10 text-slate-600" />
                  <p className="text-sm font-medium text-slate-300">
                    گفتگویی یافت نشد
                  </p>
                  <p className="mt-1 text-xs text-slate-500">
                    با ثبت اولین پیام از اپلیکیشن اندروید، گفتگو بلافاصله اینجا ظاهر می‌شود.
                  </p>
                </div>
              ) : (
                inboxPage.items.map((conv) => {
                  const active = conv.id === selectedId;
                  const meta = STATUS_META[conv.status];
                  return (
                    <button
                      key={conv.id}
                      type="button"
                      onClick={() => {
                        setSelectedId(conv.id);
                        setMobileShowChat(true);
                      }}
                      className={`w-full p-4 text-right transition ${
                        active
                          ? "border-r-4 border-r-tak1-blue bg-tak1-elevated/90"
                          : "hover:bg-tak1-card/60"
                      }`}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="truncate text-sm font-bold text-white">
                              {conv.customer_name}
                            </span>
                            {conv.unread_customer_count > 0 && (
                              <span className="rounded-full bg-tak1-blue px-2 py-0.5 text-[11px] font-bold text-white">
                                {conv.unread_customer_count}
                              </span>
                            )}
                          </div>
                          <p
                            dir="ltr"
                            className="mt-0.5 text-right text-xs text-tak1-gold/90"
                          >
                            {conv.customer_phone}
                          </p>
                        </div>
                        <span
                          className={`inline-flex shrink-0 items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${meta.badgeClass}`}
                        >
                          <span className={`h-1.5 w-1.5 rounded-full ${meta.dotClass}`} />
                          {meta.label}
                        </span>
                      </div>

                      <p className="mt-2 line-clamp-1 text-xs font-medium text-slate-200">
                        {conv.initial_problem}
                      </p>
                      <div className="mt-1.5 flex items-center justify-between gap-2 text-[11px] text-slate-400">
                        <span className="line-clamp-1">
                          {conv.last_message_preview || conv.initial_problem}
                        </span>
                        <span className="shrink-0 text-slate-500">
                          {formatJalaliDateTime(conv.last_message_at)}
                        </span>
                      </div>
                    </button>
                  );
                })
              )}
            </div>

            {inboxPage.totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-tak1-border px-4 py-2.5 text-xs text-slate-400">
                <button
                  type="button"
                  disabled={inboxPage.currentPage <= 1}
                  onClick={() => setCurrentPage((p) => Math.max(1, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg px-2 py-1 hover:bg-tak1-card disabled:opacity-40"
                >
                  <ChevronRight className="h-4 w-4" />
                  قبلی
                </button>
                <span>
                  صفحه {inboxPage.currentPage} از {inboxPage.totalPages}
                </span>
                <button
                  type="button"
                  disabled={inboxPage.currentPage >= inboxPage.totalPages}
                  onClick={() =>
                    setCurrentPage((p) => Math.min(inboxPage.totalPages, p + 1))
                  }
                  className="inline-flex items-center gap-1 rounded-lg px-2 py-1 hover:bg-tak1-card disabled:opacity-40"
                >
                  بعدی
                  <ChevronLeft className="h-4 w-4" />
                </button>
              </div>
            )}
          </aside>

          {/* Active Chat Workspace */}
          <section
            className={`${
              mobileShowChat ? "flex" : "hidden lg:flex"
            } flex-col overflow-hidden rounded-3xl border border-tak1-border bg-tak1-surface lg:col-span-7 xl:col-span-8`}
          >
            {!selectedConversation ? (
              <div className="flex flex-1 flex-col items-center justify-center p-8 text-center text-slate-400">
                <MessageSquare className="mb-3 h-12 w-12 text-slate-600" />
                <h2 className="text-base font-bold text-slate-200">
                  یک گفتگو را انتخاب کنید
                </h2>
                <p className="mt-1.5 max-w-sm text-xs leading-6 text-slate-500">
                  برای مشاهده جزئیات مشتری، تاریخچه پیام‌ها و ارسال پاسخ هم‌زمان به
                  اپلیکیشن، یکی از گفتگوهای سمت راست را انتخاب کنید.
                </p>
              </div>
            ) : (
              <>
                {/* Customer Header & Status Controls */}
                <div className="border-b border-tak1-border bg-tak1-card/60 p-4">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <button
                          type="button"
                          onClick={() => setMobileShowChat(false)}
                          className="rounded-lg border border-tak1-border px-2.5 py-1 text-xs text-slate-300 lg:hidden"
                        >
                          بازگشت به لیست
                        </button>
                        <h2 className="text-base font-bold text-white">
                          {selectedConversation.customer_name}
                        </h2>
                        <span
                          className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${
                            STATUS_META[selectedConversation.status].badgeClass
                          }`}
                        >
                          {STATUS_META[selectedConversation.status].label}
                        </span>
                      </div>

                      <div className="flex flex-wrap items-center gap-4 text-xs text-slate-400">
                        <span className="inline-flex items-center gap-1 text-tak1-gold">
                          <Phone className="h-3.5 w-3.5" />
                          <span dir="ltr">{selectedConversation.customer_phone}</span>
                        </span>
                        <span className="inline-flex items-center gap-1">
                          <Clock className="h-3.5 w-3.5" />
                          ثبت: {formatJalaliDateTime(selectedConversation.created_at)}
                        </span>
                      </div>

                      <p className="mt-1 rounded-xl border border-tak1-border/70 bg-tak1-bg/70 px-3 py-2 text-xs leading-5 text-slate-300">
                        <span className="font-bold text-slate-200">موضوع اولیه: </span>
                        {selectedConversation.initial_problem}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <select
                        aria-label="تغییر وضعیت گفتگو"
                        disabled={updatingStatus}
                        value={selectedConversation.status}
                        onChange={(e) =>
                          void handleStatusChange(
                            e.target.value as SupportConversationStatus
                          )
                        }
                        className="rounded-xl border border-tak1-border bg-tak1-elevated px-3 py-2 text-xs text-white outline-none focus:border-tak1-blue"
                      >
                        {(
                          Object.keys(STATUS_META) as SupportConversationStatus[]
                        ).map((key) => (
                          <option key={key} value={key}>
                            {STATUS_META[key].label}
                          </option>
                        ))}
                      </select>

                      {selectedConversation.status === "closed" ? (
                        <button
                          type="button"
                          disabled={updatingStatus}
                          onClick={() => void handleStatusChange("in_progress")}
                          className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-500/40 bg-emerald-500/15 px-3 py-2 text-xs font-medium text-emerald-300 transition hover:bg-emerald-500/25"
                        >
                          <Unlock className="h-3.5 w-3.5" />
                          بازگشایی گفتگو
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={updatingStatus}
                          onClick={() => void handleStatusChange("closed")}
                          className="inline-flex items-center gap-1.5 rounded-xl border border-slate-500/40 bg-slate-500/15 px-3 py-2 text-xs font-medium text-slate-300 transition hover:bg-slate-500/25"
                        >
                          <Lock className="h-3.5 w-3.5" />
                          بستن گفتگو
                        </button>
                      )}
                    </div>
                  </div>
                </div>

                {/* Chat Message List */}
                <div className="flex-1 space-y-3 overflow-y-auto p-4">
                  {loadingMessages ? (
                    <div className="flex h-40 items-center justify-center text-xs text-slate-400">
                      در حال بارگذاری پیام‌ها...
                    </div>
                  ) : messages.length === 0 ? (
                    <div className="flex h-40 items-center justify-center text-xs text-slate-500">
                      هنوز پیامی در این گفتگو ثبت نشده است.
                    </div>
                  ) : (
                    messages.map((msg) => {
                      const isAdmin = msg.sender_type === "admin";
                      return (
                        <div
                          key={msg.id}
                          className={`flex ${
                            isAdmin ? "justify-start" : "justify-end"
                          }`}
                        >
                          <div
                            className={`max-w-[82%] rounded-2xl border px-4 py-3 text-sm leading-6 shadow-sm ${
                              isAdmin
                                ? "rounded-tr-sm border-tak1-blue/40 bg-tak1-elevated text-white"
                                : "rounded-tl-sm border-tak1-purple/40 bg-tak1-card text-slate-100"
                            }`}
                          >
                            <div className="mb-1 flex items-center justify-between gap-4 text-[11px]">
                              <span
                                className={`font-bold ${
                                  isAdmin ? "text-tak1-blue" : "text-tak1-gold"
                                }`}
                              >
                                {isAdmin
                                  ? "پاسخ پشتیبانی همراه تک۱"
                                  : selectedConversation.customer_name}
                              </span>
                              <span className="text-slate-400">
                                {formatPersianTime(msg.created_at)}
                              </span>
                            </div>
                            <p className="whitespace-pre-wrap break-words text-sm text-slate-100">
                              {msg.message_text}
                            </p>
                            <div className="mt-1.5 flex items-center justify-end gap-1 text-[10px] text-slate-400">
                              {msg.read_at ? (
                                <>
                                  <CheckCheck className="h-3.5 w-3.5 text-emerald-400" />
                                  <span className="text-emerald-300">خوانده‌شده</span>
                                </>
                              ) : msg.delivered_at ? (
                                <>
                                  <Check className="h-3.5 w-3.5 text-tak1-blue" />
                                  <span>ثبت‌شده در سرور</span>
                                </>
                              ) : null}
                            </div>
                          </div>
                        </div>
                      );
                    })
                  )}
                  <div ref={messagesEndRef} />
                </div>

                {/* Admin Reply Composer */}
                <div className="border-t border-tak1-border bg-tak1-card/70 p-3 md:p-4">
                  {selectedConversation.status === "closed" && (
                    <div className="mb-2.5 rounded-xl border border-amber-500/35 bg-amber-500/10 px-3 py-2 text-xs text-amber-200">
                      این گفتگو در وضعیت «بسته‌شده» است و امکان ارسال پیام جدید وجود ندارد. برای ارسال پاسخ، ابتدا گفتگو را بازگشایی کنید.
                    </div>
                  )}
                  <div className="flex items-end gap-2">
                    <textarea
                      rows={2}
                      disabled={
                        sendingReply || selectedConversation.status === "closed"
                      }
                      value={replyText}
                      onChange={(e) => setReplyText(e.target.value.slice(0, 1000))}
                      onKeyDown={(e) => {
                        if (
                          selectedConversation.status !== "closed" &&
                          (e.ctrlKey || e.metaKey) &&
                          e.key === "Enter"
                        ) {
                          e.preventDefault();
                          void handleSendReply();
                        }
                      }}
                      placeholder={
                        selectedConversation.status === "closed"
                          ? "گفتگو بسته شده است — برای پاسخ ابتدا بازگشایی کنید"
                          : "پاسخ خود را بنویسید... (Ctrl + Enter برای ارسال سریع)"
                      }
                      className="flex-1 resize-none rounded-2xl border border-tak1-border bg-tak1-bg px-4 py-2.5 text-sm text-white placeholder-slate-500 outline-none focus:border-tak1-blue disabled:cursor-not-allowed disabled:opacity-60"
                    />
                    <button
                      type="button"
                      disabled={
                        sendingReply ||
                        !replyText.trim() ||
                        selectedConversation.status === "closed"
                      }
                      onClick={() => void handleSendReply()}
                      className="inline-flex h-11 items-center gap-2 rounded-2xl bg-gradient-to-l from-tak1-blue to-tak1-purple px-5 text-sm font-bold text-white shadow-md shadow-tak1-blue/20 transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-50"
                    >
                      <Send className="h-4 w-4" />
                      <span>{sendingReply ? "در حال ارسال..." : "ارسال پاسخ"}</span>
                    </button>
                  </div>
                </div>
              </>
            )}
          </section>
        </div>
      </div>

      {/* Passkey Device Management Modal */}
      {passkeyModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-lg rounded-3xl border border-tak1-border bg-tak1-surface p-6 shadow-2xl">
            <div className="mb-4 flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <KeyRound className="h-5 w-5 text-tak1-gold" />
                <h2 className="text-base font-bold text-white">
                  مدیریت کلیدهای عبور (Passkey)
                </h2>
              </div>
              <button
                type="button"
                aria-label="بستن"
                onClick={() => setPasskeyModalOpen(false)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-tak1-card hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {passkeyModalErr && (
              <div className="mb-3 rounded-xl border border-rose-500/40 bg-rose-500/10 px-3 py-2 text-xs text-rose-200">
                {passkeyModalErr}
              </div>
            )}
            {passkeyModalMsg && (
              <div className="mb-3 rounded-xl border border-emerald-500/40 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-200">
                {passkeyModalMsg}
              </div>
            )}

            <div className="mb-4 rounded-2xl border border-tak1-border bg-tak1-card/60 p-3.5">
              <label
                htmlFor="backup-passkey-label"
                className="mb-1.5 block text-xs font-medium text-slate-300"
              >
                افزودن کلید عبور جدید (برای گوشی یا لپ‌تاپ دیگر)
              </label>
              <div className="flex items-center gap-2">
                <input
                  id="backup-passkey-label"
                  type="text"
                  maxLength={80}
                  value={newDeviceLabel}
                  onChange={(e) => setNewDeviceLabel(e.target.value)}
                  placeholder="نام دستگاه..."
                  className="flex-1 rounded-xl border border-tak1-border bg-tak1-bg px-3 py-2 text-xs text-white outline-none focus:border-tak1-blue"
                />
                <button
                  type="button"
                  disabled={addingPasskey}
                  onClick={() => void handleAddPasskey()}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-tak1-blue px-3.5 py-2 text-xs font-bold text-white transition hover:brightness-110 disabled:opacity-50"
                >
                  <Plus className="h-3.5 w-3.5" />
                  <span>{addingPasskey ? "در حال ثبت..." : "افزودن"}</span>
                </button>
              </div>
            </div>

            <div className="max-h-60 space-y-2 overflow-y-auto">
              {loadingPasskeys ? (
                <p className="py-6 text-center text-xs text-slate-400">
                  در حال بارگذاری کلیدهای عبور...
                </p>
              ) : enrolledPasskeys.length === 0 ? (
                <p className="py-6 text-center text-xs text-slate-500">
                  کلید عبوری یافت نشد.
                </p>
              ) : (
                enrolledPasskeys.map((pk) => (
                  <div
                    key={pk.id}
                    className="flex items-center justify-between gap-3 rounded-2xl border border-tak1-border bg-tak1-card px-3.5 py-2.5"
                  >
                    <div>
                      <div className="text-xs font-bold text-white">
                        {pk.label}
                      </div>
                      <div className="mt-0.5 text-[11px] text-slate-400">
                        ثبت: {formatJalaliDateTime(pk.created_at)}
                        {pk.last_used_at
                          ? ` • آخرین ورود: ${formatJalaliDateTime(pk.last_used_at)}`
                          : ""}
                      </div>
                    </div>
                    {enrolledPasskeys.length > 1 && (
                      <button
                        type="button"
                        onClick={() => void handleDeletePasskey(pk.id)}
                        title="حذف کلید عبور"
                        className="rounded-lg border border-rose-500/30 bg-rose-500/10 p-1.5 text-rose-300 hover:bg-rose-500/20"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function StatCard({
  label,
  value,
  accent,
}: {
  label: string;
  value: number;
  accent: "blue" | "gold" | "rose" | "purple" | "slate" | "emerald";
}) {
  const accentMap: Record<typeof accent, string> = {
    blue: "border-blue-500/30 text-blue-300",
    gold: "border-amber-500/30 text-amber-300",
    rose: "border-rose-500/30 text-rose-300",
    purple: "border-purple-500/30 text-purple-300",
    slate: "border-slate-500/30 text-slate-300",
    emerald: "border-emerald-500/30 text-emerald-300",
  };
  return (
    <div
      className={`rounded-2xl border bg-tak1-surface px-4 py-3 shadow-sm ${accentMap[accent]}`}
    >
      <div className="text-xs text-slate-400">{label}</div>
      <div className="mt-1 text-2xl font-extrabold text-white">
        {value.toLocaleString("fa-IR")}
      </div>
    </div>
  );
}

function FilterChip({
  label,
  active,
  onClick,
}: {
  label: string;
  active: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`rounded-full border px-2.5 py-1 text-[11px] font-medium transition ${
        active
          ? "border-tak1-blue bg-tak1-blue/20 text-blue-200"
          : "border-tak1-border bg-tak1-card text-slate-400 hover:text-slate-200"
      }`}
    >
      {label}
    </button>
  );
}
