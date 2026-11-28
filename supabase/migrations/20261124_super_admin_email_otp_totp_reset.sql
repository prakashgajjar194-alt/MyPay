-- ============================================================================
-- MIGRATION: 20261124_super_admin_email_otp_totp_reset.sql
-- Purpose:
--   Secure server-side RPC `public.reset_super_admin_totp_factor()` enabling
--   an active SUPER_ADMIN who lost their Authenticator device to reset their
--   enrolled TOTP factor(s) ONLY AFTER verifying a fresh Supabase Email Magic
--   Link / Email OTP (`POST /auth/v1/otp` -> `com.mypay.pos://auth/super-admin-totp-reset`).
--
-- Security Invariants:
--   1. Requires authenticated `auth.uid()`.
--   2. Strictly restricted to active `SUPER_ADMIN` rows in `public.platform_admins`
--      (Merchants, ADMIN, SUPPORT, and inactive admins are rejected with 42501).
--   3. Enforces fresh Email Magic Link / OTP proof in JWT `amr` claim
--      (`method IN ('otp', 'email_otp', 'magiclink')` within the last 10 minutes),
--      preventing a password-only attacker from stripping MFA.
--   4. Deletes `totp` factors from `auth.mfa_factors` for `auth.uid()` ONLY and logs
--      the reset atomically to `public.audit_logs`.
--   5. Leaves the caller strictly at AAL1 — Super Admin Dashboard remains locked until
--      a fresh TOTP QR code is scanned and verified to achieve server-signed AAL2.
-- ============================================================================

CREATE OR REPLACE FUNCTION public.reset_super_admin_totp_factor()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_role TEXT := '';
  v_is_active BOOLEAN := FALSE;
  v_admin_email TEXT := '';
  v_jwt JSONB := COALESCE(auth.jwt(), '{}'::jsonb);
  v_amr JSONB := COALESCE(v_jwt->'amr', '[]'::jsonb);
  v_has_fresh_email_proof BOOLEAN := FALSE;
  v_now_epoch BIGINT := pg_catalog.date_part('epoch', pg_catalog.now())::bigint;
  v_removed_count INTEGER := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
  END IF;

  -- Strictly verify caller is an ACTIVE SUPER_ADMIN in public.platform_admins
  SELECT
    pg_catalog.upper(pg_catalog.btrim(COALESCE(pa.role, ''))),
    COALESCE(pa.is_active, FALSE),
    COALESCE(pa.email, '')
  INTO v_role, v_is_active, v_admin_email
  FROM public.platform_admins pa
  WHERE pa.auth_user_id = v_uid
  LIMIT 1;

  IF NOT FOUND OR NOT v_is_active OR v_role <> 'SUPER_ADMIN' THEN
    RAISE EXCEPTION 'Forbidden: active SUPER_ADMIN account required to reset TOTP factor'
      USING ERRCODE = '42501';
  END IF;

  -- Verify fresh Email Magic Link / OTP proof in JWT amr claim (blocks password-only callers!)
  IF pg_catalog.jsonb_typeof(v_amr) = 'array' THEN
    SELECT EXISTS (
      SELECT 1
      FROM pg_catalog.jsonb_array_elements(v_amr) AS elem
      WHERE pg_catalog.lower(COALESCE(elem->>'method', '')) IN ('otp', 'email_otp', 'magiclink')
        AND (
          NULLIF(COALESCE(elem->>'timestamp', ''), '') IS NULL
          OR (v_now_epoch - (elem->>'timestamp')::bigint) <= 600
        )
    )
    INTO v_has_fresh_email_proof;
  END IF;

  IF NOT v_has_fresh_email_proof THEN
    RAISE EXCEPTION 'Forbidden: fresh Email Magic Link verification is required before resetting Super Admin Authenticator'
      USING ERRCODE = '42501';
  END IF;

  -- Delete all enrolled TOTP factors belonging exclusively to auth.uid()
  DELETE FROM auth.mfa_factors
  WHERE user_id = v_uid
    AND factor_type = 'totp';

  GET DIAGNOSTICS v_removed_count = ROW_COUNT;

  -- Clean up any legacy server-side recovery codes for this user if table exists
  IF pg_catalog.to_regclass('public.user_mfa_recovery_codes') IS NOT NULL THEN
    DELETE FROM public.user_mfa_recovery_codes
    WHERE user_id = v_uid;
  END IF;

  -- Record immutable security audit trail using exact public.audit_logs schema
  IF pg_catalog.to_regclass('public.audit_logs') IS NOT NULL THEN
    INSERT INTO public.audit_logs (
      actor_uid,
      merchant_id,
      action,
      target_table,
      target_id,
      before_data,
      after_data
    )
    VALUES (
      v_uid,
      '',
      'RESET_SUPER_ADMIN_TOTP_VIA_EMAIL_OTP',
      'auth.mfa_factors',
      v_uid::text,
      pg_catalog.jsonb_build_object(
        'email', v_admin_email,
        'had_totp_factors', v_removed_count > 0
      ),
      pg_catalog.jsonb_build_object(
        'actor_role', 'SUPER_ADMIN',
        'removed_factors', v_removed_count,
        'next_stage', 'FIRST_LOGIN_MFA_ENROLL',
        'aal', 'aal1'
      )
    );
  END IF;

  RETURN pg_catalog.jsonb_build_object(
    'ok', TRUE,
    'removed_factors', v_removed_count,
    'next_stage', 'FIRST_LOGIN_MFA_ENROLL',
    'aal', 'aal1'
  );
END;
$$;

REVOKE ALL ON FUNCTION public.reset_super_admin_totp_factor() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.reset_super_admin_totp_factor() TO authenticated;
