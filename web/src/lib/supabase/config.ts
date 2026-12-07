export function getPublicSupabaseConfig(): {
  url: string;
  publishableKey: string;
  isConfigured: boolean;
} {
  const url = (process.env.NEXT_PUBLIC_SUPABASE_URL ?? "").trim().replace(/\/+$/, "");
  const publishableKey = (
    process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY ??
    process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY ??
    ""
  ).trim();

  const validUrl =
    url.startsWith("https://") || url.startsWith("http://")
      ? !url.includes("YOUR_PROJECT_REF")
      : false;
  const validKey =
    publishableKey.length > 20 && !publishableKey.includes("YOUR_SUPABASE");

  return {
    url,
    publishableKey,
    isConfigured: validUrl && validKey,
  };
}
