import { createClient } from "@supabase/supabase-js";
import type { NextRequest } from "next/server";
import { requireAuthenticatedAdminFromRequest } from "@/lib/admin/server-auth";
import { adminUnauthorizedResponse } from "@/lib/admin/api-response";
import {
  getServerAdminSupabaseJwt,
  getServerSupabaseConfig,
} from "@/lib/admin/supabase-admin";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

export async function GET(req: NextRequest) {
  const auth = await requireAuthenticatedAdminFromRequest(req);
  if (!auth.ok) {
    return adminUnauthorizedResponse(req, auth);
  }

  const cfg = getServerSupabaseConfig();
  if (!cfg.isServiceConfigured) {
    return new Response("Server configuration incomplete", { status: 500 });
  }

  const adminJwt = await getServerAdminSupabaseJwt(
    auth.admin.userId,
    auth.admin.email
  );
  if (!adminJwt) {
    return new Response("Unable to initialize realtime authorization", {
      status: 500,
    });
  }

  const encoder = new TextEncoder();

  const stream = new ReadableStream<Uint8Array>({
    start(controller) {
      let closed = false;

      const sendEvent = (event: string, data: unknown) => {
        if (closed) return;
        try {
          controller.enqueue(
            encoder.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)
          );
        } catch {
          // Stream closed
        }
      };

      const realtimeClient = createClient(cfg.url, cfg.publishableKey, {
        auth: {
          persistSession: false,
          autoRefreshToken: false,
        },
        realtime: {
          params: {
            eventsPerSecond: 10,
          },
        },
      });
      realtimeClient.realtime.setAuth(adminJwt);

      sendEvent("status", { state: "connecting" });

      const channel = realtimeClient
        .channel(`tak1_admin_live_${auth.admin.sessionId}`)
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
              sendEvent("conversation", {
                eventType: payload.eventType,
                record: payload.new,
              });
            }
          }
        )
        .on(
          "postgres_changes",
          {
            event: "*",
            schema: "public",
            table: "support_messages",
          },
          (payload) => {
            if (
              payload.eventType === "INSERT" ||
              payload.eventType === "UPDATE"
            ) {
              sendEvent("message", {
                eventType: payload.eventType,
                record: payload.new,
              });
            }
          }
        )
        .subscribe((status) => {
          if (status === "SUBSCRIBED") {
            sendEvent("status", { state: "connected" });
          } else if (
            status === "CHANNEL_ERROR" ||
            status === "TIMED_OUT" ||
            status === "CLOSED"
          ) {
            sendEvent("status", { state: "disconnected" });
          } else {
            sendEvent("status", { state: "connecting" });
          }
        });

      const keepaliveTimer = setInterval(() => {
        if (closed) return;
        try {
          controller.enqueue(encoder.encode(": keepalive\n\n"));
        } catch {
          // Ignore enqueue error on closed stream
        }
      }, 15_000);

      // Re-validate admin session & active status periodically on long-lived streams
      const sessionCheckTimer = setInterval(async () => {
        if (closed) return;
        const recheck = await requireAuthenticatedAdminFromRequest(req);
        if (!recheck.ok) {
          sendEvent("auth_revoked", { reason: recheck.error });
          cleanup();
        }
      }, 60_000);

      const cleanup = () => {
        if (closed) return;
        closed = true;
        clearInterval(keepaliveTimer);
        clearInterval(sessionCheckTimer);
        void realtimeClient.removeChannel(channel).catch(() => {});
        try {
          controller.close();
        } catch {
          // Already closed
        }
      };

      req.signal.addEventListener("abort", cleanup, { once: true });
    },
  });

  return new Response(stream, {
    status: 200,
    headers: {
      "Content-Type": "text/event-stream; charset=utf-8",
      "Cache-Control": "no-store, no-transform",
      Connection: "keep-alive",
      "X-Accel-Buffering": "no",
    },
  });
}
