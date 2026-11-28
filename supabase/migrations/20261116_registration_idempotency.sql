-- ============================================================================
-- Migration: Idempotent Merchant Workspace Registration
-- Ensures a confirmed user cannot accidentally trigger duplicate merchant
-- creation if login / deep-link callback retries register_merchant_workspace.
-- ============================================================================

ALTER TABLE public.merchants
  ADD COLUMN IF NOT EXISTS registration_idempotency_key TEXT NOT NULL DEFAULT '';

CREATE UNIQUE INDEX IF NOT EXISTS ux_merchants_owner_idempotency
  ON public.merchants (owner_auth_user_id, registration_idempotency_key)
  WHERE registration_idempotency_key <> '';

DO $$
DECLARE
  v_proc RECORD;
BEGIN
  FOR v_proc IN
    SELECT p.oid::regprocedure AS sig
    FROM pg_proc p
    WHERE p.pronamespace = 'public'::regnamespace
      AND p.proname = 'register_merchant_workspace'
  LOOP
    EXECUTE format('REVOKE ALL ON FUNCTION %s FROM PUBLIC, anon, authenticated, service_role', v_proc.sig);
    EXECUTE format('DROP FUNCTION IF EXISTS %s', v_proc.sig);
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION public.register_merchant_workspace(
  p_store_name TEXT,
  p_owner_name TEXT,
  p_mobile_number TEXT DEFAULT '',
  p_email TEXT DEFAULT '',
  p_upi_vpa TEXT DEFAULT '',
  p_category TEXT DEFAULT '',
  p_shop_address TEXT DEFAULT '',
  p_gst_number TEXT DEFAULT '',
  p_security_pin_hash TEXT DEFAULT '',
  p_has_custom_pin BOOLEAN DEFAULT FALSE,
  p_active_language TEXT DEFAULT 'ગુજરાતી',
  p_soundbox_language TEXT DEFAULT 'ગુજરાતી',
  p_soundbox_enabled BOOLEAN DEFAULT TRUE,
  p_referred_by_code TEXT DEFAULT '',
  p_idempotency_key TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_user_email TEXT := COALESCE(NULLIF(trim(p_email), ''), NULLIF(trim(auth.jwt() ->> 'email'), ''), '');
  v_idempotency_key TEXT := trim(COALESCE(p_idempotency_key, ''));
  v_existing_merchant_id TEXT;
  v_merchant_id TEXT;
  v_attempts INTEGER := 0;
  v_cat_id TEXT;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required';
  END IF;
  IF char_length(trim(COALESCE(p_store_name, ''))) = 0 OR char_length(trim(COALESCE(p_owner_name, ''))) = 0 THEN
    RAISE EXCEPTION 'Validation error: store_name and owner_name are required';
  END IF;

  -- Idempotent replay check: return previously created workspace for this user + key
  IF v_idempotency_key <> '' THEN
    SELECT m.merchant_id INTO v_existing_merchant_id
    FROM public.merchants m
    WHERE m.owner_auth_user_id = v_uid
      AND m.registration_idempotency_key = v_idempotency_key
    LIMIT 1;

    IF v_existing_merchant_id IS NOT NULL THEN
      RETURN jsonb_build_object(
        'ok', TRUE,
        'merchant_id', v_existing_merchant_id,
        'role', 'OWNER',
        'idempotent_replay', TRUE
      );
    END IF;
  END IF;

  PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);

  LOOP
    v_attempts := v_attempts + 1;
    v_merchant_id := 'MER-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 10));

    INSERT INTO public.merchants (
      merchant_id, owner_auth_user_id, store_name, owner_name, mobile_number, email, upi_vpa,
      category, shop_address, gst_number, active_plan, days_remaining, is_trial_active, is_registered,
      status, expiry, active_language, soundbox_language, soundbox_enabled, referral_code,
      referral_count, referred_by_code, security_pin_hash, has_custom_security_pin,
      registration_idempotency_key, updated_at
    ) VALUES (
      v_merchant_id, v_uid, trim(p_store_name), trim(p_owner_name), COALESCE(p_mobile_number, ''),
      v_user_email, COALESCE(p_upi_vpa, ''), COALESCE(p_category, ''),
      COALESCE(p_shop_address, ''), upper(COALESCE(p_gst_number, '')),
      '7-Day Free Trial', 7, TRUE, TRUE, 'ACTIVE', '7-Day Free Trial',
      COALESCE(p_active_language, 'ગુજરાતી'), COALESCE(p_soundbox_language, 'ગુજરાતી'),
      COALESCE(p_soundbox_enabled, TRUE), 'MP-' || upper(substr(replace(v_merchant_id, 'MER-', ''), 1, 8)),
      0, COALESCE(p_referred_by_code, ''), COALESCE(p_security_pin_hash, ''), COALESCE(p_has_custom_pin, FALSE),
      v_idempotency_key, (extract(epoch from now()) * 1000)::bigint
    )
    ON CONFLICT (merchant_id) DO NOTHING;

    IF FOUND THEN
      EXIT;
    END IF;
    IF v_attempts >= 5 THEN
      RAISE EXCEPTION 'Could not allocate unique merchant_id';
    END IF;
  END LOOP;

  INSERT INTO public.merchant_users (
    merchant_id, auth_user_id, role, permissions, full_name, is_active
  ) VALUES (
    v_merchant_id, v_uid, 'OWNER', '{"all": true}'::jsonb, trim(p_owner_name), TRUE
  )
  ON CONFLICT (merchant_id, auth_user_id) DO NOTHING;

  SELECT id INTO v_cat_id FROM public.shop_categories WHERE display_name = p_category LIMIT 1;
  INSERT INTO public.merchant_shop_categories (id, merchant_id, category_id, custom_name, is_primary, is_active)
  VALUES (
    v_merchant_id || '_PRIMARY',
    v_merchant_id,
    v_cat_id,
    CASE WHEN v_cat_id IS NULL THEN COALESCE(NULLIF(trim(p_category), ''), 'Custom Shop') ELSE '' END,
    TRUE,
    TRUE
  )
  ON CONFLICT (id) DO UPDATE SET category_id = EXCLUDED.category_id, custom_name = EXCLUDED.custom_name;

  RETURN jsonb_build_object(
    'ok', TRUE,
    'merchant_id', v_merchant_id,
    'role', 'OWNER'
  );
END;
$$;

REVOKE ALL ON FUNCTION public.register_merchant_workspace(
  TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN, TEXT, TEXT, BOOLEAN, TEXT, TEXT
) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.register_merchant_workspace(
  TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN, TEXT, TEXT, BOOLEAN, TEXT, TEXT
) TO authenticated;
