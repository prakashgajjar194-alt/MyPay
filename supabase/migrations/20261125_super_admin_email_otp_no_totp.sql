-- ============================================================================
-- Migration: 20261125_super_admin_email_otp_no_totp.sql
-- Purpose:
--   Align Supabase backend RPCs with the simplified 2-Step Super Admin Login:
--     Step 1: Email + Password (signInWithPassword) + active SUPER_ADMIN check
--     Step 2: 6-Digit Email OTP (POST /auth/v1/otp -> POST /auth/v1/verify)
--
--   What this migration updates:
--     1. Adds internal helper `public.has_email_otp_amr()` verifying that the
--        caller's live Supabase JWT contains an Email OTP authentication
--        method (`amr` method = 'otp' or 'email_otp').
--     2. Updates `public.get_super_admin_auth_status()` to remove TOTP / QR /
--        AAL2 requirements for Super Admin Dashboard unlock while preserving
--        strict active `SUPER_ADMIN` isolation (Merchants, ADMIN, SUPPORT blocked).
--     3. Updates `public.authorize_sensitive_api_action(...)` so active
--        SUPER_ADMIN / ADMIN actions accept Email-OTP-verified sessions
--        (or AAL2) instead of blocking on TOTP AAL2, while keeping password-only
--        sessions without Email OTP and Merchant / SUPPORT accounts blocked.
--     4. Safely clears any legacy TOTP factors in `auth.mfa_factors` (and old
--        recovery codes) belonging ONLY to `SUPER_ADMIN` accounts so Supabase
--        Auth never rejects Super Admin password resets with "AAL2 required".
--
--   Hardening:
--     * All SECURITY DEFINER functions use `SET search_path = ''` with
--       100% schema-qualified references.
--     * Preserves all Merchant Owner protections & RLS isolation untouched.
-- ============================================================================

-- ============================================================================
-- 1. INTERNAL HELPER: Verify Email OTP (`amr` contains 'otp' / 'email_otp')
-- ============================================================================
CREATE OR REPLACE FUNCTION public.has_email_otp_amr()
RETURNS BOOLEAN
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_amr JSONB := COALESCE(auth.jwt() -> 'amr', '[]'::jsonb);
  v_elem JSONB;
  v_method TEXT;
BEGIN
  IF pg_catalog.jsonb_typeof(v_amr) <> 'array' THEN
    RETURN FALSE;
  END IF;

  FOR v_elem IN SELECT * FROM pg_catalog.jsonb_array_elements(v_amr)
  LOOP
    v_method := pg_catalog.lower(pg_catalog.btrim(COALESCE(v_elem ->> 'method', '')));
    IF v_method IN ('otp', 'email_otp') THEN
      RETURN TRUE;
    END IF;
  END LOOP;

  RETURN FALSE;
END;
$$;

REVOKE ALL ON FUNCTION public.has_email_otp_amr() FROM PUBLIC, anon, authenticated;

-- ============================================================================
-- 1B. UPDATE `public.is_aal2()` FOR SUPER ADMIN RLS POLICIES
--     Unlocks RLS policies on merchants, subscription_plans, referral_schemes,
--     shop_categories, audit_logs, and platform_admins for active platform
--     admins verified via 6-digit Email OTP (`amr` = 'otp'/'email_otp'), while
--     still strictly blocking password-only sessions and preserving AAL2 checks
--     for non-admin Merchant accounts.
-- ============================================================================
CREATE OR REPLACE FUNCTION public.is_aal2()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
  SELECT
    COALESCE(pg_catalog.lower(COALESCE(auth.jwt() ->> 'aal', 'aal1')) = 'aal2', FALSE)
    OR (public.is_platform_admin() AND public.has_email_otp_amr());
$$;

REVOKE ALL ON FUNCTION public.is_aal2() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.is_aal2() TO authenticated;

