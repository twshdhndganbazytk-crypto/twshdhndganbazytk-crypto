"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import {
  AlertCircle,
  Check,
  CheckCheck,
  ChevronLeft,
  ChevronRight,
  Clock,
  Inbox,
  Lock,
  LogOut,
  MessageSquare,
  Phone,
  RefreshCw,
  Search,
  Send,
  Shield,
  Unlock,
  User,
  Wifi,
  WifiOff,
} from "lucide-react";
import { createSupabaseBrowserClient } from "@/lib/supabase/client";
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
  adminEmail: string;
  adminDisplayName: string;
  adminRole: string;
  initialConversations: SupportConversation[];
  initialTotalCustomerMessages: number;
}

type RealtimeConnectionState = "connecting" | "connected" | "disconnected";

const PAGE_SIZE = 15;

export default function SupportAdminDashboard({
  adminEmail,
  adminDisplayName,
  adminRole,
  initialConversations,
  initialTotalCustomerMessages,
}: SupportAdminDashboardProps) {
  const router = useRouter();
  const supabase = useMemo(() => createSupabaseBrowserClient(), []);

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

  const selectedIdRef = useRef<string | null>(selectedId);
  selectedIdRef.current = selectedId;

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

  const callAdminEdgeFunction = useCallback(
    async (payload: Record<string, unknown>) => {
      if (!supabase) throw new Error("پیکربندی Supabase در دسترس نیست.");
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) {
        router.replace("/admin/login");
        throw new Error("نشست مدیر منقضی شده است.");
      }

      const { data, error } = await supabase.functions.invoke("admin-support", {
        body: payload,
        headers: {
          Authorization: `Bearer ${session.access_token}`,
        },
      });
      if (error) {
        let serverMessage = error.message || "خطا در اجرای عملیات پشتیبانی";
        const ctx = (error as { context?: unknown }).context;
        if (ctx && typeof (ctx as Response).json === "function") {
          try {
            const errBody = (await (ctx as Response).clone().json()) as {
              error?: unknown;
            };
            if (typeof errBody?.error === "string" && errBody.error.trim()) {
              serverMessage = errBody.error.trim();
            }
          } catch {
            // Fall back to default error message
          }
        }
        throw new Error(serverMessage);
      }
      return data as Record<string, unknown>;
    },
    [supabase, router]
  );

  const refreshInbox = useCallback(async () => {
    if (!supabase) return;
    setErrorBanner(null);
    const [{ data: convData, error: convErr }, { count: msgCount }] =
      await Promise.all([
        supabase
          .from("support_conversations")
          .select(
            "id, customer_id, customer_name, customer_phone, initial_problem, status, assigned_admin_id, last_message_preview, unread_customer_count, created_at, updated_at, last_message_at, closed_at"
          )
          .order("last_message_at", { ascending: false })
          .limit(300),
        supabase
          .from("support_messages")
          .select("id", { count: "exact", head: true })
          .eq("sender_type", "customer"),
      ]);

    if (convErr) {
      setErrorBanner("خطا در بارگذاری لیست گفتگوها از پایگاه‌داده.");
      return;
    }
    if (convData) {
      setConversations(convData as SupportConversation[]);
    }
    if (typeof msgCount === "number") {
      setTotalCustomerMessages(msgCount);
    }
  }, [supabase]);

  const loadConversationMessages = useCallback(
    async (conversationId: string) => {
      if (!supabase) return;
      setLoadingMessages(true);
      setErrorBanner(null);
      try {
        const { data, error } = await supabase
          .from("support_messages")
          .select(
            "id, conversation_id, sender_type, sender_id, client_message_id, message_text, created_at, delivered_at, read_at"
          )
          .eq("conversation_id", conversationId)
          .order("created_at", { ascending: true });

        if (error) {
          setErrorBanner("بارگذاری تاریخچه پیام‌ها با خطا مواجه شد.");
          return;
        }
        setMessages((data ?? []) as SupportMessage[]);

        // Mark customer unread messages as read when admin opens the chat
        const conv = conversations.find((c) => c.id === conversationId);
        if (conv && conv.unread_customer_count > 0) {
          await callAdminEdgeFunction({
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
    [supabase, conversations, callAdminEdgeFunction]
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

  // Supabase Realtime Subscription for live inbox & chat sync
  useEffect(() => {
    if (!supabase) return;
    setRealtimeState("connecting");

    const channel = supabase
      .channel("tak1_admin_support_live")
      .on(
        "postgres_changes",
        {
          event: "*",
          schema: "public",
          table: "support_conversations",
        },
        (payload) => {
          if (
            payload.eventType === "INSERT" ||
            payload.eventType === "UPDATE"
          ) {
            const incoming = payload.new as SupportConversation;
            setConversations((prev) => upsertConversationOrdered(prev, incoming));
          }
        }
      )
      .on(
        "postgres_changes",
        {
          event: "INSERT",
          schema: "public",
          table: "support_messages",
        },
        (payload) => {
          const incoming = payload.new as SupportMessage;
          if (incoming.sender_type === "customer") {
            setTotalCustomerMessages((c) => c + 1);
          }
          if (selectedIdRef.current === incoming.conversation_id) {
            setMessages((prev) => mergeMessageOrdered(prev, incoming));
            if (incoming.sender_type === "customer") {
              void callAdminEdgeFunction({
                action: "mark_read",
                conversationId: incoming.conversation_id,
              }).catch(() => {});
            }
          }
        }
      )
      .on(
        "postgres_changes",
        {
          event: "UPDATE",
          schema: "public",
          table: "support_messages",
        },
        (payload) => {
          const updated = payload.new as SupportMessage;
          if (selectedIdRef.current === updated.conversation_id) {
            setMessages((prev) => mergeMessageOrdered(prev, updated));
          }
        }
      )
      .subscribe((status) => {
        if (status === "SUBSCRIBED") {
          setRealtimeState("connected");
        } else if (
          status === "CHANNEL_ERROR" ||
          status === "TIMED_OUT" ||
          status === "CLOSED"
        ) {
          setRealtimeState("disconnected");
        } else {
          setRealtimeState("connecting");
        }
      });

    return () => {
      void supabase.removeChannel(channel);
    };
  }, [supabase, callAdminEdgeFunction]);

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
      const res = await callAdminEdgeFunction({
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
      const res = await callAdminEdgeFunction({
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
    if (supabase) {
      await supabase.auth.signOut();
    }
    router.replace("/admin/login");
    router.refresh();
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
              <span className="hidden text-slate-500 lg:inline">
                ({adminEmail})
              </span>
            </div>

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
            <div className="border-b border-tak1-border p-4 space-y-3">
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
                          ? "bg-tak1-elevated/90 border-r-4 border-r-tak1-blue"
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
