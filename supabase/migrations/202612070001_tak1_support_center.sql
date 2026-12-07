-- ============================================================================
-- TAK1 Support Center — PostgreSQL Schema, Triggers, Indexes & Strict RLS
-- Preserves all client-side Room tables and enforces zero-trust server access.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ----------------------------------------------------------------------------
-- 1. Admin Users RBAC Table (NEVER trust client-controlled metadata/flags)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.admin_users (
    user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    role text NOT NULL DEFAULT 'support_admin'
        CHECK (role IN ('support_admin', 'super_admin')),
    is_active boolean NOT NULL DEFAULT true,
    display_name text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.admin_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_users FORCE ROW LEVEL SECURITY;

-- Only an authenticated user can inspect their own admin status; never writable by clients.
DROP POLICY IF EXISTS "admin_users_self_read" ON public.admin_users;
CREATE POLICY "admin_users_self_read"
    ON public.admin_users
    FOR SELECT
    TO authenticated
    USING (user_id = auth.uid());

CREATE OR REPLACE FUNCTION public.is_support_admin()
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.admin_users au
        WHERE au.user_id = auth.uid()
          AND au.is_active = true
    );
$$;

REVOKE ALL ON FUNCTION public.is_support_admin() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_support_admin() TO authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 2. Customer Installation Sessions (Prevents conversation UUID enumeration)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.support_customer_sessions (
    customer_id uuid PRIMARY KEY,
    secret_hash text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.support_customer_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_customer_sessions FORCE ROW LEVEL SECURITY;
-- Zero RLS policies on support_customer_sessions: accessible ONLY via service_role Edge Functions.

-- ----------------------------------------------------------------------------
-- 3. Server-Side Rate Limiting Buckets
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.support_rate_limits (
    bucket_key text PRIMARY KEY,
    window_start timestamptz NOT NULL DEFAULT now(),
    request_count integer NOT NULL DEFAULT 0 CHECK (request_count >= 0)
);

ALTER TABLE public.support_rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_rate_limits FORCE ROW LEVEL SECURITY;
-- Accessible ONLY via service_role Edge Functions.

-- ----------------------------------------------------------------------------
-- 4. Support Conversations
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.support_conversations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES public.support_customer_sessions(customer_id) ON DELETE CASCADE,
    client_creation_key text NOT NULL UNIQUE,
    customer_name text NOT NULL
        CHECK (char_length(trim(customer_name)) BETWEEN 2 AND 80),
    customer_phone text NOT NULL
        CHECK (char_length(trim(customer_phone)) BETWEEN 7 AND 24),
    initial_problem text NOT NULL
        CHECK (char_length(trim(initial_problem)) BETWEEN 5 AND 240),
    status text NOT NULL DEFAULT 'new'
        CHECK (status IN ('new', 'in_progress', 'waiting_for_customer', 'answered', 'closed')),
    assigned_admin_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    last_message_preview text NOT NULL DEFAULT '',
    unread_customer_count integer NOT NULL DEFAULT 0 CHECK (unread_customer_count >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    last_message_at timestamptz NOT NULL DEFAULT now(),
    closed_at timestamptz
);

CREATE INDEX IF NOT EXISTS idx_support_conversations_status
    ON public.support_conversations (status);
CREATE INDEX IF NOT EXISTS idx_support_conversations_customer_phone
    ON public.support_conversations (customer_phone);
CREATE INDEX IF NOT EXISTS idx_support_conversations_last_message_at
    ON public.support_conversations (last_message_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_conversations_created_at
    ON public.support_conversations (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_conversations_customer_id
    ON public.support_conversations (customer_id);

-- ----------------------------------------------------------------------------
-- 5. Support Messages
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.support_messages (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id uuid NOT NULL REFERENCES public.support_conversations(id) ON DELETE CASCADE,
    sender_type text NOT NULL CHECK (sender_type IN ('customer', 'admin')),
    sender_id text NOT NULL CHECK (char_length(trim(sender_id)) BETWEEN 1 AND 128),
    client_message_id text NOT NULL CHECK (char_length(trim(client_message_id)) BETWEEN 1 AND 128),
    message_text text NOT NULL CHECK (char_length(trim(message_text)) BETWEEN 1 AND 1000),
    created_at timestamptz NOT NULL DEFAULT now(),
    delivered_at timestamptz NOT NULL DEFAULT now(),
    read_at timestamptz,
    CONSTRAINT uq_support_messages_client_id UNIQUE (conversation_id, client_message_id)
);

CREATE INDEX IF NOT EXISTS idx_support_messages_conversation_id
    ON public.support_messages (conversation_id);
CREATE INDEX IF NOT EXISTS idx_support_messages_created_at
    ON public.support_messages (created_at ASC);
CREATE INDEX IF NOT EXISTS idx_support_messages_conv_created
    ON public.support_messages (conversation_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_support_messages_unread
    ON public.support_messages (conversation_id, sender_type, read_at);

-- ----------------------------------------------------------------------------
-- 6. Optional Push Token Storage (Android FCM readiness)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.support_push_tokens (
    customer_id uuid PRIMARY KEY REFERENCES public.support_customer_sessions(customer_id) ON DELETE CASCADE,
    fcm_token text NOT NULL CHECK (char_length(trim(fcm_token)) BETWEEN 20 AND 512),
    platform text NOT NULL DEFAULT 'android',
    updated_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.support_push_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_push_tokens FORCE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------
-- 7. Automatic Metadata & Timestamp Triggers
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.handle_new_support_message()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
    IF NEW.sender_type = 'customer' THEN
        UPDATE public.support_conversations
        SET
            last_message_at = NEW.created_at,
            updated_at = now(),
            last_message_preview = left(NEW.message_text, 120),
            unread_customer_count = unread_customer_count + 1,
            status = CASE
                WHEN status IN ('answered', 'waiting_for_customer') THEN 'in_progress'
                ELSE status
            END
        WHERE id = NEW.conversation_id;
    ELSE
        UPDATE public.support_conversations
        SET
            last_message_at = NEW.created_at,
            updated_at = now(),
            last_message_preview = left(NEW.message_text, 120),
            unread_customer_count = 0,
            assigned_admin_id = COALESCE(
                assigned_admin_id,
                CASE
                    WHEN NEW.sender_id ~* '^[0-9a-f-]{36}$' THEN NEW.sender_id::uuid
                    ELSE NULL
                END
            ),
            status = CASE
                WHEN status IN ('new', 'in_progress') THEN 'answered'
                ELSE status
            END
        WHERE id = NEW.conversation_id;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_support_messages_after_insert ON public.support_messages;
CREATE TRIGGER trg_support_messages_after_insert
    AFTER INSERT ON public.support_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_support_message();

CREATE OR REPLACE FUNCTION public.handle_support_conversation_updated_at()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = now();
    IF NEW.status = 'closed' AND OLD.status <> 'closed' THEN
        NEW.closed_at = COALESCE(NEW.closed_at, now());
    ELSIF NEW.status <> 'closed' AND OLD.status = 'closed' THEN
        NEW.closed_at = NULL;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_support_conversations_before_update ON public.support_conversations;
CREATE TRIGGER trg_support_conversations_before_update
    BEFORE UPDATE ON public.support_conversations
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_support_conversation_updated_at();

-- ----------------------------------------------------------------------------
-- 8. Row Level Security Policies
-- ----------------------------------------------------------------------------
ALTER TABLE public.support_conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_conversations FORCE ROW LEVEL SECURITY;

ALTER TABLE public.support_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages FORCE ROW LEVEL SECURITY;

-- Support Conversations:
-- 1) Active admins (verified via public.admin_users) can view and update all conversations.
-- 2) Scoped customer Realtime/JWT sessions can ONLY view their own customer_id rows.
-- 3) Direct INSERT/DELETE by anon or non-admin users is denied (customer starts via Edge Function).
DROP POLICY IF EXISTS "support_conversations_admin_select" ON public.support_conversations;
CREATE POLICY "support_conversations_admin_select"
    ON public.support_conversations
    FOR SELECT
    TO authenticated
    USING (public.is_support_admin());

DROP POLICY IF EXISTS "support_conversations_customer_select" ON public.support_conversations;
CREATE POLICY "support_conversations_customer_select"
    ON public.support_conversations
    FOR SELECT
    TO authenticated
    USING (
        (auth.jwt() ->> 'tak1_scope') = 'support_customer'
        AND customer_id::text = auth.uid()::text
    );

DROP POLICY IF EXISTS "support_conversations_admin_update" ON public.support_conversations;
CREATE POLICY "support_conversations_admin_update"
    ON public.support_conversations
    FOR UPDATE
    TO authenticated
    USING (public.is_support_admin())
    WITH CHECK (public.is_support_admin());

-- Support Messages:
-- 1) Active admins can read all messages, insert admin replies, and mark customer messages read.
-- 2) Scoped customer sessions can ONLY read messages inside conversations belonging to their customer_id.
DROP POLICY IF EXISTS "support_messages_admin_select" ON public.support_messages;
CREATE POLICY "support_messages_admin_select"
    ON public.support_messages
    FOR SELECT
    TO authenticated
    USING (public.is_support_admin());