-- ============================================================================
-- 2. UPDATE `public.get_super_admin_auth_status()` (NO TOTP / NO AAL2 LOCK)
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
  v_is_email_otp_verified BOOLEAN := FALSE;
  v_role TEXT := 'NONE';
  v_is_active BOOLEAN := FALSE;
  v_is_platform_admin BOOLEAN := FALSE;
  v_is_super_admin BOOLEAN := FALSE;
  v_is_limited_admin BOOLEAN := FALSE;
  v_can_access_super_admin_portal BOOLEAN := FALSE;
  v_can_access_limited_admin_console BOOLEAN := FALSE;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  SELECT
    pg_catalog.upper(pg_catalog.btrim(COALESCE(role, 'NONE'))),
    COALESCE(is_active, FALSE)
  INTO v_role, v_is_active
  FROM public.platform_admins
  WHERE auth_user_id = v_uid
  LIMIT 1;

  v_is_platform_admin := COALESCE(v_is_active, FALSE) AND v_role IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT');
  v_is_super_admin := COALESCE(v_is_active, FALSE) AND v_role = 'SUPER_ADMIN';
  v_is_limited_admin := COALESCE(v_is_active, FALSE) AND v_role IN ('SUPER_ADMIN', 'ADMIN');
  v_is_email_otp_verified := public.has_email_otp_amr() OR v_is_aal2;

  -- Active SUPER_ADMIN + Email OTP verified (no TOTP / QR / AAL2 lock)
  v_can_access_super_admin_portal := v_is_super_admin AND v_is_email_otp_verified;
  v_can_access_limited_admin_console := v_is_limited_admin AND v_is_email_otp_verified;

  RETURN pg_catalog.jsonb_build_object(
    'ok', TRUE,
    'auth_user_id', v_uid,
    'email', v_email,
    'is_platform_admin', v_is_platform_admin,
    'role', COALESCE(v_role, 'NONE'),
    'is_super_admin', v_is_super_admin,
    'aal', v_aal,
    'is_aal2', v_is_aal2,
    'is_email_otp_verified', v_is_email_otp_verified,
    'has_verified_totp', FALSE,
    'needs_mfa_enrollment', FALSE,
    'needs_aal2_verify', FALSE,
    'needs_email_otp_verify', (v_is_super_admin AND NOT v_is_email_otp_verified),
    'can_access_super_admin_portal', v_can_access_super_admin_portal,
    'can_access_dashboard', v_can_access_super_admin_portal,
    'can_access_limited_admin_console', v_can_access_limited_admin_console,
    'remaining_recovery_codes', 0
  );
END;
$$;

REVOKE ALL ON FUNCTION public.get_super_admin_auth_status() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_super_admin_auth_status() TO authenticated;

