import { createBrowserClient } from "@supabase/ssr";
import { getPublicSupabaseConfig } from "./config";

export function createSupabaseBrowserClient() {
  const { url, publishableKey, isConfigured } = getPublicSupabaseConfig();
  if (!isConfigured) {
    return null;
  }
  return createBrowserClient(url, publishableKey);
}
