-- ============================================================================
-- TAK1 Support Center — Passwordless WebAuthn Passkeys & Persistent Admin Sessions
-- Additive migration: preserves all existing tables, triggers, RLS, and data.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Administrator WebAuthn Passkeys
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.admin_passkeys (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES public.admin_users(user_id) ON DELETE CASCADE,
    credential_id text NOT NULL UNIQUE,
    public_key text NOT NULL,
    counter bigint NOT NULL DEFAULT 0 CHECK (counter >= 0),
    transports text[] NOT NULL DEFAULT '{}',
    device_type text NOT NULL DEFAULT 'singleDevice',
    backed_up boolean NOT NULL DEFAULT false,
    label text NOT NULL DEFAULT 'کلید عبور مدیر'
        CHECK (char_length(trim(label)) BETWEEN 1 AND 80),
    created_at timestamptz NOT NULL DEFAULT now(),
    last_used_at timestamptz
);

CREATE INDEX IF NOT EXISTS idx_admin_passkeys_user_id
    ON public.admin_passkeys (user_id);

ALTER TABLE public.admin_passkeys ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_passkeys FORCE ROW LEVEL SECURITY;
-- Zero RLS policies: accessible ONLY via service_role on the Next.js server.

-- ----------------------------------------------------------------------------
-- 2. Single-Use WebAuthn Registration / Authentication Challenges
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.admin_webauthn_challenges (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    challenge text NOT NULL UNIQUE,
    purpose text NOT NULL CHECK (purpose IN ('registration', 'authentication')),
    user_id uuid REFERENCES public.admin_users(user_id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_admin_webauthn_challenges_expires_at
    ON public.admin_webauthn_challenges (expires_at);

ALTER TABLE public.admin_webauthn_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_webauthn_challenges FORCE ROW LEVEL SECURITY;
-- Zero RLS policies: accessible ONLY via service_role on the Next.js server.

-- ----------------------------------------------------------------------------
-- 3. Persistent Server-Verified Administrator Sessions (HttpOnly Cookie Backing)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.admin_sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES public.admin_users(user_id) ON DELETE CASCADE,
    token_hash text NOT NULL UNIQUE,
    user_agent text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);

CREATE INDEX IF NOT EXISTS idx_admin_sessions_user_id
    ON public.admin_sessions (user_id);
CREATE INDEX IF NOT EXISTS idx_admin_sessions_expires_at
    ON public.admin_sessions (expires_at);

ALTER TABLE public.admin_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_sessions FORCE ROW LEVEL SECURITY;
-- Zero RLS policies: accessible ONLY via service_role on the Next.js server.

NOTIFY pgrst, 'reload schema';
