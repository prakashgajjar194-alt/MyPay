-- ============================================================================
-- Migration: 20261122_super_admin_merchant_separation_hardening.sql
-- Purpose:
--   Strict Account, Role, Registration & Recovery Isolation between
--   Merchant Accounts (e.g. hpgajjar194@gmail.com) and Dedicated Super Admin
--   Account (prakashgajjar194@gmail.com):
--
--   1. Merchant Registration can NEVER create or escalate to SUPER_ADMIN:
--        * `public.merchant_users.role` constrained strictly to
--          ('OWNER', 'MANAGER', 'CASHIER', 'STAFF').
--        * `public.platform_admins` locked with FORCE RLS, REVOKE INSERT/UPDATE/DELETE
--          from PUBLIC, anon, authenticated, AND BEFORE INSERT/UPDATE guard trigger
--          (`trg_guard_platform_admins_strict`) blocking any direct client mutation.
--        * `public.register_merchant_workspace(...)` hardened with `SET search_path = ''`,
--          strictly blocks any `SUPER_ADMIN` from registering as a Merchant, and
--          hardcodes `role = 'OWNER'` only.
--   2. Dedicated Super Admin Account Isolation:
--        * `public.bootstrap_initial_super_admin(...)` and `public.manage_platform_admin(...)`
--          refuse to promote any existing Merchant owner/member account
--          (`public.merchants` / `public.merchant_users`) into `SUPER_ADMIN`.
--        * Preserves immutable singleton `public.platform_bootstrap_state`, mandatory
--          atomic audit logging, Postgres-only bootstrap execution, and AAL2 MFA gate.
--   3. All SECURITY DEFINER & trigger functions use `SET search_path = ''`.
--
-- Prerequisites:
--   - `20261116_registration_idempotency.sql`
--   - `20261120_totp_recovery_and_aal2_security.sql` (Hardened v3)
--   - `20261121_super_admin_bootstrap_and_first_login_mfa.sql` (Hardened v2)
-- ============================================================================

-- ============================================================================
-- 1. LOCK `public.merchant_users` ROLE DOMAIN (IMPOSSIBLE TO STORE SUPER_ADMIN)
-- ============================================================================
DO $$
BEGIN
  IF pg_catalog.to_regclass('public.merchant_users') IS NOT NULL THEN
    IF NOT EXISTS (
      SELECT 1
      FROM pg_catalog.pg_constraint
      WHERE conname = 'chk_merchant_users_role_no_super_admin'
        AND conrelid = 'public.merchant_users'::regclass
    ) THEN
      ALTER TABLE public.merchant_users
        ADD CONSTRAINT chk_merchant_users_role_no_super_admin
        CHECK (pg_catalog.upper(pg_catalog.btrim(role)) IN ('OWNER', 'MANAGER', 'CASHIER', 'STAFF'));
    END IF;
  END IF;
END;
$$;

-- ============================================================================
-- 2. LOCK `public.platform_admins` AGAINST ANY CLIENT / MERCHANT ESCALATION
-- ============================================================================
ALTER TABLE public.platform_admins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_admins FORCE ROW LEVEL SECURITY;

REVOKE INSERT, UPDATE, DELETE ON TABLE public.platform_admins FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.guard_platform_admins_strict()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
DECLARE
  v_trusted_flag TEXT := COALESCE(pg_catalog.current_setting('app.trusted_platform_admin_mutation', TRUE), '');
  v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', TRUE), '');
  v_is_direct_postgres BOOLEAN := FALSE;
  v_target_role TEXT := pg_catalog.upper(pg_catalog.btrim(COALESCE(NEW.role, '')));
