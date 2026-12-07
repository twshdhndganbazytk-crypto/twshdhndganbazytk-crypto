# TAK1 Support Center — راهنمای پیکربندی، امنیت و استقرار در پروژه `tak1-support`

این پوشه شامل Migrationهای پایگاه‌داده PostgreSQL، سیاست‌های RLS، و Edge Functionهای سامانه پشتیبانی **همراه تک۱** است و برای اتصال مستقیم به پروژه Supabase با نام **`tak1-support`** آماده شده است.

---

## ۱. ساختار فایل‌های Backend

- `supabase/config.toml` — تنظیم `project_id = "tak1-support"` و غیرفعال‌سازی بررسی خودکار JWT در لبه Gateway برای توابعی که خودشان اعتبارسنجی اختصاصی انجام می‌دهند (`verify_jwt = false`).
- `supabase/migrations/202612070001_tak1_support_center.sql` — ساخت ۶ جدول اصلی (`admin_users`، `support_customer_sessions`، `support_rate_limits`، `support_conversations`، `support_messages`، `support_push_tokens`)، ایندکس‌ها، Triggerها، سیاست‌های RLS و Realtime Publication.
- `supabase/migrations/202612070002_tak1_support_rate_limit_rpc.sql` — Migration افزایشی (بدون حذف یا تغییر هیچ جدول/داده‌ای) برای ایجاد تابع اتمیک `public.consume_support_rate_limit` با قفل ردیف (`SELECT ... FOR UPDATE`) جهت جلوگیری از Race Condition در Rate Limiting هم‌زمان.
- `supabase/functions/_shared/db.ts` — واسط تایپ‌شده عملیات دیتابیس و احراز هویت.
- `supabase/functions/_shared/security.ts` — اعتبارسنجی ورودی‌ها، امضا و بررسی سخت‌گیرانه JWT (بررسی `alg=HS256`، `exp` قطعی و غیرمنقضی و `iat`)، سیاست CORS بدون wildcard (`*`) و محدودساز نرخ اتمیک (`consumeRateLimit`).
- `supabase/functions/support-session/` (`index.ts`, `handler.ts`) — ثبت و احراز هویت امن نصب اپلیکیشن اندروید، صدور `sessionToken` و `realtimeJwt`، ایجاد گفتگوی یکتا با `clientCreationKey` و بازیابی همگام‌سازی (`refresh`).
- `supabase/functions/support-messages/` (`index.ts`, `handler.ts`) — دریافت، ارسال و `mark_read` پیام‌های مشتری و ثبت توکن اعلان؛ مسدودسازی گفتگوی بسته‌شده (`409`) و بررسی مالکیت گفتگو.
- `supabase/functions/admin-support/` (`index.ts`, `handler.ts`) — پاسخ مدیر، تغییر وضعیت و خواندن پیام‌ها با بررسی دو مرحله‌ای `Supabase Auth` + جدول `public.admin_users` (`is_active = true`) و مسدودسازی ارسال پاسخ در گفتگوی بسته‌شده (`409`).

---

## ۲. اجرای Migration افزایشی در پروژه `tak1-support`

اگر Migration اول (`202612070001_tak1_support_center.sql`) قبلاً اجرا شده است، **فقط** فایل افزایشی جدید را اجرا کنید تا قفل اتمیک Rate Limiting فعال شود (هیچ داده‌ای پاک نمی‌شود):

1. وارد **Supabase Dashboard → پروژه `tak1-support` → SQL Editor** شوید.
2. محتوای فایل `supabase/migrations/202612070002_tak1_support_rate_limit_rpc.sql` را کپی کرده و **Run** بزنید.
   - *(یا در صورت استفاده از CLI: دستور `supabase db push` هر دو Migration را به‌ترتیب اعمال می‌کند.)*

---

## ۳. تنظیم Secretهای ضروری (Server-Side Only)

در مسیر **Supabase Dashboard → Project Settings → Edge Functions → Secrets** (یا با دستور `supabase secrets set`) متغیرهای زیر را تعریف کنید. **هرگز مقدار این متغیرها را در کد اندروید، کد مرورگر یا GitHub قرار ندهید:**

| نام متغیر (Variable Name) | کاربرد |
|---|---|
| `SUPABASE_URL` | نشانی API پروژه `tak1-support` (در Cloud معمولاً خودکار تزریق می‌شود؛ در صورت نیاز مقداردهی کنید). |
| `SUPABASE_SERVICE_ROLE_KEY` | کلید Service Role برای عملیات سرور-به-سرور در Edge Functions (فقط سمت سرور). |
| `SUPPORT_SESSION_SECRET` | رشته تصادفی حداقل ۳۲ بایتی برای امضای HMAC-SHA256 توکن‌های نشست مشتریان اندروید. |
| `SUPPORT_SUPABASE_JWT_SECRET` | کلید JWT Secret پروژه `tak1-support` (اختیاری؛ برای صدور `realtimeJwt` با `tak1_scope=support_customer` جهت Realtime مستقیم). |
| `ALLOWED_WEB_ORIGINS` | فهرست دامنه‌های مجاز پنل وب با کاما (مانند `https://admin.example.com` یا برای تست محلی `http://localhost:3000`). اگر خالی بماند، درخواست‌های مرورگر با `Origin` نامعتبر مسدود می‌شوند (بدون Fallback به `*`). |

