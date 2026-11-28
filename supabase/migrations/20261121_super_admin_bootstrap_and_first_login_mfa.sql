-- ============================================================================
-- Migration: 20261121_super_admin_bootstrap_and_first_login_mfa.sql (Hardened v2)
-- Purpose:
--   Module 1: Immutable One-Time, Postgres-Only Initial Super Admin Bootstrap
--             * Dedicated immutable singleton `public.platform_bootstrap_state`
--               with BEFORE UPDATE/DELETE trigger + FORCE RLS + REVOKE ALL.
--             * Checks BOTH `public.platform_bootstrap_state` AND ALL rows in
--               `public.platform_admins` WHERE role = 'SUPER_ADMIN'
--               (active OR inactive — deactivating a SUPER_ADMIN can NEVER
--               re-open initial bootstrap!).
--             * Strictly locked to Supabase SQL Editor (`postgres` / superuser)
--               ONLY: revoked from PUBLIC, anon, authenticated, AND service_role;
--               also blocks any HTTP/JWT request (`auth.uid()`, JWT role/claims).
--               NEVER embed a Service Role Key in the Android app.
--             * Mandatory atomic audit logging to `public.audit_logs` with ZERO
--               exception swallowing (any audit failure rolls back the entire
--               bootstrap transaction) and true DB operator identity recorded
--               (never impersonating the bootstrapped user as `actor_uid`).
--   Module 7 & 8: Authoritative Server-Side Super Admin Auth & First-Login MFA
--             Status RPC (`public.get_super_admin_auth_status()`)
--             * Strict role separation:
--                 - `can_access_super_admin_portal` / `can_access_dashboard`:
--                   STRICTLY active `SUPER_ADMIN` + verified TOTP + live AAL2 JWT.
--                   (`ADMIN`, `SUPPORT`, and non-admins ALWAYS receive FALSE!)
--                 - `can_access_limited_admin_console`:
--                   Separate explicit boolean for active `SUPER_ADMIN` or `ADMIN`
--                   with verified TOTP + live AAL2 JWT (for limited admin tools
--                   outside the Super Admin Security Portal).
--   Hardening:
--             * ALL SECURITY DEFINER & trigger functions use `SET search_path = ''`
--               with 100% schema-qualified object & function references.
--
-- Prerequisites:
--   - Existing `public.platform_admins` and `public.audit_logs` tables
--   - Migration `20261120_totp_recovery_and_aal2_security.sql` (Hardened v3)
-- ============================================================================

-- ============================================================================
-- 1. IMMUTABLE ONE-TIME BOOTSTRAP STATE SINGLETON TABLE
--    Once the single row (`id = TRUE`) is inserted, it can NEVER be updated,
--    deleted, or inserted again.
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.platform_bootstrap_state (
  id BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (id = TRUE),
  bootstrapped_auth_user_id UUID NOT NULL,
  bootstrapped_email TEXT NOT NULL,
  bootstrapped_by_db_user TEXT NOT NULL,
  operator_note TEXT NOT NULL DEFAULT '',
  bootstrapped_at BIGINT NOT NULL
);

ALTER TABLE public.platform_bootstrap_state ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_bootstrap_state FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS platform_bootstrap_state_deny_all ON public.platform_bootstrap_state;
CREATE POLICY platform_bootstrap_state_deny_all
  ON public.platform_bootstrap_state
  FOR ALL
  USING (FALSE)
  WITH CHECK (FALSE);

REVOKE ALL ON TABLE public.platform_bootstrap_state FROM PUBLIC, anon, authenticated;
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'service_role') THEN
    EXECUTE 'REVOKE ALL ON TABLE public.platform_bootstrap_state FROM service_role';
  END IF;
END;
$$;

CREATE OR REPLACE FUNCTION public.prevent_bootstrap_state_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
  RAISE EXCEPTION 'Forbidden: public.platform_bootstrap_state is permanently immutable once initial bootstrap completes'
    USING ERRCODE = '42501';
END;
$$;

REVOKE ALL ON FUNCTION public.prevent_bootstrap_state_mutation() FROM PUBLIC, anon, authenticated;
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'service_role') THEN
    EXECUTE 'REVOKE ALL ON FUNCTION public.prevent_bootstrap_state_mutation() FROM service_role';
  END IF;
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_bootstrap_state_mutation ON public.platform_bootstrap_state;
CREATE TRIGGER trg_prevent_bootstrap_state_mutation
  BEFORE UPDATE OR DELETE ON public.platform_bootstrap_state
  FOR EACH ROW
  EXECUTE FUNCTION public.prevent_bootstrap_state_mutation();

