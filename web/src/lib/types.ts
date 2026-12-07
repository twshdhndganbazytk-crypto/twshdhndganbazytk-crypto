export type SupportConversationStatus =
  | "new"
  | "in_progress"
  | "waiting_for_customer"
  | "answered"
  | "closed";

export interface SupportConversation {
  id: string;
  customer_id: string;
  customer_name: string;
  customer_phone: string;
  initial_problem: string;
  status: SupportConversationStatus;
  assigned_admin_id: string | null;
  last_message_preview: string;
  unread_customer_count: number;
  created_at: string;
  updated_at: string;
  last_message_at: string;
  closed_at: string | null;
}

export interface SupportMessage {
  id: string;
  conversation_id: string;
  sender_type: "customer" | "admin";
  sender_id: string;
  client_message_id: string;
  message_text: string;
  created_at: string;
  delivered_at: string | null;
  read_at: string | null;
}

export interface SupportStats {
  totalConversations: number;
  newConversations: number;
  unansweredConversations: number;
  activeConversations: number;
  closedConversations: number;
  totalCustomerMessages: number;
}

export const STATUS_META: Record<
  SupportConversationStatus,
  {
    label: string;
    badgeClass: string;
    dotClass: string;
  }
> = {
  new: {
    label: "جدید",
    badgeClass: "bg-blue-500/15 text-blue-300 border-blue-500/35",
    dotClass: "bg-blue-400",
  },
  in_progress: {
    label: "در حال بررسی",
    badgeClass: "bg-purple-500/15 text-purple-300 border-purple-500/35",
    dotClass: "bg-purple-400",
  },
  waiting_for_customer: {
    label: "در انتظار مشتری",
    badgeClass: "bg-amber-500/15 text-amber-300 border-amber-500/35",
    dotClass: "bg-amber-400",
  },
  answered: {
    label: "پاسخ داده‌شده",
    badgeClass: "bg-emerald-500/15 text-emerald-300 border-emerald-500/35",
    dotClass: "bg-emerald-400",
  },
  closed: {
    label: "بسته‌شده",
    badgeClass: "bg-slate-500/20 text-slate-300 border-slate-500/35",
    dotClass: "bg-slate-400",
  },
};
