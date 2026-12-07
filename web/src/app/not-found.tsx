import Link from "next/link";

export default function NotFoundPage() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center bg-tak1-bg px-4 text-center">
      <h1 className="text-3xl font-extrabold text-white">۴۰۴</h1>
      <p className="mt-2 text-sm text-slate-400">صفحه مورد نظر یافت نشد.</p>
      <Link
        href="/admin/support"
        className="mt-5 rounded-xl bg-tak1-blue px-4 py-2 text-sm font-bold text-white transition hover:brightness-110"
      >
        بازگشت به مرکز پشتیبانی
      </Link>
    </main>
  );
}