-- ============================================================================
-- 2. POSTGRES-ONLY, STRICT ONE-TIME INITIAL SUPER ADMIN BOOTSTRAP FUNCTION
--    Can ONLY be executed directly in Supabase SQL Editor (`postgres`).
--    Blocked for: PUBLIC, anon, authenticated, AND service_role / PostgREST JWT.
--    NEVER store or use a Service Role Key inside the Android app.
-- ============================================================================
-- Remove any prior 2-argument signature so no unhardened overload remains
DROP FUNCTION IF EXISTS public.bootstrap_initial_super_admin(TEXT, TEXT);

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
  -- Guard 1: Block ANY HTTP / PostgREST / JWT caller (including anon, authenticated, and service_role JWTs)
  IF auth.uid() IS NOT NULL
     OR COALESCE(pg_catalog.current_setting('request.jwt.claim.role', TRUE), '') <> ''
     OR COALESCE(pg_catalog.current_setting('request.jwt.claims', TRUE), '') <> '' THEN
    RAISE EXCEPTION 'Forbidden: Initial Super Admin bootstrap cannot be invoked via HTTP/JWT (anon, authenticated, or service_role). Run directly in Supabase SQL Editor as postgres only.'
      USING ERRCODE = '42501';
  END IF;

  -- Guard 2: Restrict strictly to Supabase SQL Editor (`postgres` / `supabase_admin` / DB superuser)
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

  -- Guard 3: Validate real email format
  IF v_clean_email = ''
     OR v_clean_email NOT LIKE '%@%.%'
     OR v_clean_email LIKE '%replace%'
     OR v_clean_email LIKE '%example.com'
     OR v_clean_email LIKE '%yourdomain.com' THEN
    RAISE EXCEPTION 'Validation error: Provide a real confirmed admin email address'
      USING ERRCODE = '22023';
  END IF;

  -- Guard 4: Require `public.audit_logs` to exist before mutating anything (atomic mandatory audit)
  IF pg_catalog.to_regclass('public.audit_logs') IS NULL THEN
    RAISE EXCEPTION 'Bootstrap error: public.audit_logs table is required for mandatory atomic audit logging'
      USING ERRCODE = '42P01';
  END IF;

  -- Serialize concurrent bootstrap attempts across transactions
  PERFORM pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext('bootstrap_initial_super_admin'));

  -- Guard 5a: Immutable singleton check — bootstrap may succeed STRICTLY ONCE EVER
  SELECT EXISTS (
    SELECT 1
    FROM public.platform_bootstrap_state
    WHERE id = TRUE
  ) INTO v_bootstrap_already_sealed;

  IF v_bootstrap_already_sealed THEN
    RAISE EXCEPTION 'Forbidden: Initial Super Admin bootstrap has already been permanently sealed in public.platform_bootstrap_state. Use manage_platform_admin with SUPER_ADMIN + AAL2 instead.'
      USING ERRCODE = '42501';
  END IF;

  -- Guard 5b: Check ALL SUPER_ADMIN records in platform_admins (ACTIVE OR INACTIVE!)
  -- Deactivating a SUPER_ADMIN (is_active = FALSE) MUST NEVER allow re-bootstrapping!
  SELECT EXISTS (
    SELECT 1
    FROM public.platform_admins
    WHERE pg_catalog.upper(pg_catalog.btrim(COALESCE(role, ''))) = 'SUPER_ADMIN'
  ) INTO v_any_super_admin_exists;

  IF v_any_super_admin_exists THEN
    RAISE EXCEPTION 'Forbidden: A SUPER_ADMIN record already exists in public.platform_admins (active or inactive). One-time bootstrap is permanently disabled.'
      USING ERRCODE = '42501';
  END IF;

  -- Lookup the Supabase Auth user (must already exist & be email-confirmed)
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

  -- Permanently seal one-time bootstrap state first (primary key `id = TRUE` enforces singleton)
  INSERT INTO public.platform_bootstrap_state (
    id,
    bootstrapped_auth_user_id,
    bootstrapped_email,
    bootstrapped_by_db_user,
    operator_note,
    bootstrapped_at
  ) VALUES (
    TRUE,
    v_user_id,
    v_clean_email,
    session_user::text,
    v_operator_note,
    v_now
  );

  -- Promote user to SUPER_ADMIN
  INSERT INTO public.platform_admins (
    auth_user_id,
    role,
    display_name,
    email,
    is_active,
    updated_at
  ) VALUES (
    v_user_id,
    'SUPER_ADMIN',
    v_display_name,
    v_clean_email,
    TRUE,
    v_now
  )
  ON CONFLICT (auth_user_id) DO UPDATE SET
    role = 'SUPER_ADMIN',
    display_name = EXCLUDED.display_name,
    email = EXCLUDED.email,
    is_active = TRUE,
    updated_at = v_now;

  -- Mandatory atomic audit log insert (ZERO exception swallowing! Any failure rolls back entire transaction)
  -- Record true DB operator identity; NEVER impersonate the bootstrapped target user (`v_user_id`) in `actor_uid`.
  SELECT a.attnotnull
  INTO v_actor_uid_not_null
  FROM pg_catalog.pg_attribute a
  WHERE a.attrelid = pg_catalog.to_regclass('public.audit_logs')
    AND a.attname = 'actor_uid'
    AND a.attnum > 0
    AND NOT a.attisdropped;

  IF COALESCE(v_actor_uid_not_null, FALSE) THEN
    -- Explicit nil system UUID only when audit_logs.actor_uid has a NOT NULL constraint; never v_user_id
    v_audit_actor_uid := '00000000-0000-0000-0000-000000000000'::uuid;
  ELSE
    v_audit_actor_uid := NULL;
  END IF;

  INSERT INTO public.audit_logs (
    actor_uid,
    merchant_id,
    action,
    target_table,
    target_id,
    before_data,
    after_data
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
    'bootstrapped_by_db_user', session_user::text,
    'next_step', 'Login with Email + Password in Super Admin Portal, scan TOTP QR in Google/Microsoft Authenticator, verify 6-digit OTP to obtain AAL2, and save Recovery Codes.'
  );