DROP POLICY IF EXISTS "support_messages_customer_select" ON public.support_messages;
CREATE POLICY "support_messages_customer_select"
    ON public.support_messages
    FOR SELECT
    TO authenticated
    USING (
        (auth.jwt() ->> 'tak1_scope') = 'support_customer'
        AND EXISTS (
            SELECT 1
            FROM public.support_conversations sc
            WHERE sc.id = conversation_id
              AND sc.customer_id::text = auth.uid()::text
        )
    );

DROP POLICY IF EXISTS "support_messages_admin_insert" ON public.support_messages;
CREATE POLICY "support_messages_admin_insert"
    ON public.support_messages
    FOR INSERT
    TO authenticated
    WITH CHECK (
        public.is_support_admin()
        AND sender_type = 'admin'
        AND sender_id = auth.uid()::text
    );

DROP POLICY IF EXISTS "support_messages_admin_update" ON public.support_messages;
CREATE POLICY "support_messages_admin_update"
    ON public.support_messages
    FOR UPDATE
    TO authenticated
    USING (public.is_support_admin())
    WITH CHECK (public.is_support_admin());

-- ----------------------------------------------------------------------------
-- 9. Supabase Realtime Publication
-- ----------------------------------------------------------------------------
ALTER TABLE public.support_conversations REPLICA IDENTITY FULL;
ALTER TABLE public.support_messages REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime'
          AND schemaname = 'public'
          AND tablename = 'support_conversations'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.support_conversations;
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime'
          AND schemaname = 'public'
          AND tablename = 'support_messages'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.support_messages;
    END IF;
END
$$;
