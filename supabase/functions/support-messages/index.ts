import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import type { SupportDbClient } from "../_shared/db.ts";
import { jsonResponse, resolveCorsPolicy } from "../_shared/security.ts";
import { handleSupportMessagesRequest } from "./handler.ts";

Deno.serve(async (req: Request) => {
  const allowedWebOrigins = Deno.env.get("ALLOWED_WEB_ORIGINS") ?? "";
  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const sessionSecret = Deno.env.get("SUPPORT_SESSION_SECRET") ?? "";

  if (!supabaseUrl || !serviceRoleKey || !sessionSecret) {
    const cors = resolveCorsPolicy(req.headers.get("origin"), allowedWebOrigins);
    if (!cors.allowed) {
      return jsonResponse({ error: "منشأ درخواست مجاز نیست." }, 403, cors.headers);
    }
    if (req.method === "OPTIONS") {
      return new Response("ok", { headers: cors.headers });
    }
    return jsonResponse(
      { error: "Support messaging service is not configured." },
      500,
      cors.headers
    );
  }

  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  }) as unknown as SupportDbClient;

  return await handleSupportMessagesRequest(req, supabaseAdmin, {
    sessionSecret,
    allowedWebOrigins,
  });
});
