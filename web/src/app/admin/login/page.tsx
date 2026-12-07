import { redirect } from "next/navigation";
import PasskeyAuthView from "@/components/PasskeyAuthView";
import {
  getAuthenticatedAdminFromServerCookies,
  inspectAdminLoginStatus,
} from "@/lib/admin/server-auth";

export const dynamic = "force-dynamic";

export default async function AdminLoginPage() {
  const existingSession = await getAuthenticatedAdminFromServerCookies();
  if (existingSession.ok) {
    redirect("/admin/support");
  }

  const status = await inspectAdminLoginStatus();
  return <PasskeyAuthView {...status} />;
}