> نکته: برای درخواست‌های اپلیکیشن اندروید (OkHttp) که هدر `Origin` ارسال نمی‌کنند، دسترسی عادی برقرار است و هیچ هدر `*` ارسال نمی‌شود.

---

## ۴. ایجاد حساب مدیر پشتیبانی (Admin RBAC)

1. در **Supabase Dashboard → Authentication → Providers → Email** ثبت‌نام عمومی (`Enable Signups`) را غیرفعال نگه دارید و کاربر مالک را در **Authentication → Users** بسازید یا دعوت کنید.
2. سپس با اجرای فایل نمونه `supabase/seed_admin.sql.example` در **SQL Editor**، شناسه کاربر را با نقش `super_admin` در `public.admin_users` ثبت کنید:
   ```sql
   INSERT INTO public.admin_users (user_id, role, is_active, display_name)
   SELECT id, 'super_admin', true, 'پشتیبانی همراه تک۱'
   FROM auth.users
   WHERE lower(email) = lower('YOUR_ADMIN_EMAIL');
   ```
همه سیاست‌های RLS و تابع `admin-support` تنها کاربران فعال حاضر در `public.admin_users` را به‌عنوان مدیر می‌پذیرند.

---

## ۵. استقرار Edge Functions در پروژه `tak1-support`

### روش الف — استقرار از طریق Supabase Dashboard (بدون نیاز به CLI)
1. وارد پروژه **`tak1-support`** در Supabase Dashboard شوید و به بخش **Edge Functions** بروید.
2. با استفاده از **Deploy a new function → Via Editor** (یا بارگذاری فایل‌ها)، سه تابع زیر را دقیقاً با همین نام‌ها ایجاد/به‌روزرسانی کنید:
   - `support-session`
   - `support-messages`
   - `admin-support`
3. برای هر تابع، کدهای مربوط به پوشه خودش (`index.ts` و `handler.ts`) به‌همراه پوشه مشترک `_shared/` (`db.ts` و `security.ts`) را قرار دهید.
4. در تنظیمات هر سه تابع در Dashboard، گزینه **Enforce JWT Verification (Verify JWT with legacy secret)** را **خاموش (`OFF`)** بگذارید (معادل `verify_jwt = false` در `supabase/config.toml`)؛ زیرا هر تابع احراز هویت اختصاصی و سخت‌گیرانه خود را انجام می‌دهد.
5. مطمئن شوید هر ۵ متغیر بخش ۳ در **Edge Functions → Secrets** ذخیره شده‌اند و سپس توابع را **Deploy** کنید.

### روش ب — استقرار با Supabase CLI
```bash
supabase link --project-ref <TAK1_SUPPORT_PROJECT_REF>
supabase db push
supabase secrets set \
  SUPPORT_SESSION_SECRET="..." \
  SUPPORT_SUPABASE_JWT_SECRET="..." \
  ALLOWED_WEB_ORIGINS="https://your-admin-domain.example"
supabase functions deploy support-session --no-verify-jwt
supabase functions deploy support-messages --no-verify-jwt
supabase functions deploy admin-support --no-verify-jwt
```

---

## ۶. اجرای تست‌های امنیتی و یکپارچه‌سازی به‌صورت محلی

برای اجرای تست‌های کامل Edge Functions و منطق پنل وب:
```bash
npm --prefix web test
```
و برای بررسی بیلد تولیدی پنل مدیریت وب:
```bash
NODE_ENV=production npm --prefix web run build
```

---

## ۷. معماری اعلان‌ها (Realtime + Push)

- در زمان باز بودن صفحه گفتگو در اپلیکیشن، `SupabaseRealtimeClient` پیام‌های جدید مدیر را به‌صورت زنده دریافت می‌کند و هنگام اتصال مجدد، همگام‌سازی تفاضلی از `support-messages` انجام می‌شود.
- برای اعلان‌های پس‌زمینه (FCM)، اپلیکیشن توکن دستگاه را با `action: "register_push_token"` در `public.support_push_tokens` ذخیره می‌کند تا در صورت نیاز از طریق Database Webhook روی درج پیام‌های `admin` اطلاع‌رسانی شود.
