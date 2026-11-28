-- ============================================================================
-- Migration: Registration Security, RLS Upsert Policies & Schema Compatibility
-- Fixes:
-- 1. Server-side unique merchant_id allocation in register_merchant_workspace
--    (prevents existing-merchant OWNER hijack and removes client p_merchant_id).
-- 2. Adds missing UPDATE RLS policies on transactions and stock_movements so
--    idempotent upserts (?on_conflict=id) work after re-login/offline flush.
-- 3. Aligns merchants.updated_at default, created_at consistency, and
--    manage_merchant_subscription parameters (p_add_days / SET_STATUS / DELETE_MERCHANT).
-- ============================================================================

-- 1. Fix merchants.updated_at default safely if an older bigint/timestamptz mismatch exists
ALTER TABLE public.merchants
  ALTER COLUMN updated_at SET DEFAULT (extract(epoch from now()) * 1000)::bigint;

-- 2. Ensure transactions and stock_movements support ON CONFLICT DO UPDATE via RLS
DROP POLICY IF EXISTS transactions_update ON public.transactions;
CREATE POLICY transactions_update ON public.transactions
  FOR UPDATE TO authenticated
  USING (
    public.has_merchant_permission(merchant_id, 'transactions_create')
    OR public.has_merchant_permission(merchant_id, 'stock_manage')
  )
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'transactions_create')
    OR public.has_merchant_permission(merchant_id, 'stock_manage')
  );

DROP POLICY IF EXISTS stock_movements_update ON public.stock_movements;
CREATE POLICY stock_movements_update ON public.stock_movements
  FOR UPDATE TO authenticated
  USING (
    public.has_merchant_permission(merchant_id, 'stock_manage')
    OR public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'transactions_create')
  )
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'stock_manage')
    OR public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'transactions_create')
  );

-- 3. Drop all legacy register_merchant_workspace overloads (including client-controlled p_merchant_id)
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
  p_referred_by_code TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_user_email TEXT := COALESCE(NULLIF(trim(p_email), ''), NULLIF(trim(auth.jwt() ->> 'email'), ''), '');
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

  PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);

  LOOP
    v_attempts := v_attempts + 1;
    v_merchant_id := 'MER-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 10));

    INSERT INTO public.merchants (
      merchant_id, owner_auth_user_id, store_name, owner_name, mobile_number, email, upi_vpa,
      category, shop_address, gst_number, active_plan, days_remaining, is_trial_active, is_registered,
      status, expiry, active_language, soundbox_language, soundbox_enabled, referral_code,
      referral_count, referred_by_code, security_pin_hash, has_custom_security_pin, updated_at
    ) VALUES (
      v_merchant_id, v_uid, trim(p_store_name), trim(p_owner_name), COALESCE(p_mobile_number, ''),
      v_user_email, COALESCE(p_upi_vpa, ''), COALESCE(p_category, ''),
      COALESCE(p_shop_address, ''), upper(COALESCE(p_gst_number, '')),
      '7-Day Free Trial', 7, TRUE, TRUE, 'ACTIVE', '7-Day Free Trial',
      COALESCE(p_active_language, 'ગુજરાતી'), COALESCE(p_soundbox_language, 'ગુજરાતી'),
      COALESCE(p_soundbox_enabled, TRUE), 'MP-' || upper(substr(replace(v_merchant_id, 'MER-', ''), 1, 8)),
      0, COALESCE(p_referred_by_code, ''), COALESCE(p_security_pin_hash, ''), COALESCE(p_has_custom_pin, FALSE),
      (extract(epoch from now()) * 1000)::bigint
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
  );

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
  TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN, TEXT, TEXT, BOOLEAN, TEXT
) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.register_merchant_workspace(
  TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN, TEXT, TEXT, BOOLEAN, TEXT
) TO authenticated;

-- 4. Align manage_merchant_subscription with Android / Edge Function actions and params
DO $$
DECLARE
  v_proc RECORD;