-- ============================================================================
-- 3. UPDATE `public.authorize_sensitive_api_action(...)`
--    Allows Email-OTP-verified SUPER_ADMIN / ADMIN sessions without AAL2 lock,
--    while keeping password-only sessions and unauthorized roles blocked.
-- ============================================================================
CREATE OR REPLACE FUNCTION public.authorize_sensitive_api_action(
  p_action TEXT,
  p_merchant_id TEXT DEFAULT NULL,
  p_factor_id TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_action TEXT := pg_catalog.lower(pg_catalog.btrim(COALESCE(p_action, '')));
  v_merchant_id TEXT := pg_catalog.btrim(COALESCE(p_merchant_id, ''));
  v_factor_id TEXT := pg_catalog.btrim(COALESCE(p_factor_id, ''));
  v_is_aal2 BOOLEAN := public.is_aal2_session();
  v_is_admin_verified BOOLEAN := public.has_email_otp_amr() OR v_is_aal2;
  v_has_mfa BOOLEAN := public.has_active_cloud_mfa();
  v_admin_role TEXT := pg_catalog.upper(pg_catalog.btrim(COALESCE(public.platform_admin_role(), 'NONE')));
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  -- 1. SUPER_ADMIN EXCLUSIVE ALLOWLIST (SUPER_ADMIN + Email OTP verified)
  IF v_action IN (
    'platform_admin_delete_merchant',
    'platform_admin_update_sbi',
    'platform_admin_manage_admins',
    'platform_admin_reset_store'
  ) THEN
    IF NOT public.is_platform_admin() OR v_admin_role <> 'SUPER_ADMIN' THEN
      RAISE EXCEPTION 'Forbidden: SUPER_ADMIN role strictly required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF NOT v_is_admin_verified THEN
      RAISE EXCEPTION 'Forbidden: Email OTP verification required for Super Admin action %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN pg_catalog.jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', CASE WHEN v_is_aal2 THEN 'aal2' ELSE 'aal1' END,
      'email_otp_verified', TRUE,
      'role', v_admin_role,
      'action', v_action
    );
  END IF;

  -- 2. PLATFORM ADMIN MUTATION ALLOWLIST (SUPER_ADMIN or ADMIN + Email OTP verified; SUPPORT denied)
  IF v_action IN (
    'platform_admin_generate_key',
    'platform_admin_activate_pro',
    'platform_admin_extend_merchant',
    'platform_admin_toggle_status',
    'platform_admin_manage_plan',
    'platform_admin_manage_referral'
  ) THEN
    IF NOT public.is_platform_admin() OR v_admin_role NOT IN ('SUPER_ADMIN', 'ADMIN') THEN
      RAISE EXCEPTION 'Forbidden: SUPER_ADMIN or ADMIN role required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF NOT v_is_admin_verified THEN
      RAISE EXCEPTION 'Forbidden: Email OTP verification required for Platform Admin action %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN pg_catalog.jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', CASE WHEN v_is_aal2 THEN 'aal2' ELSE 'aal1' END,
      'email_otp_verified', TRUE,
      'role', v_admin_role,
      'action', v_action
    );
  END IF;

  -- 3. MFA MANAGEMENT ALLOWLIST (Preserved for optional Merchant TOTP MFA)
  IF v_action IN ('mfa_recovery_reset', 'mfa_unenroll') THEN
    IF NOT v_is_aal2 THEN
      RAISE EXCEPTION 'Forbidden: MFA AAL2 verification required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF NOT public.owns_verified_totp_factor(v_factor_id) THEN
      RAISE EXCEPTION 'Forbidden: verified TOTP factor ownership required for %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN pg_catalog.jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', 'aal2',
      'factor_id', v_factor_id,
      'action', v_action
    );
  END IF;

  -- 4. MERCHANT OWNER SENSITIVE ACTIONS FULL ALLOWLIST (Preserved unchanged)
  IF v_action IN (
    'upi_change',
    'bank_change',
    'staff_invite',
    'staff_role_change',
    'staff_revoke',
    'staff_delete',
    'security_pin_change',
    'tax_config_change',
    'plan_change',
    'business_delete'
  ) THEN
    IF pg_catalog.char_length(v_merchant_id) = 0 OR NOT public.is_merchant_owner(v_merchant_id) THEN
      RAISE EXCEPTION 'Forbidden: merchant OWNER role strictly required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF v_has_mfa AND NOT v_is_aal2 THEN
      RAISE EXCEPTION 'Forbidden: MFA AAL2 verification required for sensitive merchant action %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN pg_catalog.jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', CASE WHEN v_is_aal2 THEN 'aal2' ELSE 'aal1' END,
      'mfa_enrolled', v_has_mfa,
      'merchant_id', v_merchant_id,
      'action', v_action
    );
  END IF;

  -- Default-Deny
  RAISE EXCEPTION 'Forbidden: action "%" is not in the server allowlist', v_action USING ERRCODE = '42501';
END;
$$;

REVOKE ALL ON FUNCTION public.authorize_sensitive_api_action(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.authorize_sensitive_api_action(TEXT, TEXT, TEXT) TO authenticated;

-- ============================================================================
-- 4. ONE-TIME CLEANUP: REMOVE LEGACY TOTP FACTORS FOR SUPER_ADMIN ACCOUNTS
--    Prevents Supabase Auth from rejecting Super Admin password resets with
--    "AAL2 session is required to update email or password when MFA is enabled".
-- ============================================================================
DO $$
BEGIN
  -- Delete any old TOTP factors belonging to SUPER_ADMIN accounts
  DELETE FROM auth.mfa_factors
  WHERE factor_type = 'totp'
    AND user_id IN (
      SELECT auth_user_id
      FROM public.platform_admins
      WHERE pg_catalog.upper(pg_catalog.btrim(COALESCE(role, ''))) = 'SUPER_ADMIN'
    );

  -- Clean up any legacy recovery codes for SUPER_ADMIN accounts if table exists
  IF pg_catalog.to_regclass('public.user_mfa_recovery_codes') IS NOT NULL THEN
    DELETE FROM public.user_mfa_recovery_codes
    WHERE auth_user_id IN (
      SELECT auth_user_id
      FROM public.platform_admins
      WHERE pg_catalog.upper(pg_catalog.btrim(COALESCE(role, ''))) = 'SUPER_ADMIN'
    );
  END IF;
END;
$$;
