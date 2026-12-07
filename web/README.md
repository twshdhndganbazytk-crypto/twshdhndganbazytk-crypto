# TAK1 Support Center — پنل مدیریت وب (Passwordless Passkeys + Next.js + Supabase)

این پنل مدیریت بدون فرم ایمیل و رمز عبور کار می‌کند و ورود مدیر فقط از طریق **WebAuthn Passkeys**، تایید **`public.admin_users`** و کوکی پایدار **`HttpOnly; Secure; SameSite=Lax`** انجام می‌شود.

---

## ۱. Migration پایگاه‌داده (پروژه `tak1-support`)
علاوه بر فایل‌های `0001` و `0002`، فایل زیر را در **Supabase Dashboard ← SQL Editor** اجرا کنید (هیچ داده یا جدولی حذف نمی‌شود):
- `supabase/migrations/202612070003_tak1_admin_passkeys.sql`

و مطمئن شوید کاربر مدیر شما در `auth.users` ساخته شده و در `public.admin_users` با `is_active = true` ثبت شده است (`supabase/seed_admin.sql.example`).

---

## ۲. متغیرهای محیطی لازم (Environment Variables)

### متغیرهای عمومی (`NEXT_PUBLIC_*`)
- `NEXT_PUBLIC_SUPABASE_URL` — نشانی پروژه Supabase (`https://<REF>.supabase.co`)
- `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY` — کلید Publishable / Anon پروژه Supabase

### متغیرهای محرمانه فقط سمت سرور (هرگز پیشوند `NEXT_PUBLIC_` ندهید!)
- `SUPABASE_SERVICE_ROLE_KEY` — کلید Service Role پروژه Supabase (فقط در سرور Next.js برای بررسی `admin_users`، مدیریت Passkeyها و Sessionها و پل سروری Supabase Auth)
- `ADMIN_SESSION_SECRET` — رشته تصادفی حداقل ۳۲ بایتی برای امضای کوکی‌های پایدار نشست مدیر (`HttpOnly`) تا بعد از ریستارت سرور یا مرورگر معتبر بمانند

### متغیرهای اختیاری
- `ADMIN_PASSKEY_SETUP_SECRET` — **اختیاری** (حداقل ۸ کاراکتر). اگر تنظیم **نشود** (یا حذف شود)، صفحه اول بدون نیاز به وارد کردن هیچ کدی، با **یک کلیک** اولین Passkey را ثبت و بلافاصله قفل می‌شود.
- `ADMIN_BOOTSTRAP_EMAIL` — در صورت وجود چند مدیر فعال، مشخص می‌کند اولین Passkey برای کدام ایمیل ثبت شود
- `WEBAUTHN_ORIGIN` و `WEBAUTHN_RP_ID` — در صورت استقرار پشت دامنه سفارشی یا پراکسی چندلایه (مثلاً `https://support.yourdomain.com` و `support.yourdomain.com`)

---

## ۳. استقرار روی Render (Web Service)
1. در داشبورد **Render** یک سرویس جدید **Web Service** بسازید و مخزن GitHub پروژه را به آن متصل کنید.
2. تنظیمات Build و Start را به‌شکل زیر قرار دهید:
   - **Root Directory:** `web`
   - **Build Command:** `npm ci && npm run build`
   - **Start Command:** `npm run start`
3. در تب **Environment**، متغیرهای `NEXT_PUBLIC_SUPABASE_URL`، `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`، `SUPABASE_SERVICE_ROLE_KEY` و `ADMIN_SESSION_SECRET` را اضافه کنید (اگر می‌خواهید در اولین ورود هیچ کدی نخواهد، `ADMIN_PASSKEY_SETUP_SECRET` را خالی بگذارید یا نسازید).
4. در تنظیمات Edge Functionهای Supabase (`ALLOWED_WEB_ORIGINS`) نشانی کامل دامنه Render (مثلاً `https://tak1-support-admin.onrender.com`) را نیز اضافه کنید.

---

## ۴. ثبت اولیه کلید عبور (Initial Passkey Enrollment)
1. پس از اجرای Migration `0003` در Supabase و بالا آمدن سرویس روی Render، نشانی `/admin/login` را باز کنید.
2. در اولین مراجعه (وقتی هنوز هیچ کلید عبوری ثبت نشده است)، بدون نیاز به ایمیل و رمز عبور، دکمه **«ورود مستقیم و ثبت Passkey روی این دستگاه»** را بزنید و اثر انگشت، Face ID یا قفل صفحه دستگاه خود را تایید کنید.
3. پس از ثبت اولین Passkey:
   - ثبت‌نام اولیه به‌طور خودکار **قفل** می‌شود و کسی دیگر نمی‌تواند کلید جدید ثبت کند.
   - نشست شما با کوکی `HttpOnly; Secure; SameSite=Lax` تا ۳۰ روز ذخیره می‌ماند و با بستن و باز کردن مرورگر هم وارد پنل می‌مانید.
   - برای افزودن کلید عبور دوم (مثلاً روی موبایل یا لپ‌تاپ دیگر)، از داخل خود داشبورد روی دکمه **«کلیدهای عبور»** کلیک کنید.
