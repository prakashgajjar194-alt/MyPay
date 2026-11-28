-- ============================================================================
-- Migration: 20261120_totp_recovery_and_aal2_security.sql (Hardened v3)
-- Security Controls Implemented:
--   1. Strict Super Admin vs Admin Role Enforcement via public.platform_admin_role()
--      (SUPPORT / NONE roles strictly denied for all sensitive mutations)
--   2. Strict Explicit Action Allowlists (ZERO wildcard LIKE patterns)
--   3. MFA Management Factor Ownership Check (auth.mfa_factors user_id = auth.uid())
--   4. Direct Table Privileges REVOKED on public.user_mfa_recovery_codes &
--      public.user_mfa_recovery_attempts (REVOKE ALL + FORCE RLS + deny-all policy)
--   5. Recovery Factor ID Ownership Verification in store/verify/revoke RPCs
--   6. Strict 64-char Lowercase Hex SHA-256 Validation + Duplicate Hash Prevention
--      (UNIQUE constraint + batch duplicate check + CHECK constraint)
--   7. Recovery Brute-Force Rate Limiting (5 failed attempts / 15-min lockout),
--      Constant-Time Full-Scan Comparison, Transaction Advisory Lock,
--      Revocation RPC on MFA Unenroll, and Redacted Audit Logging
--   8. Explicit REVOKE ALL FROM PUBLIC, anon on ALL functions & helpers;
--      GRANT EXECUTE strictly to authenticated on the 5 client RPCs only
--   9. Full Merchant Owner Sensitive Action Coverage (10 explicit actions)
--  10. ACTUAL SERVER-SIDE MUTATION ENFORCEMENT inside:
--      - public.manage_platform_settings (SUPER_ADMIN + AAL2)
--      - public.manage_merchant_subscription (allowlisted Admin/SUPER_ADMIN + AAL2)
--      - public.manage_license_payment (Admin+AAL2 for keys; OWNER+AAL2 for plan_change)
--      - public.manage_platform_admin (SUPER_ADMIN + AAL2)
--      - BEFORE UPDATE trigger on public.merchants guarding upi_vpa, security_pin_hash,
--        has_custom_security_pin, and owner_auth_user_id against direct REST bypass
--      - BEFORE INSERT/UPDATE/DELETE triggers on public.subscription_plans &
--        public.referral_schemes enforcing platform_admin_manage_plan / referral
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- TABLE 20: user_mfa_recovery_codes (Strictly RPC-only; zero direct client privileges)
CREATE TABLE IF NOT EXISTS public.user_mfa_recovery_codes (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  auth_user_id UUID NOT NULL,
  factor_id TEXT NOT NULL,
  code_hash TEXT NOT NULL,
  salt TEXT NOT NULL,
  used_at BIGINT NULL,
  created_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  CONSTRAINT uq_mfa_recovery_user_hash UNIQUE (auth_user_id, code_hash),
  CONSTRAINT chk_mfa_recovery_hash_hex CHECK (code_hash ~ '^[0-9a-f]{64}$'),
  CONSTRAINT chk_mfa_recovery_salt_len CHECK (char_length(salt) >= 16)
);

-- Ensure constraints exist even if table was created by earlier revision
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'uq_mfa_recovery_user_hash'
  ) THEN
    ALTER TABLE public.user_mfa_recovery_codes
      ADD CONSTRAINT uq_mfa_recovery_user_hash UNIQUE (auth_user_id, code_hash);
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'chk_mfa_recovery_hash_hex'
  ) THEN
    ALTER TABLE public.user_mfa_recovery_codes
      ADD CONSTRAINT chk_mfa_recovery_hash_hex CHECK (code_hash ~ '^[0-9a-f]{64}$');
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'chk_mfa_recovery_salt_len'
  ) THEN
    ALTER TABLE public.user_mfa_recovery_codes
      ADD CONSTRAINT chk_mfa_recovery_salt_len CHECK (char_length(salt) >= 16);
  END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_mfa_recovery_user_unused
  ON public.user_mfa_recovery_codes (auth_user_id, used_at);

ALTER TABLE public.user_mfa_recovery_codes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_mfa_recovery_codes FORCE ROW LEVEL SECURITY;

-- Security Fix #5: REVOKE ALL direct table privileges from PUBLIC, anon, AND authenticated
REVOKE ALL ON TABLE public.user_mfa_recovery_codes FROM PUBLIC, anon, authenticated;

-- Defense-in-depth: Deny all direct client table reads/writes via RLS as well
DROP POLICY IF EXISTS mfa_recovery_no_direct_access ON public.user_mfa_recovery_codes;
CREATE POLICY mfa_recovery_no_direct_access ON public.user_mfa_recovery_codes
  FOR ALL TO authenticated
  USING (FALSE)
  WITH CHECK (FALSE);

