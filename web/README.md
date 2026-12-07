# TAK1 Support Center — Web Admin Panel (`Next.js` + `Supabase`)

## راه‌اندازی محلی
```bash
cd web
cp .env.example .env.local
# مقادیر NEXT_PUBLIC_SUPABASE_URL و NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY را وارد کنید
npm install
npm run dev
```
سپس به آدرس `/admin/login` یا `/admin/support` بروید.

## استقرار روی Vercel
1. ریپازیتوری را به Vercel متصل کنید و Root Directory را روی `web` تنظیم کنید.
2. متغیرهای محیطی زیر را در تنظیمات پروژه Vercel وارد کنید:
   - `NEXT_PUBLIC_SUPABASE_URL`
   - `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`
3. هرگز کلید `SUPABASE_SERVICE_ROLE_KEY` را در متغیرهای `NEXT_PUBLIC_*` قرار ندهید.