END;
$$;

-- Strictly revoke EXECUTE from PUBLIC, anon, authenticated, AND service_role!
-- Only Supabase SQL Editor (`postgres`) can execute this bootstrap function.
REVOKE ALL ON FUNCTION public.bootstrap_initial_super_admin(TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'service_role') THEN
    EXECUTE 'REVOKE ALL ON FUNCTION public.bootstrap_initial_super_admin(TEXT, TEXT, TEXT) FROM service_role';
  END IF;
END;
$$;

-- ============================================================================
-- 3. AUTHORITATIVE SUPER ADMIN AUTH & FIRST-LOGIN MFA STATUS RPC
--    Strictly enforces role separation:
--      * `can_access_super_admin_portal` / `can_access_dashboard`:
--          TRUE ONLY for active `SUPER_ADMIN` + verified TOTP + live AAL2 JWT.
--          (`ADMIN`, `SUPPORT`, and non-admins ALWAYS receive FALSE!)
--      * `can_access_limited_admin_console`:
--          Separate explicit boolean for active `SUPER_ADMIN` or `ADMIN`
--          with verified TOTP + live AAL2 JWT.
-- ============================================================================
CREATE OR REPLACE FUNCTION public.get_super_admin_auth_status()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_email TEXT := COALESCE(auth.jwt() ->> 'email', '');
  v_aal TEXT := pg_catalog.lower(COALESCE(auth.jwt() ->> 'aal', 'aal1'));
  v_is_aal2 BOOLEAN := (v_aal = 'aal2');
  v_role TEXT := 'NONE';
  v_is_active BOOLEAN := FALSE;
  v_is_platform_admin BOOLEAN := FALSE;
  v_is_super_admin BOOLEAN := FALSE;
  v_is_limited_admin BOOLEAN := FALSE;
  v_has_verified_totp BOOLEAN := FALSE;
  v_remaining_recovery INTEGER := 0;
  v_can_access_super_admin_portal BOOLEAN := FALSE;
  v_can_access_limited_admin_console BOOLEAN := FALSE;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  SELECT pg_catalog.upper(pg_catalog.btrim(COALESCE(role, 'NONE'))), COALESCE(is_active, FALSE)
  INTO v_role, v_is_active
  FROM public.platform_admins
  WHERE auth_user_id = v_uid
  LIMIT 1;

  v_is_platform_admin := COALESCE(v_is_active, FALSE) AND v_role IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT');
  v_is_super_admin := COALESCE(v_is_active, FALSE) AND v_role = 'SUPER_ADMIN';
  v_is_limited_admin := COALESCE(v_is_active, FALSE) AND v_role IN ('SUPER_ADMIN', 'ADMIN');

  SELECT EXISTS (
    SELECT 1
    FROM auth.mfa_factors
    WHERE user_id = v_uid
      AND factor_type = 'totp'
      AND status = 'verified'
  ) INTO v_has_verified_totp;

  IF pg_catalog.to_regclass('public.user_mfa_recovery_codes') IS NOT NULL THEN
    SELECT pg_catalog.count(*)::integer INTO v_remaining_recovery
    FROM public.user_mfa_recovery_codes
    WHERE auth_user_id = v_uid
      AND used_at IS NULL;
  END IF;

  -- Ironclad Rule 1: Super Admin Security Portal is STRICTLY SUPER_ADMIN ONLY + verified TOTP + AAL2 JWT
  v_can_access_super_admin_portal := v_is_super_admin AND COALESCE(v_has_verified_totp, FALSE) AND v_is_aal2;

  -- Ironclad Rule 2: Limited Admin Console (separate from Super Admin Portal) requires active SUPER_ADMIN/ADMIN + verified TOTP + AAL2 JWT
  v_can_access_limited_admin_console := v_is_limited_admin AND COALESCE(v_has_verified_totp, FALSE) AND v_is_aal2;

  RETURN pg_catalog.jsonb_build_object(
    'ok', TRUE,
    'auth_user_id', v_uid,
    'email', v_email,
    'is_platform_admin', v_is_platform_admin,
    'role', COALESCE(v_role, 'NONE'),
    'is_super_admin', v_is_super_admin,
    'aal', v_aal,
    'is_aal2', v_is_aal2,
    'has_verified_totp', COALESCE(v_has_verified_totp, FALSE),
    'needs_mfa_enrollment', (v_is_super_admin AND NOT COALESCE(v_has_verified_totp, FALSE)),
    'needs_aal2_verify', (v_is_super_admin AND COALESCE(v_has_verified_totp, FALSE) AND NOT v_is_aal2),
    'can_access_super_admin_portal', v_can_access_super_admin_portal,
    'can_access_dashboard', v_can_access_super_admin_portal,
    'can_access_limited_admin_console', v_can_access_limited_admin_console,
    'remaining_recovery_codes', COALESCE(v_remaining_recovery, 0)
  );