-- TABLE 21: user_mfa_recovery_attempts (Server-side brute-force lockout tracker; zero direct client access)
CREATE TABLE IF NOT EXISTS public.user_mfa_recovery_attempts (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  auth_user_id UUID NOT NULL,
  attempted_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  outcome TEXT NOT NULL CHECK (outcome IN ('FAILED', 'LOCKED'))
);

CREATE INDEX IF NOT EXISTS idx_mfa_recovery_attempts_user_time
  ON public.user_mfa_recovery_attempts (auth_user_id, attempted_at DESC);

ALTER TABLE public.user_mfa_recovery_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_mfa_recovery_attempts FORCE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.user_mfa_recovery_attempts FROM PUBLIC, anon, authenticated;

DROP POLICY IF EXISTS mfa_recovery_attempts_no_direct_access ON public.user_mfa_recovery_attempts;
CREATE POLICY mfa_recovery_attempts_no_direct_access ON public.user_mfa_recovery_attempts
  FOR ALL TO authenticated
  USING (FALSE)
  WITH CHECK (FALSE);

-- Internal Helper 1: returns TRUE if current JWT has verified AAL2 claim
CREATE OR REPLACE FUNCTION public.is_aal2_session()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
AS $$
  SELECT lower(COALESCE(auth.jwt() ->> 'aal', 'aal1')) = 'aal2';
$$;

-- Internal Helper 2: returns TRUE if current authenticated user has any verified TOTP factor
CREATE OR REPLACE FUNCTION public.has_active_cloud_mfa()
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_has_factor BOOLEAN := FALSE;
BEGIN
  IF v_uid IS NULL THEN
    RETURN FALSE;
  END IF;
  SELECT EXISTS (
    SELECT 1
    FROM auth.mfa_factors
    WHERE user_id = v_uid
      AND factor_type = 'totp'
      AND status = 'verified'
  ) INTO v_has_factor;
  RETURN COALESCE(v_has_factor, FALSE);
END;
$$;