BEGIN
  FOR v_proc IN
    SELECT p.oid::regprocedure AS sig
    FROM pg_proc p
    WHERE p.pronamespace = 'public'::regnamespace
      AND p.proname = 'manage_merchant_subscription'
  LOOP
    EXECUTE format('DROP FUNCTION IF EXISTS %s', v_proc.sig);
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION public.manage_merchant_subscription(
  p_action TEXT,
  p_merchant_id TEXT,
  p_days INTEGER DEFAULT NULL,
  p_add_days INTEGER DEFAULT NULL,
  p_status TEXT DEFAULT 'ACTIVE',
  p_plan_name TEXT DEFAULT 'Vyapar Pro'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_current public.merchants%ROWTYPE;
  v_days INTEGER := GREATEST(1, COALESCE(p_add_days, p_days, 30));
  v_new_days INTEGER;
  v_new_status TEXT;
  v_action TEXT := upper(trim(COALESCE(p_action, '')));
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;
  IF NOT (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')) THEN
    RAISE EXCEPTION 'Forbidden: Admin + MFA AAL2 required for subscription system changes';
  END IF;

  SELECT * INTO v_current FROM public.merchants WHERE merchant_id = p_merchant_id FOR UPDATE;
  IF v_current.merchant_id IS NULL THEN RAISE EXCEPTION 'Merchant not found'; END IF;

  PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);

  IF v_action = 'TOGGLE_STATUS' THEN
    v_new_status := CASE WHEN v_current.status = 'ACTIVE' THEN 'SUSPENDED' ELSE 'ACTIVE' END;
    UPDATE public.merchants
    SET status = v_new_status, updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE merchant_id = p_merchant_id;
    RETURN jsonb_build_object('ok', TRUE, 'status', v_new_status);
  ELSIF v_action = 'SET_STATUS' THEN
    v_new_status := CASE WHEN upper(trim(COALESCE(p_status, 'ACTIVE'))) = 'SUSPENDED' THEN 'SUSPENDED' ELSE 'ACTIVE' END;
    UPDATE public.merchants
    SET status = v_new_status, updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE merchant_id = p_merchant_id;
    RETURN jsonb_build_object('ok', TRUE, 'status', v_new_status);
  ELSIF v_action = 'EXTEND_DAYS' OR v_action = 'ACTIVATE_PRO' THEN
    v_new_days := GREATEST(0, CASE WHEN v_action = 'EXTEND_DAYS' THEN v_current.days_remaining + v_days ELSE v_days END);
    UPDATE public.merchants
    SET active_plan = COALESCE(NULLIF(trim(p_plan_name), ''), v_current.active_plan),
        days_remaining = v_new_days,
        is_trial_active = FALSE,
        status = 'ACTIVE',
        updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE merchant_id = p_merchant_id;
    RETURN jsonb_build_object('ok', TRUE, 'days_remaining', v_new_days, 'status', 'ACTIVE');
  ELSIF v_action = 'DELETE_MERCHANT' THEN
    IF public.platform_admin_role() <> 'SUPER_ADMIN' THEN
      RAISE EXCEPTION 'Forbidden: SUPER_ADMIN with MFA AAL2 required to delete merchant';
    END IF;
    DELETE FROM public.merchants WHERE merchant_id = p_merchant_id;
    RETURN jsonb_build_object('ok', TRUE, 'deleted', TRUE, 'merchant_id', p_merchant_id);
  END IF;

  RAISE EXCEPTION 'Unsupported action: %', p_action;
END;
$$;

REVOKE ALL ON FUNCTION public.manage_merchant_subscription(
  TEXT, TEXT, INTEGER, INTEGER, TEXT, TEXT
) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.manage_merchant_subscription(
  TEXT, TEXT, INTEGER, INTEGER, TEXT, TEXT
) TO authenticated;
