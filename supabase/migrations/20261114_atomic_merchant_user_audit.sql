-- ============================================================================
-- Migration: Atomic Merchant User Membership Update + Redacted Audit Log
-- Ensures membership mutation (UPSERT / REMOVE) and audit_logs insert
-- execute in a single PostgreSQL transaction (audit failure rolls back both),
-- retires the legacy manage_merchant_user() RPC, removes duplicate audit trigger,
-- and enforces OWNER downgrade / Last Active OWNER / concurrency protection.
-- ============================================================================

-- 1. Safely revoke and drop all overloads of legacy public.manage_merchant_user RPC
DO $$
DECLARE
  v_proc RECORD;
BEGIN
  FOR v_proc IN
    SELECT p.oid::regprocedure AS sig
    FROM pg_proc p
    WHERE p.pronamespace = 'public'::regnamespace
      AND p.proname = 'manage_merchant_user'
  LOOP
    EXECUTE format('REVOKE ALL ON FUNCTION %s FROM PUBLIC, anon, authenticated, service_role', v_proc.sig);
    EXECUTE format('DROP FUNCTION IF EXISTS %s', v_proc.sig);
  END LOOP;
END $$;

-- 2. Remove legacy row-level audit trigger on merchant_users to prevent duplicate audit logs
DROP TRIGGER IF EXISTS trg_audit_merchant_users ON public.merchant_users;

-- 3. Enforce single write-path: clients can only SELECT via RLS, never direct INSERT/UPDATE/DELETE
REVOKE INSERT, UPDATE, DELETE ON TABLE public.merchant_users FROM anon, authenticated;

