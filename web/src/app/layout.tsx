import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "مرکز پشتیبانی همراه تک۱ | پنل مدیریت",
  description: "پنل مدیریت گفتگوی زنده و پشتیبانی مشتریان اپلیکیشن همراه تک۱",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="fa" dir="rtl" className="dark">
      <body className="min-h-screen bg-tak1-bg text-slate-100 antialiased selection:bg-tak1-blue/30 selection:text-white">
        {children}
      </body>
    </html>
  );
}
