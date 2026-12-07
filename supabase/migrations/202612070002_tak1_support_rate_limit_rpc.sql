-- ============================================================================
-- TAK1 Support Center — Concurrency-Safe Atomic Rate Limiting RPC
-- Additive migration: preserves all existing tables and data.
-- ============================================================================

CREATE OR REPLACE FUNCTION public.consume_support_rate_limit(
    p_bucket_key text,
    p_window_seconds integer DEFAULT 60,
    p_max_requests integer DEFAULT 25
)
RETURNS TABLE (
    allowed boolean,
    current_count integer,
    retry_after_seconds integer
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_now timestamptz := now();
    v_window_interval interval := make_interval(secs => GREATEST(p_window_seconds, 1));
    v_window_start timestamptz;
    v_count integer;
    v_elapsed numeric;
BEGIN
    IF p_bucket_key IS NULL OR char_length(trim(p_bucket_key)) = 0 THEN
        RAISE EXCEPTION 'bucket_key must not be empty';
    END IF;

    -- Ensure bucket row exists safely under concurrent inserts
    INSERT INTO public.support_rate_limits (bucket_key, window_start, request_count)
    VALUES (p_bucket_key, v_now, 0)
    ON CONFLICT (bucket_key) DO NOTHING;

    -- Lock single bucket row for the duration of this transaction
    SELECT sr.window_start, sr.request_count
    INTO v_window_start, v_count
    FROM public.support_rate_limits sr
    WHERE sr.bucket_key = p_bucket_key
    FOR UPDATE;

    IF v_window_start + v_window_interval <= v_now THEN
        UPDATE public.support_rate_limits
        SET window_start = v_now,
            request_count = 1
        WHERE bucket_key = p_bucket_key;

        RETURN QUERY SELECT true, 1, 0;
        RETURN;
    END IF;

    IF v_count >= GREATEST(p_max_requests, 1) THEN
        v_elapsed := EXTRACT(EPOCH FROM (v_now - v_window_start));
        RETURN QUERY SELECT
            false,
            v_count,
            GREATEST(1, CEIL(GREATEST(p_window_seconds, 1) - v_elapsed)::integer);
        RETURN;
    END IF;

    v_count := v_count + 1;
    UPDATE public.support_rate_limits
    SET request_count = v_count
    WHERE bucket_key = p_bucket_key;

    RETURN QUERY SELECT true, v_count, 0;
END;
$$;

REVOKE ALL ON FUNCTION public.consume_support_rate_limit(text, integer, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.consume_support_rate_limit(text, integer, integer) TO service_role;