BEGIN
  v_is_direct_postgres := (
    auth.uid() IS NULL
    AND v_jwt_role = ''
    AND (
      session_user IN ('postgres', 'supabase_admin')
      OR EXISTS (
        SELECT 1
        FROM pg_catalog.pg_roles
        WHERE rolname = session_user
          AND rolsuper = TRUE
      )
    )
  );

  -- Block ANY direct client/REST/merchant mutation to platform_admins
  IF NOT v_is_direct_postgres AND v_trusted_flag <> 'on' THEN
    RAISE EXCEPTION 'Forbidden: Direct mutations to public.platform_admins are prohibited. Merchant accounts cannot self-assign SUPER_ADMIN.'
      USING ERRCODE = '42501';
  END IF;

  IF v_target_role NOT IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT') THEN
    RAISE EXCEPTION 'Validation error: Invalid platform_admins role "%"', NEW.role
      USING ERRCODE = '22023';
  END IF;

  -- Strictly block promoting any existing Merchant user/owner into SUPER_ADMIN
  IF v_target_role = 'SUPER_ADMIN' THEN
    IF EXISTS (
      SELECT 1 FROM public.merchants WHERE owner_auth_user_id = NEW.auth_user_id
    ) OR EXISTS (
      SELECT 1 FROM public.merchant_users WHERE auth_user_id = NEW.auth_user_id
    ) THEN
      RAISE EXCEPTION 'Forbidden: Existing Merchant accounts cannot be assigned SUPER_ADMIN role. Use a dedicated Super Admin email account.'
        USING ERRCODE = '42501';
    END IF;
  END IF;

  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.guard_platform_admins_strict() FROM PUBLIC, anon, authenticated;
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'service_role') THEN
    EXECUTE 'REVOKE ALL ON FUNCTION public.guard_platform_admins_strict() FROM service_role';
  END IF;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_platform_admins_strict ON public.platform_admins;
CREATE TRIGGER trg_guard_platform_admins_strict
  BEFORE INSERT OR UPDATE ON public.platform_admins
  FOR EACH ROW
  EXECUTE FUNCTION public.guard_platform_admins_strict();