-- 4. Atomic membership + redacted audit RPC (callable strictly by service_role)
CREATE OR REPLACE FUNCTION public.atomic_manage_merchant_user_with_audit(
  p_actor_uid UUID,
  p_merchant_id TEXT,
  p_action TEXT,
  p_target_auth_uid UUID,
  p_role TEXT DEFAULT 'STAFF',
  p_permissions JSONB DEFAULT '{}'::jsonb,
  p_full_name TEXT DEFAULT '',
  p_is_active BOOLEAN DEFAULT TRUE,
  p_is_privileged_admin BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_action TEXT := upper(trim(COALESCE(p_action, 'UPSERT')));
  v_role TEXT := upper(trim(COALESCE(p_role, 'STAFF')));
  v_before public.merchant_users%ROWTYPE;
  v_after public.merchant_users%ROWTYPE;
  v_other_active_owners INTEGER := 0;
  v_audit_action TEXT;
  v_before_json JSONB;
  v_after_json JSONB;
  v_secret_key TEXT;
  v_secret_keys TEXT[] := ARRAY[
    'security_pin_hash', 'pin', 'password', 'license_key', 'utr_number',
    'sbi_account', 'access_token', 'refresh_token', 'token', 'secret',
    'service_role', 'apikey'
  ];
BEGIN
  IF p_actor_uid IS NULL OR p_target_auth_uid IS NULL OR char_length(trim(COALESCE(p_merchant_id, ''))) = 0 THEN
    RAISE EXCEPTION 'actor_uid, merchant_id, and target_auth_uid are required'
      USING ERRCODE = '22023';
  END IF;

  -- Serialize membership mutations per merchant
  PERFORM 1
  FROM public.merchants
  WHERE merchant_id = p_merchant_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Merchant not found'
      USING ERRCODE = 'P0002';
  END IF;

  -- Lock target membership row if it exists
  SELECT * INTO v_before
  FROM public.merchant_users
  WHERE merchant_id = p_merchant_id
    AND auth_user_id = p_target_auth_uid
  FOR UPDATE;

  IF v_action IN ('REMOVE', 'DEACTIVATE') THEN
    IF v_before.id IS NULL THEN
      RAISE EXCEPTION 'Merchant user membership not found'
        USING ERRCODE = 'P0002';
    END IF;

    IF v_before.role = 'OWNER' AND NOT p_is_privileged_admin THEN
      RAISE EXCEPTION 'Forbidden: only Platform Admin with MFA AAL2 can deactivate an OWNER'
        USING ERRCODE = '42501';
    END IF;

    IF p_target_auth_uid = p_actor_uid AND NOT p_is_privileged_admin THEN
      RAISE EXCEPTION 'Forbidden: cannot deactivate own active membership'
        USING ERRCODE = '42501';
    END IF;

    -- Requirement 2: Protect the last active OWNER of the merchant (row-locked)
    IF v_before.role = 'OWNER' AND v_before.is_active = TRUE THEN
      SELECT COUNT(*) INTO v_other_active_owners
      FROM (
        SELECT id
        FROM public.merchant_users
        WHERE merchant_id = p_merchant_id
          AND role = 'OWNER'
          AND is_active = TRUE
          AND auth_user_id <> p_target_auth_uid
        FOR UPDATE
      ) AS locked_owners;

      IF COALESCE(v_other_active_owners, 0) = 0 THEN
        RAISE EXCEPTION 'Cannot deactivate or downgrade the last active OWNER of the merchant'
          USING ERRCODE = 'P0001';
      END IF;
    END IF;

    UPDATE public.merchant_users
    SET is_active = FALSE
    WHERE merchant_id = p_merchant_id
      AND auth_user_id = p_target_auth_uid
    RETURNING * INTO v_after;

    v_audit_action := 'REMOVE';

  ELSIF v_action IN ('UPSERT', 'INVITE_OR_UPSERT', 'ADD', 'INVITE', 'UPDATE') THEN
    IF v_role NOT IN ('OWNER', 'MANAGER', 'CASHIER', 'STAFF') THEN
      RAISE EXCEPTION 'Invalid role'
        USING ERRCODE = '22023';
    END IF;

    IF p_is_active IS NULL THEN
      RAISE EXCEPTION 'p_is_active must be a boolean'
        USING ERRCODE = '22023';
    END IF;

    -- Requirement 1: Protect existing OWNER from non-Admin role downgrade or deactivation
    IF v_before.id IS NOT NULL AND v_before.role = 'OWNER' THEN
      IF v_role <> 'OWNER' AND NOT p_is_privileged_admin THEN
        RAISE EXCEPTION 'Forbidden: only Platform Admin with MFA AAL2 can downgrade an OWNER'
          USING ERRCODE = '42501';
      END IF;
      IF p_is_active = FALSE AND NOT p_is_privileged_admin THEN
        RAISE EXCEPTION 'Forbidden: only Platform Admin with MFA AAL2 can deactivate an OWNER'
          USING ERRCODE = '42501';
      END IF;
    END IF;

    IF v_role = 'OWNER' AND COALESCE(v_before.role, '') <> 'OWNER' AND NOT p_is_privileged_admin THEN
      RAISE EXCEPTION 'Forbidden: privilege escalation to OWNER denied'
        USING ERRCODE = '42501';
    END IF;

    -- Requirement 2: Protect the last active OWNER from downgrade or deactivation
    IF v_before.id IS NOT NULL
       AND v_before.role = 'OWNER'
       AND v_before.is_active = TRUE
       AND (v_role <> 'OWNER' OR p_is_active = FALSE)
    THEN
      SELECT COUNT(*) INTO v_other_active_owners
      FROM (
        SELECT id
        FROM public.merchant_users
        WHERE merchant_id = p_merchant_id
          AND role = 'OWNER'
          AND is_active = TRUE
          AND auth_user_id <> p_target_auth_uid
        FOR UPDATE
      ) AS locked_owners;

      IF COALESCE(v_other_active_owners, 0) = 0 THEN
        RAISE EXCEPTION 'Cannot deactivate or downgrade the last active OWNER of the merchant'
          USING ERRCODE = 'P0001';
      END IF;
    END IF;

    INSERT INTO public.merchant_users (
      merchant_id,
      auth_user_id,
      role,
      permissions,
      full_name,
      is_active
    ) VALUES (
      p_merchant_id,
      p_target_auth_uid,
      v_role,
      COALESCE(p_permissions, '{}'::jsonb),
      COALESCE(p_full_name, ''),
      p_is_active
    )
    ON CONFLICT (merchant_id, auth_user_id) DO UPDATE SET
      role = EXCLUDED.role,
      permissions = EXCLUDED.permissions,
      full_name = EXCLUDED.full_name,
      is_active = EXCLUDED.is_active
    RETURNING * INTO v_after;

    v_audit_action := v_action;
  ELSE
    RAISE EXCEPTION 'Unsupported action: %', v_action
      USING ERRCODE = '22023';
  END IF;

  -- Requirement 4: Atomic redacted audit log insert in the same transaction
  -- Uses table default for audit_logs.created_at (no explicit timestamp override)
  v_before_json := CASE WHEN v_before.id IS NOT NULL THEN to_jsonb(v_before) ELSE NULL END;
  v_after_json := to_jsonb(v_after);

  FOREACH v_secret_key IN ARRAY v_secret_keys LOOP
    IF v_before_json IS NOT NULL AND v_before_json ? v_secret_key AND NULLIF(v_before_json ->> v_secret_key, '') IS NOT NULL THEN
      v_before_json := jsonb_set(v_before_json, ARRAY[v_secret_key], '"***REDACTED***"'::jsonb, TRUE);
    END IF;
    IF v_after_json IS NOT NULL AND v_after_json ? v_secret_key AND NULLIF(v_after_json ->> v_secret_key, '') IS NOT NULL THEN
      v_after_json := jsonb_set(v_after_json, ARRAY[v_secret_key], '"***REDACTED***"'::jsonb, TRUE);
    END IF;
  END LOOP;

  INSERT INTO public.audit_logs (
    actor_uid,
    merchant_id,
    action,
    target_table,
    target_id,
    before_data,
    after_data
  ) VALUES (
    p_actor_uid,
    p_merchant_id,
    v_audit_action,
    'merchant_users',
    COALESCE(v_after.id::text, p_target_auth_uid::text),
    v_before_json,
    v_after_json
  );

  RETURN jsonb_build_object(
    'id', v_after.id,
    'merchant_id', v_after.merchant_id,
    'auth_user_id', v_after.auth_user_id,
    'role', v_after.role,
    'permissions', v_after.permissions,
    'full_name', v_after.full_name,
    'is_active', v_after.is_active
  );
END;
$$;

REVOKE ALL ON FUNCTION public.atomic_manage_merchant_user_with_audit(
  UUID, TEXT, TEXT, UUID, TEXT, JSONB, TEXT, BOOLEAN, BOOLEAN
) FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION public.atomic_manage_merchant_user_with_audit(
  UUID, TEXT, TEXT, UUID, TEXT, JSONB, TEXT, BOOLEAN, BOOLEAN
) TO service_role;
