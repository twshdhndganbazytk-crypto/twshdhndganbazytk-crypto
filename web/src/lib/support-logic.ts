import type {
  SupportConversation,
  SupportConversationStatus,
  SupportMessage,
  SupportStats,
} from "./types.ts";

export function normalizeDigits(input: string): string {
  let out = "";
  for (const ch of input) {
    const code = ch.charCodeAt(0);
    if (code >= 0x06f0 && code <= 0x06f9) {
      out += String.fromCharCode(48 + (code - 0x06f0));
    } else if (code >= 0x0660 && code <= 0x0669) {
      out += String.fromCharCode(48 + (code - 0x0660));
    } else {
      out += ch;
    }
  }
  return out;
}

export function computeSupportStats(
  conversations: Pick<SupportConversation, "status" | "unread_customer_count">[],
  totalCustomerMessages: number
): SupportStats {
  let newConversations = 0;
  let unansweredConversations = 0;
  let activeConversations = 0;
  let closedConversations = 0;

  for (const conv of conversations) {
    if (conv.status === "new") {
      newConversations += 1;
    }
    if (conv.status === "closed") {
      closedConversations += 1;
    } else {
      activeConversations += 1;
    }
    if (
      conv.status !== "closed" &&
      (conv.status === "new" || conv.unread_customer_count > 0)
    ) {
      unansweredConversations += 1;
    }
  }

  return {
    totalConversations: conversations.length,
    newConversations,
    unansweredConversations,
    activeConversations,
    closedConversations,
    totalCustomerMessages,
  };
}

export interface InboxQueryOptions {
  search?: string;
  statusFilter?: "all" | SupportConversationStatus;
  page?: number;
  pageSize?: number;
}

export function filterSortPaginateConversations(
  conversations: SupportConversation[],
  options: InboxQueryOptions = {}
): {
  items: SupportConversation[];
  totalFiltered: number;
  totalPages: number;
  currentPage: number;
} {
  const searchNorm = normalizeDigits(options.search ?? "")
    .trim()
    .toLowerCase();
  const statusFilter = options.statusFilter ?? "all";
  const pageSize = Math.max(1, options.pageSize ?? 20);

  const filtered = conversations.filter((conv) => {
    if (statusFilter !== "all" && conv.status !== statusFilter) {
      return false;
    }
    if (!searchNorm) return true;
    const nameMatch = conv.customer_name.toLowerCase().includes(searchNorm);
    const phoneMatch = normalizeDigits(conv.customer_phone)
      .toLowerCase()
      .includes(searchNorm);
    const problemMatch = conv.initial_problem.toLowerCase().includes(searchNorm);
    return nameMatch || phoneMatch || problemMatch;
  });

  const sorted = [...filtered].sort((a, b) => {
    const tA = new Date(a.last_message_at || a.created_at).getTime();
    const tB = new Date(b.last_message_at || b.created_at).getTime();
    return tB - tA;
  });

  const totalPages = Math.max(1, Math.ceil(sorted.length / pageSize));
  const currentPage = Math.min(Math.max(1, options.page ?? 1), totalPages);
  const startIdx = (currentPage - 1) * pageSize;

  return {
    items: sorted.slice(startIdx, startIdx + pageSize),
    totalFiltered: sorted.length,
    totalPages,
    currentPage,
  };
}

export function upsertConversationOrdered(
  list: SupportConversation[],
  incoming: SupportConversation
): SupportConversation[] {
  const without = list.filter((item) => item.id !== incoming.id);
  const next = [incoming, ...without];
  next.sort(
    (a, b) =>
      new Date(b.last_message_at || b.created_at).getTime() -
      new Date(a.last_message_at || a.created_at).getTime()
  );
  return next;
}

export function mergeMessageOrdered(
  list: SupportMessage[],
  incoming: SupportMessage
): SupportMessage[] {
  const idx = list.findIndex(
    (m) =>
      m.id === incoming.id ||
      (m.client_message_id && m.client_message_id === incoming.client_message_id)
  );
  const next =
    idx >= 0
      ? list.map((m, i) => (i === idx ? incoming : m))
      : [...list, incoming];

  next.sort(
    (a, b) =>
      new Date(a.created_at).getTime() - new Date(b.created_at).getTime()
  );
  return next;
}

export function formatJalaliDateTime(isoString: string | null | undefined): string {
  if (!isoString) return "";
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return "";
  try {
    return new Intl.DateTimeFormat("fa-IR-u-ca-persian", {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    }).format(date);
  } catch {
    return date.toLocaleString("fa-IR");
  }
}

export function formatPersianTime(isoString: string | null | undefined): string {
  if (!isoString) return "";
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return "";
  try {
    return new Intl.DateTimeFormat("fa-IR", {
      hour: "2-digit",
      minute: "2-digit",
    }).format(date);
  } catch {
    return date.toLocaleTimeString();
  }
}