-- ============================================================================
-- 3. HARDEN `public.register_merchant_workspace`
--    * Uses `SET search_path = ''`
--    * Strictly blocks SUPER_ADMIN accounts from creating a Merchant workspace
--    * Hardcodes `role = 'OWNER'` only; NEVER touches `public.platform_admins`
-- ============================================================================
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
SET search_path = ''
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_user_email TEXT := pg_catalog.lower(COALESCE(NULLIF(pg_catalog.btrim(p_email), ''), NULLIF(pg_catalog.btrim(auth.jwt() ->> 'email'), ''), ''));
  v_idempotency_key TEXT := pg_catalog.btrim(COALESCE(p_idempotency_key, ''));
  v_existing_merchant_id TEXT;
  v_merchant_id TEXT;
  v_attempts INTEGER := 0;
  v_cat_id TEXT;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  -- Strict Isolation: Dedicated SUPER_ADMIN accounts cannot register a Merchant workspace
  IF EXISTS (
    SELECT 1
    FROM public.platform_admins pa
    WHERE pa.auth_user_id = v_uid
      AND pg_catalog.upper(pg_catalog.btrim(COALESCE(pa.role, ''))) = 'SUPER_ADMIN'
  ) THEN
    RAISE EXCEPTION 'Forbidden: Dedicated SUPER_ADMIN accounts cannot register as a Merchant. Use a separate Merchant account.'
      USING ERRCODE = '42501';
  END IF;

  IF pg_catalog.char_length(pg_catalog.btrim(COALESCE(p_store_name, ''))) = 0
     OR pg_catalog.char_length(pg_catalog.btrim(COALESCE(p_owner_name, ''))) = 0 THEN
    RAISE EXCEPTION 'Validation error: store_name and owner_name are required' USING ERRCODE = '22023';
  END IF;

  -- Idempotent replay check: return previously created workspace for this user + key
  IF v_idempotency_key <> '' THEN
    SELECT m.merchant_id INTO v_existing_merchant_id
    FROM public.merchants m
    WHERE m.owner_auth_user_id = v_uid
      AND m.registration_idempotency_key = v_idempotency_key
    LIMIT 1;

    IF v_existing_merchant_id IS NOT NULL THEN
      RETURN pg_catalog.jsonb_build_object(
        'ok', TRUE,
        'merchant_id', v_existing_merchant_id,
        'role', 'OWNER',
        'idempotent_replay', TRUE
      );
    END IF;
  END IF;

  PERFORM pg_catalog.set_config('app.trusted_server_mutation', 'on', TRUE);

  LOOP
    v_attempts := v_attempts + 1;
    v_merchant_id := 'MER-' || pg_catalog.upper(pg_catalog.substr(pg_catalog.replace(pg_catalog.gen_random_uuid()::text, '-', ''), 1, 10));

    INSERT INTO public.merchants (
      merchant_id, owner_auth_user_id, store_name, owner_name, mobile_number, email, upi_vpa,
      category, shop_address, gst_number, active_plan, days_remaining, is_trial_active, is_registered,
      status, expiry, active_language, soundbox_language, soundbox_enabled, referral_code,
      referral_count, referred_by_code, security_pin_hash, has_custom_security_pin,
      registration_idempotency_key, updated_at
    ) VALUES (
      v_merchant_id, v_uid, pg_catalog.btrim(p_store_name), pg_catalog.btrim(p_owner_name), COALESCE(p_mobile_number, ''),
      v_user_email, COALESCE(p_upi_vpa, ''), COALESCE(p_category, ''),
      COALESCE(p_shop_address, ''), pg_catalog.upper(COALESCE(p_gst_number, '')),
      '7-Day Free Trial', 7, TRUE, TRUE, 'ACTIVE', '7-Day Free Trial',
      COALESCE(p_active_language, 'ગુજરાતી'), COALESCE(p_soundbox_language, 'ગુજરાતી'),
      COALESCE(p_soundbox_enabled, TRUE), 'MP-' || pg_catalog.upper(pg_catalog.substr(pg_catalog.replace(v_merchant_id, 'MER-', ''), 1, 8)),
      0, COALESCE(p_referred_by_code, ''), COALESCE(p_security_pin_hash, ''), COALESCE(p_has_custom_pin, FALSE),
      v_idempotency_key, (EXTRACT(EPOCH FROM pg_catalog.now()) * 1000)::bigint
    )
    ON CONFLICT (merchant_id) DO NOTHING;

    IF FOUND THEN
      EXIT;
    END IF;
    IF v_attempts >= 5 THEN
      RAISE EXCEPTION 'Could not allocate unique merchant_id';
    END IF;
  END LOOP;

  -- Merchant Registration ALWAYS assigns Merchant 'OWNER' ONLY — NEVER touches platform_admins!
  INSERT INTO public.merchant_users (
    merchant_id, auth_user_id, role, permissions, full_name, is_active
  ) VALUES (
    v_merchant_id, v_uid, 'OWNER', '{"all": true}'::jsonb, pg_catalog.btrim(p_owner_name), TRUE
  )
  ON CONFLICT (merchant_id, auth_user_id) DO NOTHING;

  SELECT id INTO v_cat_id FROM public.shop_categories WHERE display_name = p_category LIMIT 1;
  INSERT INTO public.merchant_shop_categories (id, merchant_id, category_id, custom_name, is_primary, is_active)
  VALUES (
    v_merchant_id || '_PRIMARY',
    v_merchant_id,
    v_cat_id,
    CASE WHEN v_cat_id IS NULL THEN COALESCE(NULLIF(pg_catalog.btrim(p_category), ''), 'Custom Shop') ELSE '' END,
    TRUE,
    TRUE
  )
  ON CONFLICT (id) DO UPDATE SET category_id = EXCLUDED.category_id, custom_name = EXCLUDED.custom_name;

  RETURN pg_catalog.jsonb_build_object(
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

-- ============================================================================
-- 4. UPDATE `bootstrap_initial_super_admin` & `manage_platform_admin`
--    * Set `app.trusted_platform_admin_mutation = 'on'` for the strict trigger
--    * Reject promoting any Merchant account (e.g. hpgajjar194@gmail.com)
--    * Preserve all Hardened v2 guarantees (singleton seal, atomic audit, AAL2)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.bootstrap_initial_super_admin(
  p_email TEXT,
  p_display_name TEXT DEFAULT 'Primary Super Admin',
  p_operator_note TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_clean_email TEXT := pg_catalog.lower(pg_catalog.btrim(COALESCE(p_email, '')));
  v_display_name TEXT := pg_catalog.btrim(COALESCE(NULLIF(pg_catalog.btrim(COALESCE(p_display_name, '')), ''), 'Primary Super Admin'));
  v_operator_note TEXT := pg_catalog.btrim(COALESCE(p_operator_note, ''));
  v_user_id UUID;
  v_email_confirmed_at TIMESTAMPTZ;
  v_bootstrap_already_sealed BOOLEAN := FALSE;
  v_any_super_admin_exists BOOLEAN := FALSE;
  v_actor_uid_not_null BOOLEAN := FALSE;
  v_audit_actor_uid UUID := NULL;
  v_now BIGINT := (EXTRACT(EPOCH FROM pg_catalog.now()) * 1000)::bigint;
BEGIN
  IF auth.uid() IS NOT NULL
     OR COALESCE(pg_catalog.current_setting('request.jwt.claim.role', TRUE), '') <> ''
     OR COALESCE(pg_catalog.current_setting('request.jwt.claims', TRUE), '') <> '' THEN
    RAISE EXCEPTION 'Forbidden: Initial Super Admin bootstrap cannot be invoked via HTTP/JWT (anon, authenticated, or service_role). Run directly in Supabase SQL Editor as postgres only.'
      USING ERRCODE = '42501';
  END IF;

  IF session_user NOT IN ('postgres', 'supabase_admin')
     AND NOT EXISTS (
       SELECT 1
       FROM pg_catalog.pg_roles
       WHERE rolname = session_user
         AND rolsuper = TRUE
     ) THEN
    RAISE EXCEPTION 'Forbidden: Initial Super Admin bootstrap is restricted to Supabase SQL Editor (postgres) only (session_user="%").', session_user
      USING ERRCODE = '42501';
  END IF;

  IF v_clean_email = ''
     OR v_clean_email NOT LIKE '%@%.%'
     OR v_clean_email LIKE '%replace%'
     OR v_clean_email LIKE '%example.com'
     OR v_clean_email LIKE '%yourdomain.com' THEN
    RAISE EXCEPTION 'Validation error: Provide a real confirmed admin email address'
      USING ERRCODE = '22023';
  END IF;

  IF pg_catalog.to_regclass('public.audit_logs') IS NULL THEN
    RAISE EXCEPTION 'Bootstrap error: public.audit_logs table is required for mandatory atomic audit logging'
      USING ERRCODE = '42P01';
  END IF;

  PERFORM pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext('bootstrap_initial_super_admin'));

  SELECT EXISTS (
    SELECT 1 FROM public.platform_bootstrap_state WHERE id = TRUE
  ) INTO v_bootstrap_already_sealed;

  IF v_bootstrap_already_sealed THEN
    RAISE EXCEPTION 'Forbidden: Initial Super Admin bootstrap has already been permanently sealed in public.platform_bootstrap_state. Use manage_platform_admin with SUPER_ADMIN + AAL2 instead.'
      USING ERRCODE = '42501';
  END IF;

  SELECT EXISTS (
    SELECT 1
    FROM public.platform_admins
    WHERE pg_catalog.upper(pg_catalog.btrim(COALESCE(role, ''))) = 'SUPER_ADMIN'
  ) INTO v_any_super_admin_exists;

  IF v_any_super_admin_exists THEN
    RAISE EXCEPTION 'Forbidden: A SUPER_ADMIN record already exists in public.platform_admins (active or inactive). One-time bootstrap is permanently disabled.'
      USING ERRCODE = '42501';
  END IF;

  SELECT id, email_confirmed_at
  INTO v_user_id, v_email_confirmed_at
  FROM auth.users
  WHERE pg_catalog.lower(email) = v_clean_email
    AND deleted_at IS NULL
  ORDER BY created_at ASC
  LIMIT 1;

  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'Bootstrap error: No Supabase Auth user found for email "%". Create the user in Supabase Dashboard -> Authentication -> Users first.', v_clean_email
      USING ERRCODE = 'P0002';
  END IF;

  IF v_email_confirmed_at IS NULL THEN
    RAISE EXCEPTION 'Bootstrap error: Email "%" is not confirmed in Supabase Auth yet. Confirm the email before promoting to SUPER_ADMIN.', v_clean_email
      USING ERRCODE = '42501';
  END IF;

  -- Strict Separation: Refuse to bootstrap an existing Merchant account as SUPER_ADMIN
  IF EXISTS (SELECT 1 FROM public.merchants WHERE owner_auth_user_id = v_user_id)
     OR EXISTS (SELECT 1 FROM public.merchant_users WHERE auth_user_id = v_user_id) THEN
    RAISE EXCEPTION 'Forbidden: Account "%" is already registered as a Merchant and cannot be bootstrapped as SUPER_ADMIN. Use a dedicated Super Admin email.', v_clean_email
      USING ERRCODE = '42501';
  END IF;

  PERFORM pg_catalog.set_config('app.trusted_platform_admin_mutation', 'on', TRUE);

  INSERT INTO public.platform_bootstrap_state (
    id, bootstrapped_auth_user_id, bootstrapped_email, bootstrapped_by_db_user, operator_note, bootstrapped_at
  ) VALUES (
    TRUE, v_user_id, v_clean_email, session_user::text, v_operator_note, v_now
  );

  INSERT INTO public.platform_admins (
    auth_user_id, role, display_name, email, is_active, updated_at
  ) VALUES (
    v_user_id, 'SUPER_ADMIN', v_display_name, v_clean_email, TRUE, v_now
  )
  ON CONFLICT (auth_user_id) DO UPDATE SET
    role = 'SUPER_ADMIN',
    display_name = EXCLUDED.display_name,
    email = EXCLUDED.email,
    is_active = TRUE,
    updated_at = v_now;

  SELECT a.attnotnull
  INTO v_actor_uid_not_null
  FROM pg_catalog.pg_attribute a
  WHERE a.attrelid = pg_catalog.to_regclass('public.audit_logs')
    AND a.attname = 'actor_uid'
    AND a.attnum > 0
    AND NOT a.attisdropped;

  IF COALESCE(v_actor_uid_not_null, FALSE) THEN
    v_audit_actor_uid := '00000000-0000-0000-0000-000000000000'::uuid;
  ELSE
    v_audit_actor_uid := NULL;
  END IF;

  INSERT INTO public.audit_logs (
    actor_uid, merchant_id, action, target_table, target_id, before_data, after_data
  ) VALUES (
    v_audit_actor_uid,
    '',
    'INITIAL_SUPER_ADMIN_BOOTSTRAPPED',
    'platform_admins',
    v_user_id::text,
    NULL,
    pg_catalog.jsonb_build_object(
      'actor_type', 'POSTGRES_SQL_EDITOR_OPERATOR',
      'operator_session_user', session_user::text,
      'operator_current_user', current_user::text,
      'operator_role', COALESCE(pg_catalog.current_setting('role', TRUE), ''),
      'operator_note', v_operator_note,
      'target_auth_user_id', v_user_id,
      'target_email', v_clean_email,
      'role', 'SUPER_ADMIN',
      'mfa_required_on_first_login', TRUE,
      'bootstrap_sealed', TRUE
    )
  );

  RETURN pg_catalog.jsonb_build_object(
    'ok', TRUE,
    'bootstrap_sealed', TRUE,
    'auth_user_id', v_user_id,
    'email', v_clean_email,
    'role', 'SUPER_ADMIN',
    'is_active', TRUE,
    'bootstrapped_by_db_user', session_user::text
  );
END;
$$;

REVOKE ALL ON FUNCTION public.bootstrap_initial_super_admin(TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'service_role') THEN
    EXECUTE 'REVOKE ALL ON FUNCTION public.bootstrap_initial_super_admin(TEXT, TEXT, TEXT) FROM service_role';
  END IF;
END;
$$;

CREATE OR REPLACE FUNCTION public.manage_platform_admin(
  p_action TEXT,
  p_target_auth_uid UUID,
  p_role TEXT DEFAULT 'ADMIN',
  p_is_active BOOLEAN DEFAULT TRUE,
  p_display_name TEXT DEFAULT '',
  p_email TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_clean_role TEXT := pg_catalog.upper(pg_catalog.btrim(COALESCE(p_role, '')));
  v_now BIGINT := (EXTRACT(EPOCH FROM pg_catalog.now()) * 1000)::bigint;
BEGIN
  PERFORM public.authorize_sensitive_api_action('platform_admin_manage_admins', NULL, NULL);

  IF v_clean_role NOT IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT') THEN
    RAISE EXCEPTION 'Invalid platform admin role' USING ERRCODE = '22023';
  END IF;

  IF pg_catalog.upper(pg_catalog.btrim(COALESCE(p_action, ''))) = 'UPSERT' THEN
    PERFORM pg_catalog.set_config('app.trusted_platform_admin_mutation', 'on', TRUE);

    INSERT INTO public.platform_admins (auth_user_id, role, display_name, email, is_active, updated_at)
    VALUES (
      p_target_auth_uid, v_clean_role, COALESCE(p_display_name, ''), pg_catalog.lower(pg_catalog.btrim(COALESCE(p_email, ''))),
      COALESCE(p_is_active, TRUE), v_now
    )
    ON CONFLICT (auth_user_id) DO UPDATE SET
      role = EXCLUDED.role,
      is_active = EXCLUDED.is_active,
      display_name = CASE WHEN EXCLUDED.display_name <> '' THEN EXCLUDED.display_name ELSE public.platform_admins.display_name END,
      updated_at = v_now;
    RETURN pg_catalog.jsonb_build_object('ok', TRUE, 'role', v_clean_role);
  END IF;

  RAISE EXCEPTION 'Unsupported action: %', p_action USING ERRCODE = '22023';
END;
$$;

REVOKE ALL ON FUNCTION public.manage_platform_admin(TEXT, UUID, TEXT, BOOLEAN, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.manage_platform_admin(TEXT, UUID, TEXT, BOOLEAN, TEXT, TEXT) TO authenticated;

-- ============================================================================
-- 5. SUPABASE AUTH REDIRECT URLs & ONE-TIME BOOTSTRAP CHECKLIST
--    Step A: In Supabase Dashboard -> Authentication -> URL Configuration -> Redirect URLs,
--            add ALL 3 distinct deep links:
--              1) com.mypay.pos://auth/callback
--              2) com.mypay.pos://auth/merchant-reset
--              3) com.mypay.pos://auth/super-admin-reset
--
--    Step B: Ensure `hpgajjar194@gmail.com` is NOT in `public.platform_admins`
--            (Merchant account ONLY):
--              DELETE FROM public.platform_admins WHERE lower(email) = 'hpgajjar194@gmail.com';
--
--    Step C: Ensure `prakashgajjar194@gmail.com` is created & confirmed in
--            Supabase Dashboard -> Authentication -> Users (Auto Confirm = ON)
--            and has NO Merchant workspace, then run ONCE in SQL Editor:
--
--              SELECT public.bootstrap_initial_super_admin(
--                'prakashgajjar194@gmail.com',
--                'Primary Super Admin',
--                'Dedicated Super Admin bootstrap'
--              );
--
--    Step D: Verify isolation:
--              SELECT email, role, is_active FROM public.platform_admins;
--              -- Expected: ONLY prakashgajjar194@gmail.com as SUPER_ADMIN;
--              --           ZERO rows for hpgajjar194@gmail.com!
-- ============================================================================