END;
$$;

REVOKE ALL ON FUNCTION public.get_super_admin_auth_status() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_super_admin_auth_status() TO authenticated;

-- ============================================================================
-- 4. ONE-TIME BOOTSTRAP COMMAND (RUN MANUALLY IN SUPABASE SQL EDITOR AS `postgres`)
--    Step 1: Create your Super Admin email+password user in:
--            Supabase Dashboard -> Authentication -> Users -> Add user (Auto Confirm User = ON)
--    Step 2: Uncomment the line below, replace with your real Super Admin email, and run ONCE:
--
--    SELECT public.bootstrap_initial_super_admin(
--      'admin@your-real-domain.com',
--      'Primary Super Admin',
--      'Initial production bootstrap by founder'
--    );
--
--    Step 3: Open the Android App -> "Super Admin Portal" -> Login with Email + Password
--            -> Scan QR Code in Google/Microsoft Authenticator -> Enter 6-digit OTP
--            -> Save / Download 8 Recovery Codes -> Super Admin Dashboard unlocks at AAL2!
--
-- ============================================================================
-- 5. LIVE SUPABASE PRODUCTION SECURITY VERIFICATION QUERIES (OPTIONAL CHECKLIST)
--    Run these read-only checks in Supabase SQL Editor after migration + bootstrap:
--
--    -- (A) Confirm `bootstrap_initial_super_admin` is NOT executable by anon/authenticated/service_role:
--    SELECT rolname, has_function_privilege(rolname, 'public.bootstrap_initial_super_admin(text,text,text)', 'EXECUTE')
--    FROM pg_roles WHERE rolname IN ('anon', 'authenticated', 'service_role');
--    -- Expected: FALSE for all 3 roles!
--
--    -- (B) Confirm `platform_bootstrap_state` is sealed and has RLS + FORCE RLS enabled:
--    SELECT relname, relrowsecurity, relforcerowsecurity FROM pg_class WHERE relname = 'platform_bootstrap_state';
--    SELECT * FROM public.platform_bootstrap_state;
--
--    -- (C) Confirm `audit_logs` recorded `INITIAL_SUPER_ADMIN_BOOTSTRAPPED` with true operator identity:
--    SELECT actor_uid, action, target_id, after_data, created_at
--    FROM public.audit_logs WHERE action = 'INITIAL_SUPER_ADMIN_BOOTSTRAPPED' ORDER BY created_at DESC LIMIT 1;
--
--    -- (D) Confirm `search_path` is strictly `""` on all 3 hardened functions:
--    SELECT proname, proconfig FROM pg_proc
--    WHERE pronamespace = 'public'::regnamespace
--      AND proname IN ('bootstrap_initial_super_admin', 'get_super_admin_auth_status', 'prevent_bootstrap_state_mutation');
-- ============================================================================
