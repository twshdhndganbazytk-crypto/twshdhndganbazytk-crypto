# TAK1 Support Center — Supabase Setup & Security Guide

## 1. Apply Database Migration
Run the SQL migration in your Supabase SQL Editor or via Supabase CLI:
- File: `supabase/migrations/202612070001_tak1_support_center.sql`
- CLI command:
  ```bash
  supabase db push
  ```

## 2. Configure Edge Function Secrets
Set the following server-only secrets in Supabase (`supabase secrets set ...`):
- `SUPPORT_SESSION_SECRET`: Random 32+ byte secret used to sign short-lived customer support session tokens (never put in Android or browser code).
- `SUPPORT_SUPABASE_JWT_SECRET`: Optional Supabase JWT secret (from Project Settings → API → JWT Secret) if you want Android clients to receive short-lived `tak1_scope=support_customer` JWTs for direct RLS-protected Supabase Realtime WebSocket streaming.
- `ALLOWED_WEB_ORIGINS`: Comma-separated production origin(s) for the admin website (e.g., `https://admin.tak1.example.com`).

Deploy all three functions:
```bash
supabase functions deploy support-session --no-verify-jwt
supabase functions deploy support-messages --no-verify-jwt
supabase functions deploy admin-support --no-verify-jwt
```

## 3. Create Administrator Account (No Public Signup)
1. In **Supabase Dashboard → Authentication → Providers → Email**, disable public signups if desired, and manually invite/create the owner's email/password user in **Authentication → Users**.
2. Grant admin access safely using `supabase/seed_admin.sql.example`:
   ```sql
   INSERT INTO public.admin_users (user_id, role, is_active, display_name)
   SELECT id, 'super_admin', true, 'پشتیبانی همراه تک۱'
   FROM auth.users
   WHERE lower(email) = lower('YOUR_ADMIN_EMAIL');
   ```
Never rely on client-side `user_metadata.is_admin`; all RLS policies and Edge Functions check `public.admin_users`.

## 4. Notifications Architecture (Realtime + Optional Push)
- While the Android app is open or running `SupportScreen`, `SupabaseRealtimeClient` receives new admin replies immediately over Supabase Realtime WebSockets and falls back to incremental `support-messages` delta sync on reconnection.
- When a new admin reply arrives while the user is not viewing that conversation, Android displays an immediate local notification via `NotificationHelper` (`POST_NOTIFICATIONS`).
- For background push notifications when the app is completely killed:
  1. Android stores the device's FCM token via `POST /functions/v1/support-messages` (`action: "register_push_token"`) into `public.support_push_tokens`.
  2. Configure a Supabase Database Webhook on `INSERT` into `public.support_messages` (`sender_type = 'admin'`) calling a Firebase Cloud Messaging v1 sender Edge Function with your server-side Google Service Account credentials (never commit FCM keys to source control).
