import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  computeSupportStats,
  filterSortPaginateConversations,
  mergeMessageOrdered,
  upsertConversationOrdered,
} from "../support-logic.ts";
import type { SupportConversation, SupportMessage } from "../types.ts";

function sampleConv(
  overrides: Partial<SupportConversation>
): SupportConversation {
  return {
    id: overrides.id ?? "11111111-1111-4111-8111-111111111111",
    customer_id: "22222222-2222-4222-8222-222222222222",
    customer_name: "کاربر آزمایشی",
    customer_phone: "09123456789",
    initial_problem: "مشکل آزمایشی",
    status: "new",
    assigned_admin_id: null,
    last_message_preview: "مشکل آزمایشی",
    unread_customer_count: 1,
    created_at: "2026-12-07T08:00:00.000Z",
    updated_at: "2026-12-07T08:00:00.000Z",
    last_message_at: "2026-12-07T08:00:00.000Z",
    closed_at: null,
    ...overrides,
  };
}

describe("Web Admin Support Logic", () => {
  it("computes real overview statistics accurately", () => {
    const convs = [
      sampleConv({ id: "1", status: "new", unread_customer_count: 1 }),
      sampleConv({ id: "2", status: "in_progress", unread_customer_count: 2 }),
      sampleConv({ id: "3", status: "answered", unread_customer_count: 0 }),
      sampleConv({ id: "4", status: "waiting_for_customer", unread_customer_count: 0 }),
      sampleConv({ id: "5", status: "closed", unread_customer_count: 0 }),
    ];

    const stats = computeSupportStats(convs, 14);
    assert.equal(stats.totalConversations, 5);
    assert.equal(stats.newConversations, 1);
    assert.equal(stats.unansweredConversations, 2);
    assert.equal(stats.activeConversations, 4);
    assert.equal(stats.closedConversations, 1);
    assert.equal(stats.totalCustomerMessages, 14);
  });

  it("searches by Persian digits phone or name, filters status, sorts newest, and paginates", () => {
    const convs = [
      sampleConv({
        id: "old",
        customer_name: "علی حسینی",
        customer_phone: "09121111111",
        status: "new",
        last_message_at: "2026-12-07T08:00:00.000Z",
      }),
      sampleConv({
        id: "newest",
        customer_name: "مریم کریمی",
        customer_phone: "09129998877",
        status: "in_progress",
        last_message_at: "2026-12-07T10:00:00.000Z",
      }),
      sampleConv({
        id: "closed-one",
        customer_name: "رضا نوری",
        customer_phone: "09350001122",
        status: "closed",
        last_message_at: "2026-12-07T11:00:00.000Z",
      }),
    ];

    const page1 = filterSortPaginateConversations(convs, {
      statusFilter: "all",
      page: 1,
      pageSize: 2,
    });
    assert.equal(page1.totalPages, 2);
    assert.deepEqual(
      page1.items.map((i) => i.id),
      ["closed-one", "newest"]
    );

    // Search with Persian digits matches ASCII normalized phone
    const phoneMatch = filterSortPaginateConversations(convs, {
      search: "۰۹۱۲۹۹۹",
    });
    assert.equal(phoneMatch.items.length, 1);
    assert.equal(phoneMatch.items[0].id, "newest");

    const statusOnly = filterSortPaginateConversations(convs, {
      statusFilter: "new",
    });
    assert.equal(statusOnly.items.length, 1);
    assert.equal(statusOnly.items[0].id, "old");
  });

  it("merges realtime messages deduplicated and sorted chronologically", () => {
    const m1: SupportMessage = {
      id: "m1",
      conversation_id: "c1",
      sender_type: "customer",
      sender_id: "cust1",
      client_message_id: "cm-1",
      message_text: "سلام",
      created_at: "2026-12-07T09:00:00.000Z",
      delivered_at: "2026-12-07T09:00:00.000Z",
      read_at: null,
    };
    const m2: SupportMessage = {
      id: "m2",
      conversation_id: "c1",
      sender_type: "admin",
      sender_id: "adm1",
      client_message_id: "cm-2",
      message_text: "سلام، چطور می‌تونم کمکتون کنم؟",
      created_at: "2026-12-07T09:01:00.000Z",
      delivered_at: "2026-12-07T09:01:00.000Z",
      read_at: null,
    };

    let list = mergeMessageOrdered([], m2);
    list = mergeMessageOrdered(list, m1);
    list = mergeMessageOrdered(list, { ...m1, read_at: "2026-12-07T09:02:00.000Z" });

    assert.equal(list.length, 2);
    assert.equal(list[0].id, "m1");
    assert.equal(list[0].read_at, "2026-12-07T09:02:00.000Z");
    assert.equal(list[1].id, "m2");

    const orderedConvs = upsertConversationOrdered(
      [sampleConv({ id: "a", last_message_at: "2026-12-07T08:00:00.000Z" })],
      sampleConv({ id: "b", last_message_at: "2026-12-07T09:30:00.000Z" })
    );
    assert.deepEqual(
      orderedConvs.map((c) => c.id),
      ["b", "a"]
    );
  });
});
