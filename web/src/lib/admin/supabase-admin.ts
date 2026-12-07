import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import { getPublicSupabaseConfig } from "@/lib/supabase/config";

export interface ServerSupabaseConfig {
  url: string;
  publishableKey: string;
  serviceRoleKey: string;
  isPublicConfigured: boolean;
  isServiceConfigured: boolean;
}

interface CachedAdminJwtEntry {
  accessToken: string;
  expiresAtMs: number;
}

const g = globalThis as typeof globalThis & {
  __tak1AdminSupabaseJwtCache?: Map<string, CachedAdminJwtEntry>;
};

function getJwtCache(): Map<string, CachedAdminJwtEntry> {
  if (!g.__tak1AdminSupabaseJwtCache) {
    g.__tak1AdminSupabaseJwtCache = new Map();
  }
  return g.__tak1AdminSupabaseJwtCache;
}

export function getServerSupabaseConfig(): ServerSupabaseConfig {
  const pub = getPublicSupabaseConfig();
  const serviceRoleKey = (process.env.SUPABASE_SERVICE_ROLE_KEY ?? "").trim();
  const validServiceRole =
    serviceRoleKey.length > 20 &&
    !serviceRoleKey.includes("YOUR_SUPABASE") &&
    !serviceRoleKey.includes("REPLACE_");

  return {
    url: pub.url,
    publishableKey: pub.publishableKey,
    serviceRoleKey,
    isPublicConfigured: pub.isConfigured,
    isServiceConfigured: pub.isConfigured && validServiceRole,
  };
}

export function createSupabaseAdminClient(): SupabaseClient | null {
  const cfg = getServerSupabaseConfig();
  if (!cfg.isServiceConfigured) {
    return null;
  }
  return createClient(cfg.url, cfg.serviceRoleKey, {
    auth: {
      persistSession: false,
      autoRefreshToken: false,
    },
  });
}

export function invalidateServerAdminSupabaseJwt(adminUserId: string) {
  getJwtCache().delete(adminUserId);
}

/**
 * Mints a real Supabase Auth user JWT for an already-verified administrator
 * without requiring a password or exposing any credentials to client JS.
 */
export async function getServerAdminSupabaseJwt(
  adminUserId: string,
  adminEmail?: string
): Promise<string | null> {
  const cache = getJwtCache();
  const cached = cache.get(adminUserId);
  if (cached && cached.expiresAtMs > Date.now() + 60_000) {
    return cached.accessToken;
  }

  const cfg = getServerSupabaseConfig();
  const supabaseAdmin = createSupabaseAdminClient();
  if (!supabaseAdmin) return null;

  let resolvedEmail = adminEmail?.trim() ?? "";
  if (!resolvedEmail) {
    const { data: userRes, error: userErr } =
      await supabaseAdmin.auth.admin.getUserById(adminUserId);
    if (userErr || !userRes?.user?.email) {
      return null;
    }
    resolvedEmail = userRes.user.email;
  }

  const { data: linkData, error: linkErr } =
    await supabaseAdmin.auth.admin.generateLink({
      type: "magiclink",
      email: resolvedEmail,
    });

  const hashedToken = linkData?.properties?.hashed_token;
  if (linkErr || !hashedToken) {
    return null;
  }

  const authClient = createClient(cfg.url, cfg.publishableKey, {
    auth: {
      persistSession: false,
      autoRefreshToken: false,
    },
  });

  const { data: otpData, error: otpErr } = await authClient.auth.verifyOtp({
    token_hash: hashedToken,
    type: "magiclink",
  });

  const session = otpData?.session;
  if (otpErr || !session?.access_token) {
    return null;
  }

  const expiresInMs = (session.expires_in ?? 3600) * 1000;
  cache.set(adminUserId, {
    accessToken: session.access_token,
    expiresAtMs: Date.now() + expiresInMs,
  });

  return session.access_token;
}
