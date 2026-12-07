import { redirect } from "next/navigation";
import PasskeyAuthView from "@/components/PasskeyAuthView";
import {
  getAuthenticatedAdminFromServerCookies,
  inspectAdminLoginStatus,
} from "@/lib/admin/server-auth";

export const dynamic = "force-dynamic";

export default async function AdminLoginPage({
  searchParams,
}: {
  searchParams: Promise<{ oauth_error?: string }>;
}) {
  const existingSession = await getAuthenticatedAdminFromServerCookies();
  if (existingSession.ok) {
    redirect("/admin/support");
  }

  const resolvedSearchParams = await searchParams;
  const status = await inspectAdminLoginStatus();
  return (
    <PasskeyAuthView
      {...status}
      oauthError={resolvedSearchParams?.oauth_error}
    />
  );
}