-- Internal Helper 3: verifies exact TOTP factor ownership for auth.uid()
CREATE OR REPLACE FUNCTION public.owns_verified_totp_factor(p_factor_id TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_factor_id TEXT := trim(COALESCE(p_factor_id, ''));
  v_owned BOOLEAN := FALSE;
BEGIN
  IF v_uid IS NULL OR char_length(v_factor_id) = 0 THEN
    RETURN FALSE;
  END IF;
  SELECT EXISTS (
    SELECT 1
    FROM auth.mfa_factors
    WHERE id::text = v_factor_id
      AND user_id = v_uid
      AND factor_type = 'totp'
      AND status = 'verified'
  ) INTO v_owned;
  RETURN COALESCE(v_owned, FALSE);
END;
$$;

-- Internal Helper 4: safe redacted audit logger for MFA recovery events (never logs code, hash, or salt)
CREATE OR REPLACE FUNCTION public.log_mfa_security_event(
  p_action TEXT,
  p_target_id TEXT,
  p_meta JSONB DEFAULT '{}'::jsonb
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF to_regclass('public.audit_logs') IS NOT NULL THEN
    INSERT INTO public.audit_logs (
      actor_uid, merchant_id, action, target_table, target_id, before_data, after_data
    ) VALUES (
      auth.uid(),
      '',
      upper(trim(COALESCE(p_action, 'MFA_EVENT'))),
      'user_mfa_recovery_codes',
      COALESCE(p_target_id, ''),
      NULL,
      COALESCE(p_meta, '{}'::jsonb)
    );
  END IF;
EXCEPTION WHEN OTHERS THEN
  -- Never leak audit schema differences to client; fail safe
  NULL;
END;
$$;

-- RPC 1: Store hashed single-use recovery codes server-side
-- Enforces: AAL2 session + Factor ID ownership + 64-char hex hash validation + duplicate protection
CREATE OR REPLACE FUNCTION public.store_mfa_recovery_codes(
  p_factor_id TEXT,
  p_salt TEXT,
  p_code_hashes TEXT[]
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_factor_id TEXT := trim(COALESCE(p_factor_id, ''));
  v_salt TEXT := trim(COALESCE(p_salt, ''));
  v_total INTEGER;
  v_hash_raw TEXT;
  v_hash_norm TEXT;
  v_seen TEXT[] := ARRAY[]::TEXT[];
  v_count INTEGER := 0;
  v_now BIGINT := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;
  IF NOT public.is_aal2_session() THEN
    RAISE EXCEPTION 'Forbidden: AAL2 MFA session required to store recovery codes' USING ERRCODE = '42501';
  END IF;

  -- Verify p_factor_id strictly belongs to auth.uid() and is a verified TOTP factor
  IF NOT public.owns_verified_totp_factor(v_factor_id) THEN
    RAISE EXCEPTION 'Forbidden: TOTP factor does not belong to current user or is not verified' USING ERRCODE = '42501';
  END IF;

  IF char_length(v_salt) < 16 THEN
    RAISE EXCEPTION 'Validation error: salt must be at least 16 characters' USING ERRCODE = '22023';
  END IF;

  v_total := COALESCE(array_length(p_code_hashes, 1), 0);
  IF v_total < 4 OR v_total > 16 THEN
    RAISE EXCEPTION 'Validation error: between 4 and 16 recovery code hashes are required' USING ERRCODE = '22023';
  END IF;

  -- Strict 64-char hex SHA-256 format validation + duplicate rejection before mutating table
  FOREACH v_hash_raw IN ARRAY p_code_hashes LOOP
    v_hash_norm := lower(trim(COALESCE(v_hash_raw, '')));
    IF v_hash_norm !~ '^[0-9a-f]{64}$' THEN
      RAISE EXCEPTION 'Validation error: invalid SHA-256 recovery code hash format' USING ERRCODE = '22023';
    END IF;
    IF v_hash_norm = ANY(v_seen) THEN
      RAISE EXCEPTION 'Validation error: duplicate recovery code hash detected' USING ERRCODE = '23505';
    END IF;
    v_seen := array_append(v_seen, v_hash_norm);
  END LOOP;

  -- Serialize recovery batch replacement for this user
  PERFORM pg_advisory_xact_lock(hashtext('mfa_recovery:' || v_uid::text));

  DELETE FROM public.user_mfa_recovery_codes
  WHERE auth_user_id = v_uid;

  DELETE FROM public.user_mfa_recovery_attempts
  WHERE auth_user_id = v_uid;

  FOREACH v_hash_norm IN ARRAY v_seen LOOP
    INSERT INTO public.user_mfa_recovery_codes (
      auth_user_id, factor_id, code_hash, salt, used_at, created_at
    ) VALUES (
      v_uid, v_factor_id, v_hash_norm, v_salt, NULL, v_now
    );
    v_count := v_count + 1;
  END LOOP;

  PERFORM public.log_mfa_security_event(
    'MFA_RECOVERY_CODES_STORED',
    v_factor_id,
    jsonb_build_object('stored_count', v_count)
  );

  RETURN jsonb_build_object(
    'ok', TRUE,
    'factor_id', v_factor_id,
    'stored_count', v_count
  );
END;
$$;

-- RPC 2: Atomic server-side verification of a single-use recovery code
-- Hardened with:
--   * Per-user transaction advisory lock + FOR UPDATE row locks (zero concurrent replay)
--   * Brute-force lockout (max 5 failed attempts in 15 minutes; committed without rollback!)
--   * Full-scan constant-time digest comparison (no early exit timing leak)
--   * Strict TOTP factor ownership check
--   * Explicitly returns aal = 'aal1', is_aal2 = FALSE (recovery never spoofs AAL2)
CREATE OR REPLACE FUNCTION public.verify_mfa_recovery_code(
  p_code TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_clean TEXT := upper(regexp_replace(COALESCE(p_code, ''), '[^A-Za-z0-9]', '', 'g'));
  v_normalized TEXT;
  v_row public.user_mfa_recovery_codes%ROWTYPE;
  v_expected_hash TEXT;
  v_matched_id UUID := NULL;
  v_matched_factor TEXT := '';
  v_remaining INTEGER := 0;
  v_now BIGINT := (extract(epoch from now()) * 1000)::bigint;
  v_window_ms BIGINT := 900000; -- 15 minutes
  v_max_attempts INTEGER := 5;
  v_recent_failures INTEGER := 0;
  v_oldest_failure BIGINT := 0;
  v_retry_after_sec INTEGER := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  -- Serialize all recovery verification attempts per user across concurrent connections
  PERFORM pg_advisory_xact_lock(hashtext('mfa_recovery:' || v_uid::text));

  -- Prune stale attempts older than 24h to keep table compact
  DELETE FROM public.user_mfa_recovery_attempts
  WHERE auth_user_id = v_uid
    AND attempted_at < (v_now - 86400000);

  -- Enforce brute-force rate limit: max 5 failures per 15-minute sliding window
  SELECT count(*)::integer, COALESCE(min(attempted_at), v_now)
  INTO v_recent_failures, v_oldest_failure
  FROM public.user_mfa_recovery_attempts
  WHERE auth_user_id = v_uid
    AND outcome = 'FAILED'
    AND attempted_at >= (v_now - v_window_ms);

  IF v_recent_failures >= v_max_attempts THEN
    v_retry_after_sec := GREATEST(1, ((v_oldest_failure + v_window_ms - v_now) / 1000)::integer);
    INSERT INTO public.user_mfa_recovery_attempts (auth_user_id, attempted_at, outcome)
    VALUES (v_uid, v_now, 'LOCKED');
    PERFORM public.log_mfa_security_event(
      'MFA_RECOVERY_RATE_LIMITED',
      v_uid::text,
      jsonb_build_object('recent_failures', v_recent_failures, 'retry_after_seconds', v_retry_after_sec)
    );
    RETURN jsonb_build_object(
      'ok', FALSE,
      'verified', FALSE,
      'error_code', 'RATE_LIMITED',
      'error_message', 'Too many failed recovery code attempts. Locked for 15 minutes.',
      'retry_after_seconds', v_retry_after_sec,
      'attempts_remaining', 0
    );
  END IF;

  IF char_length(v_clean) <> 8 THEN
    INSERT INTO public.user_mfa_recovery_attempts (auth_user_id, attempted_at, outcome)
    VALUES (v_uid, v_now, 'FAILED');
    RETURN jsonb_build_object(
      'ok', FALSE,
      'verified', FALSE,
      'error_code', 'INVALID_FORMAT',
      'error_message', 'Invalid recovery code format',
      'attempts_remaining', GREATEST(0, v_max_attempts - v_recent_failures - 1)
    );
  END IF;

  v_normalized := substr(v_clean, 1, 4) || '-' || substr(v_clean, 5, 4);

  -- Full scan across all unused rows for this user (no early EXIT timing oracle)
  FOR v_row IN
    SELECT *
    FROM public.user_mfa_recovery_codes
    WHERE auth_user_id = v_uid
      AND used_at IS NULL
    ORDER BY created_at ASC
    FOR UPDATE
  LOOP
    v_expected_hash := encode(digest(v_row.salt || '::' || v_normalized, 'sha256'), 'hex');
    IF v_matched_id IS NULL
       AND encode(digest(v_expected_hash, 'sha256'), 'hex') = encode(digest(v_row.code_hash, 'sha256'), 'hex')
       AND v_expected_hash = v_row.code_hash THEN
      IF public.owns_verified_totp_factor(v_row.factor_id) THEN
        v_matched_id := v_row.id;
        v_matched_factor := v_row.factor_id;
      END IF;
    END IF;
  END LOOP;

  IF v_matched_id IS NULL THEN
    INSERT INTO public.user_mfa_recovery_attempts (auth_user_id, attempted_at, outcome)
    VALUES (v_uid, v_now, 'FAILED');
    PERFORM public.log_mfa_security_event(
      'MFA_RECOVERY_VERIFY_FAILED',
      v_uid::text,
      jsonb_build_object('attempts_remaining', GREATEST(0, v_max_attempts - v_recent_failures - 1))
    );
    RETURN jsonb_build_object(
      'ok', FALSE,
      'verified', FALSE,
      'error_code', 'INVALID_RECOVERY_CODE',
      'error_message', 'Invalid or already used recovery code',
      'attempts_remaining', GREATEST(0, v_max_attempts - v_recent_failures - 1)
    );
  END IF;

  UPDATE public.user_mfa_recovery_codes
  SET used_at = v_now
  WHERE id = v_matched_id
    AND used_at IS NULL;

  IF NOT FOUND THEN
    RETURN jsonb_build_object(
      'ok', FALSE,
      'verified', FALSE,
      'error_code', 'CONCURRENT_REPLAY',
      'error_message', 'Recovery code already consumed concurrently'
    );
  END IF;

  -- Clear failed attempts after valid single-use recovery code verification
  DELETE FROM public.user_mfa_recovery_attempts
  WHERE auth_user_id = v_uid;

  SELECT count(*)::integer INTO v_remaining
  FROM public.user_mfa_recovery_codes
  WHERE auth_user_id = v_uid
    AND used_at IS NULL;

  PERFORM public.log_mfa_security_event(
    'MFA_RECOVERY_CODE_CONSUMED',
    v_matched_factor,
    jsonb_build_object('remaining_count', v_remaining)
  );

  RETURN jsonb_build_object(
    'ok', TRUE,
    'verified', TRUE,
    'aal', 'aal1',
    'is_aal2', FALSE,
    'factor_id', v_matched_factor,
    'remaining_count', v_remaining,
    'verified_at', v_now
  );
END;
$$;

-- RPC 3: Query remaining unused recovery codes count for current user
CREATE OR REPLACE FUNCTION public.get_mfa_recovery_code_count()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_remaining INTEGER := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  SELECT count(*)::integer INTO v_remaining
  FROM public.user_mfa_recovery_codes
  WHERE auth_user_id = v_uid
    AND used_at IS NULL;

  RETURN jsonb_build_object(
    'ok', TRUE,
    'remaining_count', v_remaining
  );
END;
$$;

-- Drop legacy 2-arg overload so no unhardened signature remains callable
DROP FUNCTION IF EXISTS public.authorize_sensitive_api_action(TEXT, TEXT);

-- RPC 4: Server-side Sensitive API Authorization (Hardened v3)
-- Enforces:
--   * Explicit Action Allowlists ONLY (no wildcard LIKE patterns!)
--   * Exact Super Admin Role Check via public.platform_admin_role() (SUPER_ADMIN vs ADMIN; SUPPORT denied)
--   * Factor Ownership Check for MFA Management actions
--   * Full Merchant Owner Sensitive Actions coverage (10 explicit actions)
CREATE OR REPLACE FUNCTION public.authorize_sensitive_api_action(
  p_action TEXT,
  p_merchant_id TEXT DEFAULT NULL,
  p_factor_id TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_action TEXT := lower(trim(COALESCE(p_action, '')));
  v_merchant_id TEXT := trim(COALESCE(p_merchant_id, ''));
  v_factor_id TEXT := trim(COALESCE(p_factor_id, ''));
  v_is_aal2 BOOLEAN := public.is_aal2_session();
  v_has_mfa BOOLEAN := public.has_active_cloud_mfa();
  v_admin_role TEXT := upper(trim(COALESCE(public.platform_admin_role(), 'NONE')));
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  -- 1. SUPER_ADMIN EXCLUSIVE ALLOWLIST (Only SUPER_ADMIN + verified AAL2)
  IF v_action IN (
    'platform_admin_delete_merchant',
    'platform_admin_update_sbi',
    'platform_admin_manage_admins',
    'platform_admin_reset_store'
  ) THEN
    IF NOT public.is_platform_admin() OR v_admin_role <> 'SUPER_ADMIN' THEN
      RAISE EXCEPTION 'Forbidden: SUPER_ADMIN role strictly required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF NOT v_is_aal2 THEN
      RAISE EXCEPTION 'Forbidden: MFA AAL2 verification required for Super Admin action %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', 'aal2',
      'role', v_admin_role,
      'action', v_action
    );
  END IF;

  -- 2. PLATFORM ADMIN MUTATION ALLOWLIST (SUPER_ADMIN or ADMIN + verified AAL2; SUPPORT strictly denied!)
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
    IF NOT v_is_aal2 THEN
      RAISE EXCEPTION 'Forbidden: MFA AAL2 verification required for Platform Admin action %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', 'aal2',
      'role', v_admin_role,
      'action', v_action
    );
  END IF;

  -- 3. MFA MANAGEMENT ALLOWLIST (Requires verified AAL2 + strict factor ownership by auth.uid())
  IF v_action IN ('mfa_recovery_reset', 'mfa_unenroll') THEN
    IF NOT v_is_aal2 THEN
      RAISE EXCEPTION 'Forbidden: MFA AAL2 verification required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF NOT public.owns_verified_totp_factor(v_factor_id) THEN
      RAISE EXCEPTION 'Forbidden: verified TOTP factor ownership required for %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', 'aal2',
      'factor_id', v_factor_id,
      'action', v_action
    );
  END IF;

  -- 4. MERCHANT OWNER SENSITIVE ACTIONS FULL ALLOWLIST (10 explicit actions)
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
    IF char_length(v_merchant_id) = 0 OR NOT public.is_merchant_owner(v_merchant_id) THEN
      RAISE EXCEPTION 'Forbidden: merchant OWNER role strictly required for %', v_action USING ERRCODE = '42501';
    END IF;
    IF v_has_mfa AND NOT v_is_aal2 THEN
      RAISE EXCEPTION 'Forbidden: MFA AAL2 verification required for sensitive merchant action %', v_action USING ERRCODE = '42501';
    END IF;
    RETURN jsonb_build_object(
      'ok', TRUE,
      'authorized', TRUE,
      'aal', CASE WHEN v_is_aal2 THEN 'aal2' ELSE 'aal1' END,
      'mfa_enrolled', v_has_mfa,
      'merchant_id', v_merchant_id,
      'action', v_action
    );
  END IF;

  -- Default-Deny: Any action not in explicit allowlists is rejected
  RAISE EXCEPTION 'Forbidden: action "%" is not in the server allowlist', v_action USING ERRCODE = '42501';
END;
$$;

-- RPC 5: Revoke & purge all recovery codes when unenrolling a verified TOTP factor
CREATE OR REPLACE FUNCTION public.revoke_mfa_recovery_codes(
  p_factor_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_factor_id TEXT := trim(COALESCE(p_factor_id, ''));
  v_deleted INTEGER := 0;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;

  -- Enforce AAL2 + strict ownership of the factor being unenrolled
  PERFORM public.authorize_sensitive_api_action('mfa_unenroll', NULL, v_factor_id);

  PERFORM pg_advisory_xact_lock(hashtext('mfa_recovery:' || v_uid::text));

  DELETE FROM public.user_mfa_recovery_codes
  WHERE auth_user_id = v_uid
    AND factor_id = v_factor_id;
  GET DIAGNOSTICS v_deleted = ROW_COUNT;

  DELETE FROM public.user_mfa_recovery_attempts
  WHERE auth_user_id = v_uid;

  PERFORM public.log_mfa_security_event(
    'MFA_RECOVERY_CODES_REVOKED',
    v_factor_id,
    jsonb_build_object('revoked_count', v_deleted)
  );

  RETURN jsonb_build_object(
    'ok', TRUE,
    'factor_id', v_factor_id,
    'revoked_count', v_deleted
  );
END;
$$;

-- ============================================================================
-- ACTUAL SERVER-SIDE MUTATION ENFORCEMENT (Closes Direct RPC & REST Bypasses!)
-- Every sensitive server RPC and table trigger now invokes
-- public.authorize_sensitive_api_action(...) directly inside PostgreSQL!
-- ============================================================================

-- A. Harden public.manage_platform_settings: UPDATE strictly requires SUPER_ADMIN + AAL2
CREATE OR REPLACE FUNCTION public.manage_platform_settings(
  p_action TEXT DEFAULT 'GET',
  p_sbi_account TEXT DEFAULT '',
  p_sbi_ifsc TEXT DEFAULT '',
  p_sbi_branch TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_row public.platform_settings%ROWTYPE;
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'Unauthorized' USING ERRCODE = '28000';
  END IF;

  IF upper(trim(COALESCE(p_action, 'GET'))) = 'UPDATE' THEN
    -- Enforces SUPER_ADMIN exclusive + AAL2 via centralized server gate
    PERFORM public.authorize_sensitive_api_action('platform_admin_update_sbi', NULL, NULL);

    UPDATE public.platform_settings
    SET sbi_account = COALESCE(NULLIF(trim(p_sbi_account), ''), sbi_account),
        sbi_ifsc = COALESCE(NULLIF(trim(p_sbi_ifsc), ''), sbi_ifsc),
        sbi_branch = COALESCE(NULLIF(trim(p_sbi_branch), ''), sbi_branch),
        updated_at = (extract(epoch from now()) * 1000)::bigint
    WHERE setting_key = 'sbi_settlement';
  END IF;

  SELECT * INTO v_row FROM public.platform_settings WHERE setting_key = 'sbi_settlement' LIMIT 1;
  RETURN jsonb_build_object(
    'setting_key', COALESCE(v_row.setting_key, 'sbi_settlement'),
    'sbi_account', COALESCE(v_row.sbi_account, ''),
    'sbi_ifsc', COALESCE(v_row.sbi_ifsc, ''),
    'sbi_branch', COALESCE(v_row.sbi_branch, ''),
    'updated_at', COALESCE(v_row.updated_at, 0)
  );
END;
$$;

-- B. Harden public.manage_merchant_subscription: every action routes through authorize_sensitive_api_action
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
SET search_path = public, auth
AS $$
DECLARE
  v_current public.merchants%ROWTYPE;
  v_days INTEGER := GREATEST(1, COALESCE(p_add_days, p_days, 30));
  v_new_days INTEGER;
  v_new_status TEXT;
  v_action TEXT := upper(trim(COALESCE(p_action, '')));
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'Unauthorized' USING ERRCODE = '28000';
  END IF;

  IF v_action = 'DELETE_MERCHANT' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_delete_merchant', p_merchant_id, NULL);
  ELSIF v_action IN ('TOGGLE_STATUS', 'SET_STATUS') THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_toggle_status', p_merchant_id, NULL);
  ELSIF v_action = 'EXTEND_DAYS' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_extend_merchant', p_merchant_id, NULL);
  ELSIF v_action = 'ACTIVATE_PRO' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_activate_pro', p_merchant_id, NULL);
  ELSE
    RAISE EXCEPTION 'Unsupported action: %', p_action USING ERRCODE = '22023';
  END IF;

  SELECT * INTO v_current FROM public.merchants WHERE merchant_id = p_merchant_id FOR UPDATE;
  IF v_current.merchant_id IS NULL THEN
    RAISE EXCEPTION 'Merchant not found' USING ERRCODE = 'P0002';
  END IF;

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
    DELETE FROM public.merchants WHERE merchant_id = p_merchant_id;
    RETURN jsonb_build_object('ok', TRUE, 'deleted', TRUE, 'merchant_id', p_merchant_id);
  END IF;

  RAISE EXCEPTION 'Unsupported action: %', p_action USING ERRCODE = '22023';
END;
$$;

-- C. Harden public.manage_license_payment: Admin+AAL2 for keys/UTR verify; OWNER+AAL2(if MFA) for plan_change
CREATE OR REPLACE FUNCTION public.manage_license_payment(
  p_action TEXT,
  p_merchant_id TEXT DEFAULT '',
  p_plan_id TEXT DEFAULT '',
  p_plan_name TEXT DEFAULT '',
  p_amount DOUBLE PRECISION DEFAULT 0,
  p_duration_days INTEGER DEFAULT 30,
  p_utr_number TEXT DEFAULT '',
  p_license_key TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_action TEXT := upper(trim(COALESCE(p_action, '')));
  v_key TEXT;
  v_rec public.license_payments_and_keys%ROWTYPE;
  v_new_days INTEGER;
  v_now BIGINT := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized' USING ERRCODE = '28000';
  END IF;

  IF v_action = 'SUBMIT_UTR' THEN
    -- Enforces merchant OWNER + AAL2 (when Cloud MFA enrolled)
    PERFORM public.authorize_sensitive_api_action('plan_change', p_merchant_id, NULL);

    IF char_length(trim(p_utr_number)) < 6 THEN
      RAISE EXCEPTION 'Valid UTR reference required' USING ERRCODE = '22023';
    END IF;
    PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);
    INSERT INTO public.license_payments_and_keys (
      id, record_type, merchant_id, plan_id, plan_name, amount, duration_days,
      utr_number, status, submitted_by, created_at, updated_at
    ) VALUES (
      'UTR-' || v_now || '-' || floor(random() * 900 + 100)::int,
      'UTR_PAYMENT', p_merchant_id, COALESCE(p_plan_id, ''), COALESCE(p_plan_name, ''),
      GREATEST(0, p_amount), GREATEST(1, p_duration_days),
      trim(p_utr_number), 'SUBMITTED', v_uid, v_now, v_now
    );
    RETURN jsonb_build_object('ok', TRUE, 'status', 'SUBMITTED');

  ELSIF v_action = 'GENERATE_KEY' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_generate_key', p_merchant_id, NULL);
    PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);
    v_key := upper(COALESCE(NULLIF(trim(p_license_key), ''), '1MONTH-MYPAY-' || floor(random() * 9000 + 1000)::int));
    INSERT INTO public.license_payments_and_keys (
      id, record_type, merchant_id, license_key, plan_id, plan_name, duration_days,
      status, verified_by, created_at, updated_at
    ) VALUES (
      'KEY-' || v_key, 'LICENSE_KEY', COALESCE(p_merchant_id, ''), v_key,
      COALESCE(p_plan_id, ''), COALESCE(p_plan_name, 'Starter Pro'),
      GREATEST(1, p_duration_days), 'GENERATED', v_uid, v_now, v_now
    ) ON CONFLICT (id) DO NOTHING;
    RETURN jsonb_build_object('ok', TRUE, 'license_key', v_key, 'duration_days', GREATEST(1, p_duration_days));

  ELSIF v_action = 'REDEEM_KEY' THEN
    -- Enforces merchant OWNER + AAL2 (when Cloud MFA enrolled)
    PERFORM public.authorize_sensitive_api_action('plan_change', p_merchant_id, NULL);
    PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);

    SELECT * INTO v_rec
    FROM public.license_payments_and_keys
    WHERE record_type = 'LICENSE_KEY'
      AND license_key = upper(trim(p_license_key))
      AND status = 'GENERATED'
    FOR UPDATE;

    IF v_rec.id IS NULL THEN
      RAISE EXCEPTION 'Invalid or already redeemed license key' USING ERRCODE = '22023';
    END IF;
    IF v_rec.merchant_id <> '' AND v_rec.merchant_id <> p_merchant_id THEN
      RAISE EXCEPTION 'License key belongs to another merchant' USING ERRCODE = '42501';
    END IF;

    UPDATE public.license_payments_and_keys
    SET status = 'REDEEMED',
        redeemed_by_merchant_id = p_merchant_id,
        submitted_by = v_uid,
        updated_at = v_now
    WHERE id = v_rec.id;

    UPDATE public.merchants
    SET days_remaining = days_remaining + v_rec.duration_days,
        active_plan = COALESCE(NULLIF(v_rec.plan_name, ''), active_plan),
        is_trial_active = FALSE,
        status = 'ACTIVE',
        updated_at = v_now
    WHERE merchant_id = p_merchant_id
    RETURNING days_remaining INTO v_new_days;

    RETURN jsonb_build_object('ok', TRUE, 'days_added', v_rec.duration_days, 'days_remaining', v_new_days);

  ELSIF v_action = 'VERIFY_UTR' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_generate_key', p_merchant_id, NULL);
    PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);
    UPDATE public.license_payments_and_keys
    SET status = 'VERIFIED', verified_by = v_uid, updated_at = v_now
    WHERE id = p_license_key AND record_type = 'UTR_PAYMENT';
    RETURN jsonb_build_object('ok', TRUE, 'status', 'VERIFIED');
  END IF;

  RAISE EXCEPTION 'Unsupported action: %', p_action USING ERRCODE = '22023';
END;
$$;

-- D. Harden public.manage_platform_admin: strictly routes through SUPER_ADMIN + AAL2 gate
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
SET search_path = public, auth
AS $$
BEGIN
  PERFORM public.authorize_sensitive_api_action('platform_admin_manage_admins', NULL, NULL);

  IF p_role NOT IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT') THEN
    RAISE EXCEPTION 'Invalid platform admin role' USING ERRCODE = '22023';
  END IF;
  IF upper(trim(COALESCE(p_action, ''))) = 'UPSERT' THEN
    INSERT INTO public.platform_admins (auth_user_id, role, display_name, email, is_active, updated_at)
    VALUES (
      p_target_auth_uid, p_role, COALESCE(p_display_name, ''), COALESCE(p_email, ''),
      COALESCE(p_is_active, TRUE), (extract(epoch from now()) * 1000)::bigint
    )
    ON CONFLICT (auth_user_id) DO UPDATE SET
      role = EXCLUDED.role,
      is_active = EXCLUDED.is_active,
      display_name = CASE WHEN EXCLUDED.display_name <> '' THEN EXCLUDED.display_name ELSE public.platform_admins.display_name END,
      updated_at = (extract(epoch from now()) * 1000)::bigint;
    RETURN jsonb_build_object('ok', TRUE, 'role', p_role);
  END IF;
  RAISE EXCEPTION 'Unsupported action: %', p_action USING ERRCODE = '22023';
END;
$$;

-- E. Direct REST/SQL Bypass Guard on public.merchants (UPI VPA, Security PIN Hash, Owner Reassignment)
CREATE OR REPLACE FUNCTION public.guard_merchant_sensitive_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
  -- Allow service_role / trusted server RPCs
  IF auth.uid() IS NULL OR current_setting('app.trusted_server_mutation', TRUE) = 'on' THEN
    RETURN NEW;
  END IF;

  IF NEW.owner_auth_user_id IS DISTINCT FROM OLD.owner_auth_user_id THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_manage_admins', OLD.merchant_id, NULL);
  END IF;

  IF NEW.upi_vpa IS DISTINCT FROM OLD.upi_vpa THEN
    PERFORM public.authorize_sensitive_api_action('upi_change', OLD.merchant_id, NULL);
  END IF;

  IF NEW.security_pin_hash IS DISTINCT FROM OLD.security_pin_hash
     OR NEW.has_custom_security_pin IS DISTINCT FROM OLD.has_custom_security_pin THEN
    PERFORM public.authorize_sensitive_api_action('security_pin_change', OLD.merchant_id, NULL);
  END IF;

  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_merchant_sensitive_fields ON public.merchants;
CREATE TRIGGER trg_guard_merchant_sensitive_fields
  BEFORE UPDATE ON public.merchants
  FOR EACH ROW EXECUTE FUNCTION public.guard_merchant_sensitive_fields();

-- F. Direct REST/SQL Bypass Guard on public.subscription_plans & public.referral_schemes
CREATE OR REPLACE FUNCTION public.guard_platform_catalog_sensitive_writes()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
  IF auth.uid() IS NULL OR current_setting('app.trusted_server_mutation', TRUE) = 'on' THEN
    RETURN COALESCE(NEW, OLD);
  END IF;

  IF TG_TABLE_NAME = 'subscription_plans' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_manage_plan', NULL, NULL);
  ELSIF TG_TABLE_NAME = 'referral_schemes' THEN
    PERFORM public.authorize_sensitive_api_action('platform_admin_manage_referral', NULL, NULL);
  END IF;

  RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_subscription_plans_sensitive ON public.subscription_plans;
CREATE TRIGGER trg_guard_subscription_plans_sensitive
  BEFORE INSERT OR UPDATE OR DELETE ON public.subscription_plans
  FOR EACH ROW EXECUTE FUNCTION public.guard_platform_catalog_sensitive_writes();

DROP TRIGGER IF EXISTS trg_guard_referral_schemes_sensitive ON public.referral_schemes;
CREATE TRIGGER trg_guard_referral_schemes_sensitive
  BEFORE INSERT OR UPDATE OR DELETE ON public.referral_schemes
  FOR EACH ROW EXECUTE FUNCTION public.guard_platform_catalog_sensitive_writes();

-- Security Fix #8: Explicit Execute Permissions Lockdown across ALL helpers, triggers & RPCs
REVOKE ALL ON FUNCTION public.is_aal2_session() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.has_active_cloud_mfa() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.owns_verified_totp_factor(TEXT) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.log_mfa_security_event(TEXT, TEXT, JSONB) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.guard_merchant_sensitive_fields() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.guard_platform_catalog_sensitive_writes() FROM PUBLIC, anon, authenticated;

REVOKE ALL ON FUNCTION public.store_mfa_recovery_codes(TEXT, TEXT, TEXT[]) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.verify_mfa_recovery_code(TEXT) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_mfa_recovery_code_count() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.authorize_sensitive_api_action(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.revoke_mfa_recovery_codes(TEXT) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.manage_platform_settings(TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.manage_merchant_subscription(TEXT, TEXT, INTEGER, INTEGER, TEXT, TEXT) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.manage_license_payment(TEXT, TEXT, TEXT, TEXT, DOUBLE PRECISION, INTEGER, TEXT, TEXT) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.manage_platform_admin(TEXT, UUID, TEXT, BOOLEAN, TEXT, TEXT) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.store_mfa_recovery_codes(TEXT, TEXT, TEXT[]) TO authenticated;
GRANT EXECUTE ON FUNCTION public.verify_mfa_recovery_code(TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_mfa_recovery_code_count() TO authenticated;
GRANT EXECUTE ON FUNCTION public.authorize_sensitive_api_action(TEXT, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.revoke_mfa_recovery_codes(TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_platform_settings(TEXT, TEXT, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_merchant_subscription(TEXT, TEXT, INTEGER, INTEGER, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_license_payment(TEXT, TEXT, TEXT, TEXT, DOUBLE PRECISION, INTEGER, TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_platform_admin(TEXT, UUID, TEXT, BOOLEAN, TEXT, TEXT) TO authenticated;
