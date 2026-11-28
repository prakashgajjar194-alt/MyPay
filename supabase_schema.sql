-- ============================================================================
-- MyPay POS - 15-Table Enterprise Security Schema, RLS, Triggers, Audit & RPCs
-- Target: Supabase PostgreSQL (Auth JWT + Multi-Tenant Membership + RBAC + AAL2)
-- Run this script in Supabase Dashboard -> SQL Editor.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ----------------------------------------------------------------------------
-- Clean up legacy header-spoofing helpers / static admin PIN config if present
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS merchants_select_own_or_admin ON merchants;
DROP POLICY IF EXISTS merchants_insert_own_or_admin ON merchants;
DROP POLICY IF EXISTS merchants_update_own_or_admin ON merchants;
DROP POLICY IF EXISTS merchants_delete_admin_only ON merchants;
DROP POLICY IF EXISTS products_tenant_isolation ON products;
DROP POLICY IF EXISTS transactions_tenant_isolation ON transactions;
DROP POLICY IF EXISTS plans_read_all ON subscription_plans;
DROP POLICY IF EXISTS plans_write_admin_only ON subscription_plans;
DROP POLICY IF EXISTS referrals_read_all ON referral_schemes;
DROP POLICY IF EXISTS referrals_write_admin_only ON referral_schemes;
DROP POLICY IF EXISTS license_payments_select ON license_payments_and_keys;
DROP POLICY IF EXISTS license_payments_merchant_insert_utr ON license_payments_and_keys;
DROP POLICY IF EXISTS license_payments_admin_or_redeem_update ON license_payments_and_keys;
DROP POLICY IF EXISTS license_payments_admin_delete ON license_payments_and_keys;
DROP POLICY IF EXISTS platform_settings_read_all ON platform_settings;
DROP POLICY IF EXISTS platform_settings_write_admin_only ON platform_settings;

DROP FUNCTION IF EXISTS public.current_merchant_id() CASCADE;
DROP FUNCTION IF EXISTS public.request_header(TEXT) CASCADE;
DROP FUNCTION IF EXISTS public.is_super_admin() CASCADE;
DROP TABLE IF EXISTS public.private_admin_config CASCADE;

-- ============================================================================
-- TABLE 1: merchants
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.merchants (
  merchant_id TEXT PRIMARY KEY CHECK (char_length(merchant_id) BETWEEN 3 AND 64),
  owner_auth_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
  store_name TEXT NOT NULL CHECK (char_length(store_name) > 0),
  owner_name TEXT NOT NULL CHECK (char_length(owner_name) > 0),
  mobile_number TEXT NOT NULL DEFAULT '',
  email TEXT NOT NULL DEFAULT '',
  upi_vpa TEXT NOT NULL DEFAULT '',
  category TEXT NOT NULL DEFAULT '',
  shop_address TEXT NOT NULL DEFAULT '',
  gst_number TEXT NOT NULL DEFAULT '',
  active_plan TEXT NOT NULL DEFAULT '7-Day Free Trial',
  days_remaining INTEGER NOT NULL DEFAULT 7 CHECK (days_remaining >= 0),
  is_trial_active BOOLEAN NOT NULL DEFAULT TRUE,
  is_registered BOOLEAN NOT NULL DEFAULT TRUE,
  status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
  expiry TEXT NOT NULL DEFAULT '',
  active_language TEXT NOT NULL DEFAULT 'ગુજરાતી',
  soundbox_language TEXT NOT NULL DEFAULT 'ગુજરાતી',
  soundbox_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  referral_code TEXT NOT NULL DEFAULT '',
  referral_count INTEGER NOT NULL DEFAULT 0 CHECK (referral_count >= 0),
  referred_by_code TEXT NOT NULL DEFAULT '',
  security_pin_hash TEXT NOT NULL DEFAULT '',
  has_custom_security_pin BOOLEAN NOT NULL DEFAULT FALSE,
  last_upi_updated_at BIGINT NOT NULL DEFAULT 0,
  custom_categories JSONB NOT NULL DEFAULT '[]'::jsonb,
  registration_idempotency_key TEXT NOT NULL DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

ALTER TABLE public.merchants ADD COLUMN IF NOT EXISTS owner_auth_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL;
ALTER TABLE public.merchants ADD COLUMN IF NOT EXISTS referred_by_code TEXT NOT NULL DEFAULT '';
ALTER TABLE public.merchants ADD COLUMN IF NOT EXISTS registration_idempotency_key TEXT NOT NULL DEFAULT '';
CREATE UNIQUE INDEX IF NOT EXISTS ux_merchants_owner_idempotency
  ON public.merchants (owner_auth_user_id, registration_idempotency_key)
  WHERE registration_idempotency_key <> '';

-- ============================================================================
-- TABLE 2: merchant_users (Real Multi-Tenant Membership & RBAC Permissions)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.merchant_users (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  auth_user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  role TEXT NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'CASHIER', 'STAFF')),
  permissions JSONB NOT NULL DEFAULT '{}'::jsonb,
  full_name TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (merchant_id, auth_user_id)
);

CREATE INDEX IF NOT EXISTS idx_merchant_users_uid ON public.merchant_users (auth_user_id, is_active);
CREATE INDEX IF NOT EXISTS idx_merchant_users_merchant ON public.merchant_users (merchant_id, is_active);

-- ============================================================================
-- TABLE 3: platform_admins (Verified Platform Admin Roles - NO hardcoded PINs)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.platform_admins (
  auth_user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  role TEXT NOT NULL CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT')),
  display_name TEXT NOT NULL DEFAULT '',
  email TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

-- ============================================================================
-- TABLE 4: shop_categories (Master Shop Categories Catalog)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.shop_categories (
  id TEXT PRIMARY KEY,
  name_gu TEXT NOT NULL,
  name_en TEXT NOT NULL,
  display_name TEXT NOT NULL UNIQUE,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  sort_order INTEGER NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

INSERT INTO public.shop_categories (id, name_gu, name_en, display_name, is_active, sort_order) VALUES
  ('CAT-GROCERY', 'Grocery, Kirana', 'Grocery Store', 'Grocery, Kirana (Grocery Store)', TRUE, 1),
  ('CAT-GARMENT', 'કપડાં, સાડી', 'Garment Store', 'કપડાં, સાડી (Garment Store)', TRUE, 2),
  ('CAT-MOBILE', 'મોબાઇલ, Accessories', 'Mobile Shop', 'મોબાઇલ, Accessories (Mobile Shop)', TRUE, 3),
  ('CAT-MEDICAL', 'દવા, મેડિકલ', 'Medical Store', 'દવા, મેડિકલ (Medical Store)', TRUE, 4),
  ('CAT-ELECTRONICS', 'ઇલેક્ટ્રોનિક્સ', 'Electronics Shop', 'ઇલેક્ટ્રોનિક્સ (Electronics Shop)', TRUE, 5),
  ('CAT-VEG', 'શાકભાજી, ફળ', 'Vegetable & Fruit Shop', 'શાકભાજી, ફળ (Vegetable & Fruit Shop)', TRUE, 6),
  ('CAT-STATIONERY', 'સ્ટેશનરી, પુસ્તકો', 'Stationery Shop', 'સ્ટેશનરી, પુસ્તકો (Stationery Shop)', TRUE, 7),
  ('CAT-HARDWARE', 'હાર્ડવેર, કલર', 'Hardware Store', 'હાર્ડવેર, કલર (Hardware Store)', TRUE, 8),
  ('CAT-FOOTWEAR', 'જૂતાં, ચપ્પલ', 'Footwear Shop', 'જૂતાં, ચપ્પલ (Footwear Shop)', TRUE, 9),
  ('CAT-COSMETICS', 'કોસ્મેટિક્સ', 'Cosmetics Store', 'કોસ્મેટિક્સ (Cosmetics Store)', TRUE, 10),
  ('CAT-SWEETS', 'મીઠાઈ, નાસ્તો', 'Sweet & Snacks Shop', 'મીઠાઈ, નાસ્તો (Sweet & Snacks Shop)', TRUE, 11),
  ('CAT-GENERAL', 'જનરલ વસ્તુઓ', 'General Store', 'જનરલ વસ્તુઓ (General Store)', TRUE, 12)
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- TABLE 5: merchant_shop_categories (Merchant-Specific Subcategories / Selection)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.merchant_shop_categories (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  category_id TEXT REFERENCES public.shop_categories(id) ON DELETE RESTRICT,
  custom_name TEXT NOT NULL DEFAULT '',
  is_primary BOOLEAN NOT NULL DEFAULT FALSE,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  CHECK (category_id IS NOT NULL OR char_length(trim(custom_name)) > 0)
);

CREATE INDEX IF NOT EXISTS idx_merchant_shop_cats_merchant ON public.merchant_shop_categories (merchant_id, is_active);

-- ============================================================================
-- TABLE 6: products (Merchant-Scoped Inventory)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.products (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  local_id BIGINT NOT NULL,
  name_gu TEXT NOT NULL CHECK (char_length(name_gu) > 0),
  name_en TEXT NOT NULL DEFAULT '',
  category TEXT NOT NULL,
  sell_price DOUBLE PRECISION NOT NULL CHECK (sell_price >= 0),
  cost_price DOUBLE PRECISION NOT NULL CHECK (cost_price >= 0),
  stock DOUBLE PRECISION NOT NULL CHECK (stock >= 0),
  unit TEXT NOT NULL,
  min_stock_alert DOUBLE PRECISION NOT NULL DEFAULT 5.0 CHECK (min_stock_alert >= 0),
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

CREATE INDEX IF NOT EXISTS idx_products_merchant ON public.products (merchant_id);

-- ============================================================================
-- TABLE 7: customers (Merchant Customer & Udhar Parties)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.customers (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  local_id BIGINT NOT NULL DEFAULT 0,
  name TEXT NOT NULL CHECK (char_length(trim(name)) > 0),
  phone TEXT NOT NULL DEFAULT '',
  email TEXT NOT NULL DEFAULT '',
  address TEXT NOT NULL DEFAULT '',
  gst_number TEXT NOT NULL DEFAULT '',
  udhar_balance DOUBLE PRECISION NOT NULL DEFAULT 0,
  notes TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

CREATE INDEX IF NOT EXISTS idx_customers_merchant ON public.customers (merchant_id, is_active);

-- ============================================================================
-- TABLE 8: suppliers (Merchant Suppliers / Vendors)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.suppliers (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  local_id BIGINT NOT NULL DEFAULT 0,
  name TEXT NOT NULL CHECK (char_length(trim(name)) > 0),
  phone TEXT NOT NULL DEFAULT '',
  email TEXT NOT NULL DEFAULT '',
  address TEXT NOT NULL DEFAULT '',
  gst_number TEXT NOT NULL DEFAULT '',
  balance_due DOUBLE PRECISION NOT NULL DEFAULT 0,
  notes TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

CREATE INDEX IF NOT EXISTS idx_suppliers_merchant ON public.suppliers (merchant_id, is_active);

-- ============================================================================
-- TABLE 9: transactions (POS Sales, Purchases, Udhar & Daily Book)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.transactions (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  local_id BIGINT NOT NULL,
  customer_id TEXT REFERENCES public.customers(id) ON DELETE SET NULL,
  supplier_id TEXT REFERENCES public.suppliers(id) ON DELETE SET NULL,
  customer_name TEXT NOT NULL DEFAULT '',
  upi_ref TEXT NOT NULL DEFAULT '',
  amount DOUBLE PRECISION NOT NULL CHECK (amount >= 0),
  type TEXT NOT NULL CHECK (type IN ('SELL', 'BUY')),
  payment_mode TEXT NOT NULL DEFAULT 'UPI',
  timestamp BIGINT NOT NULL,
  items_summary TEXT NOT NULL DEFAULT '',
  entry_title TEXT NOT NULL DEFAULT '',
  created_by UUID DEFAULT auth.uid(),
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

ALTER TABLE public.transactions ADD COLUMN IF NOT EXISTS customer_id TEXT REFERENCES public.customers(id) ON DELETE SET NULL;
ALTER TABLE public.transactions ADD COLUMN IF NOT EXISTS supplier_id TEXT REFERENCES public.suppliers(id) ON DELETE SET NULL;
ALTER TABLE public.transactions ADD COLUMN IF NOT EXISTS created_by UUID DEFAULT auth.uid();

CREATE INDEX IF NOT EXISTS idx_transactions_merchant ON public.transactions (merchant_id, timestamp DESC);

-- ============================================================================
-- TABLE 10: stock_movements (Auditable Stock In/Out/Sale/Adjustment Trail)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.stock_movements (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  local_id BIGINT NOT NULL DEFAULT 0,
  product_id TEXT NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
  local_product_id BIGINT NOT NULL DEFAULT 0,
  movement_type TEXT NOT NULL CHECK (movement_type IN ('IN', 'OUT', 'SALE', 'ADJUSTMENT', 'RETURN')),
  quantity DOUBLE PRECISION NOT NULL CHECK (quantity > 0),
  unit_cost DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (unit_cost >= 0),
  reference_id TEXT NOT NULL DEFAULT '',
  notes TEXT NOT NULL DEFAULT '',
  created_by UUID DEFAULT auth.uid(),
  created_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

CREATE INDEX IF NOT EXISTS idx_stock_movements_merchant ON public.stock_movements (merchant_id, created_at DESC);

-- ============================================================================
-- TABLE 11: subscription_plans (Admin Managed + AAL2 Write)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.subscription_plans (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL CHECK (char_length(name) > 0),
  price DOUBLE PRECISION NOT NULL CHECK (price >= 0),
  duration_days INTEGER NOT NULL CHECK (duration_days > 0),
  badge TEXT NOT NULL DEFAULT 'POPULAR',
  description TEXT NOT NULL DEFAULT '',
  features JSONB NOT NULL DEFAULT '[]'::jsonb,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

-- ============================================================================
-- TABLE 12: referral_schemes (Admin Managed + AAL2 Write)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.referral_schemes (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL CHECK (char_length(title) > 0),
  target_referrals INTEGER NOT NULL CHECK (target_referrals > 0),
  reward_days INTEGER NOT NULL CHECK (reward_days > 0),
  reward_description TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

-- ============================================================================
-- TABLE 13: platform_settings (NO Direct Client Access; Server Endpoint Only)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.platform_settings (
  setting_key TEXT PRIMARY KEY,
  sbi_account TEXT NOT NULL DEFAULT '',
  sbi_ifsc TEXT NOT NULL DEFAULT '',
  sbi_branch TEXT NOT NULL DEFAULT '',
  maintenance_mode BOOLEAN NOT NULL DEFAULT FALSE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

ALTER TABLE public.platform_settings ADD COLUMN IF NOT EXISTS maintenance_mode BOOLEAN NOT NULL DEFAULT FALSE;

INSERT INTO public.platform_settings (setting_key, sbi_account, sbi_ifsc, sbi_branch, updated_at)
VALUES ('sbi_settlement', '3211187661', 'SBIN0001824', 'અમદાવાદ મેઇન બ્રાન્ચ', (extract(epoch from now()) * 1000)::bigint)
ON CONFLICT (setting_key) DO NOTHING;

-- ============================================================================
-- TABLE 14: license_payments_and_keys (NO Direct Client Writes; Edge/RPC Only)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.license_payments_and_keys (
  id TEXT PRIMARY KEY,
  record_type TEXT NOT NULL CHECK (record_type IN ('LICENSE_KEY', 'UTR_PAYMENT')),
  merchant_id TEXT NOT NULL DEFAULT '',
  license_key TEXT NOT NULL DEFAULT '',
  plan_id TEXT NOT NULL DEFAULT '',
  plan_name TEXT NOT NULL DEFAULT '',
  amount DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (amount >= 0),
  duration_days INTEGER NOT NULL DEFAULT 30 CHECK (duration_days > 0),
  utr_number TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('GENERATED', 'REDEEMED', 'SUBMITTED', 'VERIFIED', 'REVOKED')),
  redeemed_by_merchant_id TEXT NOT NULL DEFAULT '',
  submitted_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
  verified_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
  created_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

ALTER TABLE public.license_payments_and_keys ADD COLUMN IF NOT EXISTS submitted_by UUID REFERENCES auth.users(id) ON DELETE SET NULL;
ALTER TABLE public.license_payments_and_keys ADD COLUMN IF NOT EXISTS verified_by UUID REFERENCES auth.users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_license_payments_merchant ON public.license_payments_and_keys (merchant_id, created_at DESC);

-- ============================================================================
-- TABLE 15: audit_logs (Append-Only Redacted Server Audit Trail)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.audit_logs (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_uid UUID,
  merchant_id TEXT NOT NULL DEFAULT '',
  action TEXT NOT NULL,
  target_table TEXT NOT NULL,
  target_id TEXT NOT NULL DEFAULT '',
  before_data JSONB,
  after_data JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_merchant ON public.audit_logs (merchant_id, created_at DESC);

-- ============================================================================
-- AUTHORIZATION HELPER FUNCTIONS (JWT auth.uid(), Membership, RBAC, AAL2)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.is_aal2()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
AS $$
  SELECT COALESCE((auth.jwt() ->> 'aal') = 'aal2', FALSE);
$$;

CREATE OR REPLACE FUNCTION public.is_platform_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT auth.uid() IS NOT NULL AND EXISTS (
    SELECT 1
    FROM public.platform_admins pa
    WHERE pa.auth_user_id = auth.uid()
      AND pa.is_active = TRUE
  );
$$;

CREATE OR REPLACE FUNCTION public.platform_admin_role()
RETURNS TEXT
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT COALESCE(
    (SELECT pa.role
     FROM public.platform_admins pa
     WHERE pa.auth_user_id = auth.uid()
       AND pa.is_active = TRUE
     LIMIT 1),
    'NONE'
  );
$$;

CREATE OR REPLACE FUNCTION public.is_merchant_member(target_merchant_id TEXT)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT auth.uid() IS NOT NULL AND EXISTS (
    SELECT 1
    FROM public.merchant_users mu
    WHERE mu.merchant_id = target_merchant_id
      AND mu.auth_user_id = auth.uid()
      AND mu.is_active = TRUE
  );
$$;

CREATE OR REPLACE FUNCTION public.is_merchant_owner(target_merchant_id TEXT)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT auth.uid() IS NOT NULL AND EXISTS (
    SELECT 1
    FROM public.merchant_users mu
    WHERE mu.merchant_id = target_merchant_id
      AND mu.auth_user_id = auth.uid()
      AND mu.is_active = TRUE
      AND mu.role = 'OWNER'
  );
$$;

CREATE OR REPLACE FUNCTION public.has_merchant_permission(target_merchant_id TEXT, perm_key TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  member_role TEXT;
  member_perms JSONB;
BEGIN
  IF auth.uid() IS NULL THEN
    RETURN FALSE;
  END IF;

  SELECT mu.role, mu.permissions
    INTO member_role, member_perms
  FROM public.merchant_users mu
  WHERE mu.merchant_id = target_merchant_id
    AND mu.auth_user_id = auth.uid()
    AND mu.is_active = TRUE
  LIMIT 1;

  IF member_role IS NULL THEN
    RETURN FALSE;
  END IF;

  IF member_role = 'OWNER' THEN
    RETURN TRUE;
  END IF;

  -- Explicit JSON override wins if present
  IF member_perms ? perm_key THEN
    RETURN COALESCE((member_perms ->> perm_key)::boolean, FALSE);
  END IF;

  -- Canonical default role matrix
  IF member_role = 'MANAGER' THEN
    RETURN perm_key IN (
      'products_create', 'products_update', 'products_delete',
      'stock_manage', 'transactions_create', 'transactions_view',
      'customers_manage', 'suppliers_manage', 'reports_view', 'billing_manage'
    );
  ELSIF member_role = 'CASHIER' THEN
    RETURN perm_key IN (
      'transactions_create', 'transactions_view', 'customers_manage', 'reports_view'
    );
  ELSIF member_role = 'STAFF' THEN
    RETURN perm_key IN (
      'stock_manage', 'products_update', 'transactions_view'
    );
  END IF;

  RETURN FALSE;
END;
$$;

-- ============================================================================
-- AUDIT REDACTION HELPER & APPEND-ONLY AUDIT LOG FUNCTION
-- ============================================================================
CREATE OR REPLACE FUNCTION public.redact_audit_json(payload JSONB)
RETURNS JSONB
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
  secret_keys TEXT[] := ARRAY[
    'security_pin_hash', 'pin', 'password', 'license_key', 'utr_number',
    'sbi_account', 'access_token', 'refresh_token', 'token', 'secret',
    'service_role', 'apikey'
  ];
  k TEXT;
  result JSONB := payload;
BEGIN
  IF result IS NULL THEN
    RETURN NULL;
  END IF;
  FOREACH k IN ARRAY secret_keys LOOP
    IF result ? k AND NULLIF(result ->> k, '') IS NOT NULL THEN
      result := jsonb_set(result, ARRAY[k], '"***REDACTED***"'::jsonb, TRUE);
    END IF;
  END LOOP;
  RETURN result;
END;
$$;

CREATE OR REPLACE FUNCTION public.write_redacted_audit_log(
  p_merchant_id TEXT,
  p_action TEXT,
  p_target_table TEXT,
  p_target_id TEXT,
  p_before JSONB,
  p_after JSONB
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  INSERT INTO public.audit_logs (
    actor_uid, merchant_id, action, target_table, target_id, before_data, after_data
  ) VALUES (
    auth.uid(),
    COALESCE(p_merchant_id, ''),
    p_action,
    p_target_table,
    COALESCE(p_target_id, ''),
    public.redact_audit_json(p_before),
    public.redact_audit_json(p_after)
  );
END;
$$;

-- ============================================================================
-- INTEGRITY TRIGGERS (Prevent System Field Tampering, Cross-Merchant Stock Leak, Audit)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.guard_merchant_system_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  -- Allow privileged server routines (postgres/service_role) or verified SUPER_ADMIN/ADMIN at AAL2
  IF current_user IN ('postgres', 'supabase_admin', 'service_role')
     OR current_setting('app.trusted_server_mutation', TRUE) = 'on' THEN
    RETURN NEW;
  END IF;

  IF (NEW.active_plan IS DISTINCT FROM OLD.active_plan
      OR NEW.days_remaining IS DISTINCT FROM OLD.days_remaining
      OR NEW.is_trial_active IS DISTINCT FROM OLD.is_trial_active
      OR NEW.status IS DISTINCT FROM OLD.status
      OR NEW.expiry IS DISTINCT FROM OLD.expiry
      OR NEW.referral_count IS DISTINCT FROM OLD.referral_count
      OR NEW.is_registered IS DISTINCT FROM OLD.is_registered) THEN
    IF NOT (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')) THEN
      RAISE EXCEPTION 'Forbidden: subscription/system fields require server RPC with AAL2 verification';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_merchant_system_fields ON public.merchants;
CREATE TRIGGER trg_guard_merchant_system_fields
  BEFORE UPDATE ON public.merchants
  FOR EACH ROW EXECUTE FUNCTION public.guard_merchant_system_fields();

-- Trigger ensuring stock_movements.product_id belongs to stock_movements.merchant_id
CREATE OR REPLACE FUNCTION public.validate_stock_movement_integrity()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  prod_merchant TEXT;
BEGIN
  SELECT p.merchant_id INTO prod_merchant
  FROM public.products p
  WHERE p.id = NEW.product_id;

  IF prod_merchant IS NULL THEN
    RAISE EXCEPTION 'Invalid product_id for stock movement';
  END IF;
  IF prod_merchant <> NEW.merchant_id THEN
    RAISE EXCEPTION 'Cross-tenant stock movement denied: product belongs to another merchant';
  END IF;
  NEW.created_by := COALESCE(auth.uid(), NEW.created_by);
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_validate_stock_movement ON public.stock_movements;
CREATE TRIGGER trg_validate_stock_movement
  BEFORE INSERT OR UPDATE ON public.stock_movements
  FOR EACH ROW EXECUTE FUNCTION public.validate_stock_movement_integrity();

-- Trigger ensuring transaction customer_id/supplier_id belong to same merchant_id
CREATE OR REPLACE FUNCTION public.validate_transaction_integrity()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  c_merchant TEXT;
  s_merchant TEXT;
BEGIN
  IF NEW.customer_id IS NOT NULL THEN
    SELECT merchant_id INTO c_merchant FROM public.customers WHERE id = NEW.customer_id;
    IF c_merchant IS DISTINCT FROM NEW.merchant_id THEN
      RAISE EXCEPTION 'Cross-tenant customer reference denied';
    END IF;
  END IF;
  IF NEW.supplier_id IS NOT NULL THEN
    SELECT merchant_id INTO s_merchant FROM public.suppliers WHERE id = NEW.supplier_id;
    IF s_merchant IS DISTINCT FROM NEW.merchant_id THEN
      RAISE EXCEPTION 'Cross-tenant supplier reference denied';
    END IF;
  END IF;
  NEW.created_by := COALESCE(auth.uid(), NEW.created_by);
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_validate_transaction_integrity ON public.transactions;
CREATE TRIGGER trg_validate_transaction_integrity
  BEFORE INSERT OR UPDATE ON public.transactions
  FOR EACH ROW EXECUTE FUNCTION public.validate_transaction_integrity();

-- Automatic Redacted Audit Triggers on Critical Tables
CREATE OR REPLACE FUNCTION public.audit_table_change()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_merchant_id TEXT := '';
  v_target_id TEXT := '';
  v_before JSONB := CASE WHEN TG_OP IN ('UPDATE', 'DELETE') THEN to_jsonb(OLD) ELSE NULL END;
  v_after JSONB := CASE WHEN TG_OP IN ('INSERT', 'UPDATE') THEN to_jsonb(NEW) ELSE NULL END;
BEGIN
  v_merchant_id := COALESCE(
    CASE WHEN v_after ? 'merchant_id' THEN v_after ->> 'merchant_id' ELSE NULL END,
    CASE WHEN v_before ? 'merchant_id' THEN v_before ->> 'merchant_id' ELSE NULL END,
    ''
  );
  v_target_id := COALESCE(
    CASE WHEN v_after ? 'id' THEN v_after ->> 'id' WHEN v_after ? 'merchant_id' THEN v_after ->> 'merchant_id' WHEN v_after ? 'auth_user_id' THEN v_after ->> 'auth_user_id' WHEN v_after ? 'setting_key' THEN v_after ->> 'setting_key' ELSE NULL END,
    CASE WHEN v_before ? 'id' THEN v_before ->> 'id' WHEN v_before ? 'merchant_id' THEN v_before ->> 'merchant_id' ELSE '' END
  );
  PERFORM public.write_redacted_audit_log(v_merchant_id, TG_OP, TG_TABLE_NAME, v_target_id, v_before, v_after);
  RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_audit_merchants ON public.merchants;
CREATE TRIGGER trg_audit_merchants AFTER INSERT OR UPDATE OR DELETE ON public.merchants FOR EACH ROW EXECUTE FUNCTION public.audit_table_change();
-- trg_audit_merchant_users removed: atomic_manage_merchant_user_with_audit logs redacted audit entries atomically without duplicates.
DROP TRIGGER IF EXISTS trg_audit_merchant_users ON public.merchant_users;
DROP TRIGGER IF EXISTS trg_audit_platform_admins ON public.platform_admins;
CREATE TRIGGER trg_audit_platform_admins AFTER INSERT OR UPDATE OR DELETE ON public.platform_admins FOR EACH ROW EXECUTE FUNCTION public.audit_table_change();
DROP TRIGGER IF EXISTS trg_audit_platform_settings ON public.platform_settings;
CREATE TRIGGER trg_audit_platform_settings AFTER INSERT OR UPDATE OR DELETE ON public.platform_settings FOR EACH ROW EXECUTE FUNCTION public.audit_table_change();
DROP TRIGGER IF EXISTS trg_audit_license_payments ON public.license_payments_and_keys;
CREATE TRIGGER trg_audit_license_payments AFTER INSERT OR UPDATE OR DELETE ON public.license_payments_and_keys FOR EACH ROW EXECUTE FUNCTION public.audit_table_change();

-- ============================================================================
-- ENABLE ROW LEVEL SECURITY ACROSS ALL 15 TABLES
-- ============================================================================
ALTER TABLE public.merchants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.merchant_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_admins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.merchant_shop_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.suppliers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stock_movements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscription_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.referral_schemes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.platform_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.license_payments_and_keys ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_logs ENABLE ROW LEVEL SECURITY;

-- Table 1: merchants
CREATE POLICY merchants_select_member_or_admin ON public.merchants
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY merchants_insert_authenticated_owner ON public.merchants
  FOR INSERT TO authenticated
  WITH CHECK (owner_auth_user_id = auth.uid());

CREATE POLICY merchants_update_settings_member ON public.merchants
  FOR UPDATE TO authenticated
  USING (
    public.has_merchant_permission(merchant_id, 'settings_manage')
    OR (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  )
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'settings_manage')
    OR (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  );

CREATE POLICY merchants_delete_super_admin_aal2 ON public.merchants
  FOR DELETE TO authenticated
  USING (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() = 'SUPER_ADMIN');

-- Table 2: merchant_users (SELECT only; zero direct INSERT/UPDATE/DELETE)
REVOKE INSERT, UPDATE, DELETE ON TABLE public.merchant_users FROM anon, authenticated;
CREATE POLICY merchant_users_select_own_or_owner ON public.merchant_users
  FOR SELECT TO authenticated
  USING (
    auth_user_id = auth.uid()
    OR public.is_merchant_owner(merchant_id)
    OR public.is_platform_admin()
  );

-- Table 3: platform_admins (Read own row only or SUPER_ADMIN+AAL2; NO direct client writes)
CREATE POLICY platform_admins_select_self_or_super ON public.platform_admins
  FOR SELECT TO authenticated
  USING (
    auth_user_id = auth.uid()
    OR (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() = 'SUPER_ADMIN')
  );

-- Table 4: shop_categories (Active-only public/authenticated read; Admin+AAL2 writes)
CREATE POLICY shop_categories_read_active ON public.shop_categories
  FOR SELECT TO anon, authenticated
  USING (is_active = TRUE OR (public.is_platform_admin() AND public.is_aal2()));

CREATE POLICY shop_categories_admin_write ON public.shop_categories
  FOR ALL TO authenticated
  USING (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  WITH CHECK (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'));

-- Table 5: merchant_shop_categories
CREATE POLICY merchant_shop_cats_select ON public.merchant_shop_categories
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY merchant_shop_cats_write ON public.merchant_shop_categories
  FOR ALL TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'settings_manage') OR public.has_merchant_permission(merchant_id, 'products_create'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'settings_manage') OR public.has_merchant_permission(merchant_id, 'products_create'));

-- Table 6: products (RBAC permission enforced)
CREATE POLICY products_select ON public.products
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY products_insert ON public.products
  FOR INSERT TO authenticated
  WITH CHECK (public.has_merchant_permission(merchant_id, 'products_create'));

CREATE POLICY products_update ON public.products
  FOR UPDATE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'products_update') OR public.has_merchant_permission(merchant_id, 'stock_manage') OR public.has_merchant_permission(merchant_id, 'transactions_create'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'products_update') OR public.has_merchant_permission(merchant_id, 'stock_manage') OR public.has_merchant_permission(merchant_id, 'transactions_create'));

CREATE POLICY products_delete ON public.products
  FOR DELETE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'products_delete'));

-- Table 7: customers
CREATE POLICY customers_select ON public.customers
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY customers_insert ON public.customers
  FOR INSERT TO authenticated
  WITH CHECK (public.has_merchant_permission(merchant_id, 'customers_manage') OR public.has_merchant_permission(merchant_id, 'transactions_create'));

CREATE POLICY customers_update ON public.customers
  FOR UPDATE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'customers_manage'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'customers_manage'));

CREATE POLICY customers_delete ON public.customers
  FOR DELETE TO authenticated
  USING (public.is_merchant_owner(merchant_id));

-- Table 8: suppliers
CREATE POLICY suppliers_select ON public.suppliers
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY suppliers_insert_update ON public.suppliers
  FOR ALL TO authenticated
  USING (
    public.has_merchant_permission(merchant_id, 'suppliers_manage')
    OR public.has_merchant_permission(merchant_id, 'stock_manage')
    OR (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  )
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'suppliers_manage')
    OR public.has_merchant_permission(merchant_id, 'stock_manage')
    OR (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  );

-- Table 9: transactions
CREATE POLICY transactions_select ON public.transactions
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY transactions_insert ON public.transactions
  FOR INSERT TO authenticated
  WITH CHECK (public.has_merchant_permission(merchant_id, 'transactions_create') OR public.has_merchant_permission(merchant_id, 'stock_manage'));

CREATE POLICY transactions_update ON public.transactions
  FOR UPDATE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'transactions_create') OR public.has_merchant_permission(merchant_id, 'stock_manage'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'transactions_create') OR public.has_merchant_permission(merchant_id, 'stock_manage'));

CREATE POLICY transactions_delete_owner ON public.transactions
  FOR DELETE TO authenticated
  USING (public.is_merchant_owner(merchant_id) OR (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() = 'SUPER_ADMIN'));

-- Table 10: stock_movements
CREATE POLICY stock_movements_select ON public.stock_movements
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

CREATE POLICY stock_movements_insert ON public.stock_movements
  FOR INSERT TO authenticated
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'stock_manage')
    OR public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'transactions_create')
  );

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

-- Table 11: subscription_plans (Active-only read; Admin+AAL2 writes)
CREATE POLICY plans_read_active ON public.subscription_plans
  FOR SELECT TO authenticated
  USING (is_active = TRUE OR (public.is_platform_admin() AND public.is_aal2()));

CREATE POLICY plans_write_admin_aal2 ON public.subscription_plans
  FOR ALL TO authenticated
  USING (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  WITH CHECK (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'));

-- Table 12: referral_schemes (Active-only read; Admin+AAL2 writes)
CREATE POLICY referrals_read_active ON public.referral_schemes
  FOR SELECT TO authenticated
  USING (is_active = TRUE OR (public.is_platform_admin() AND public.is_aal2()));

CREATE POLICY referrals_write_admin_aal2 ON public.referral_schemes
  FOR ALL TO authenticated
  USING (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'))
  WITH CHECK (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN'));

-- Table 13: platform_settings (Revoke ALL direct PostgREST access from client roles)
REVOKE ALL ON TABLE public.platform_settings FROM anon, authenticated;

-- Table 14: license_payments_and_keys (Revoke direct table access; use manage_license_payment)
REVOKE ALL ON TABLE public.license_payments_and_keys FROM anon, authenticated;

-- Table 15: audit_logs (Append-only; SELECT allowed only to Owner of own merchant or Admin+AAL2)
REVOKE INSERT, UPDATE, DELETE ON TABLE public.audit_logs FROM anon, authenticated;
CREATE POLICY audit_logs_select_owner_or_admin ON public.audit_logs
  FOR SELECT TO authenticated
  USING (
    (merchant_id <> '' AND public.is_merchant_owner(merchant_id))
    OR (public.is_platform_admin() AND public.is_aal2())
  );

-- ============================================================================
-- SECURED SERVER RPCs (Parity with Supabase Edge Functions)
-- ============================================================================

-- A. Register Workspace Atomically (Server-generated merchant_id; zero client hijack)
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

  -- Generate unique merchant_id strictly server-side; loop until a brand-new row is inserted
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

-- B. Resolve Active Memberships for Current User
CREATE OR REPLACE FUNCTION public.resolve_my_memberships()
RETURNS JSONB
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT COALESCE(jsonb_agg(
    jsonb_build_object(
      'merchant_id', mu.merchant_id,
      'role', mu.role,
      'permissions', mu.permissions,
      'is_active', mu.is_active,
      'full_name', mu.full_name,
      'display_name', mu.full_name,
      'store_name', m.store_name,
      'owner_name', m.owner_name,
      'mobile_number', m.mobile_number,
      'email', m.email,
      'upi_vpa', m.upi_vpa,
      'category', m.category,
      'shop_address', m.shop_address,
      'gst_number', m.gst_number,
      'active_plan', m.active_plan,
      'days_remaining', m.days_remaining,
      'is_trial_active', m.is_trial_active,
      'status', m.status,
      'active_language', m.active_language,
      'soundbox_language', m.soundbox_language,
      'soundbox_enabled', m.soundbox_enabled,
      'referral_code', m.referral_code,
      'referral_count', m.referral_count
    )
  ), '[]'::jsonb)
  FROM public.merchant_users mu
  JOIN public.merchants m ON m.merchant_id = mu.merchant_id
  WHERE mu.auth_user_id = auth.uid()
    AND mu.is_active = TRUE;
$$;

-- C. Resolve Platform Admin & Current JWT AAL Status
CREATE OR REPLACE FUNCTION public.resolve_my_platform_admin()
RETURNS JSONB
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT jsonb_build_object(
    'is_platform_admin', public.is_platform_admin(),
    'role', public.platform_admin_role(),
    'aal', COALESCE(auth.jwt() ->> 'aal', 'aal1'),
    'is_aal2', public.is_aal2()
  );
$$;

-- D. Retire legacy manage_merchant_user() RPC & provide atomic_manage_merchant_user_with_audit() (service_role only)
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
      merchant_id, auth_user_id, role, permissions, full_name, is_active
    ) VALUES (
      p_merchant_id, p_target_auth_uid, v_role, COALESCE(p_permissions, '{}'::jsonb), COALESCE(p_full_name, ''), p_is_active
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
    actor_uid, merchant_id, action, target_table, target_id, before_data, after_data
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

-- E. manage_platform_settings (Authenticated read of safe fields; Admin+AAL2 update)
CREATE OR REPLACE FUNCTION public.manage_platform_settings(
  p_action TEXT DEFAULT 'GET',
  p_sbi_account TEXT DEFAULT '',
  p_sbi_ifsc TEXT DEFAULT '',
  p_sbi_branch TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_row public.platform_settings%ROWTYPE;
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'Unauthorized';
  END IF;

  IF p_action = 'UPDATE' THEN
    IF NOT (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')) THEN
      RAISE EXCEPTION 'Forbidden: Super Admin with MFA AAL2 required to update platform settings';
    END IF;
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

-- F. manage_merchant_subscription (Server-only updates to plan/trial/status/expiry/referrals)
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

-- G. manage_license_payment (Submit UTR, Generate Key [Admin+AAL2], Redeem Key Atomically)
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
SET search_path = public
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_key TEXT;
  v_rec public.license_payments_and_keys%ROWTYPE;
  v_new_days INTEGER;
  v_now BIGINT := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;
  PERFORM set_config('app.trusted_server_mutation', 'on', TRUE);

  IF p_action = 'SUBMIT_UTR' THEN
    IF NOT public.has_merchant_permission(p_merchant_id, 'billing_manage') THEN
      RAISE EXCEPTION 'Forbidden: billing_manage permission required';
    END IF;
    IF char_length(trim(p_utr_number)) < 6 THEN
      RAISE EXCEPTION 'Valid UTR reference required';
    END IF;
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

  ELSIF p_action = 'GENERATE_KEY' THEN
    IF NOT (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')) THEN
      RAISE EXCEPTION 'Forbidden: Admin + MFA AAL2 required to generate license keys';
    END IF;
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

  ELSIF p_action = 'REDEEM_KEY' THEN
    IF NOT public.has_merchant_permission(p_merchant_id, 'billing_manage') THEN
      RAISE EXCEPTION 'Forbidden: billing_manage permission required';
    END IF;
    SELECT * INTO v_rec
    FROM public.license_payments_and_keys
    WHERE record_type = 'LICENSE_KEY'
      AND license_key = upper(trim(p_license_key))
      AND status = 'GENERATED'
    FOR UPDATE;

    IF v_rec.id IS NULL THEN
      RAISE EXCEPTION 'Invalid or already redeemed license key';
    END IF;
    IF v_rec.merchant_id <> '' AND v_rec.merchant_id <> p_merchant_id THEN
      RAISE EXCEPTION 'License key belongs to another merchant';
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

  ELSIF p_action = 'VERIFY_UTR' THEN
    IF NOT (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')) THEN
      RAISE EXCEPTION 'Forbidden: Admin + MFA AAL2 required to verify UTR payments';
    END IF;
    UPDATE public.license_payments_and_keys
    SET status = 'VERIFIED', verified_by = v_uid, updated_at = v_now
    WHERE id = p_license_key AND record_type = 'UTR_PAYMENT';
    RETURN jsonb_build_object('ok', TRUE, 'status', 'VERIFIED');
  END IF;

  RAISE EXCEPTION 'Unsupported action: %', p_action;
END;
$$;

-- H. manage_platform_admin (SUPER_ADMIN + AAL2 Only)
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
SET search_path = public
AS $$
BEGIN
  IF NOT (public.is_platform_admin() AND public.is_aal2() AND public.platform_admin_role() = 'SUPER_ADMIN') THEN
    RAISE EXCEPTION 'Forbidden: SUPER_ADMIN with MFA AAL2 required';
  END IF;
  IF p_role NOT IN ('SUPER_ADMIN', 'ADMIN', 'SUPPORT') THEN
    RAISE EXCEPTION 'Invalid platform admin role';
  END IF;
  IF p_action = 'UPSERT' THEN
    INSERT INTO public.platform_admins (auth_user_id, role, display_name, email, is_active, updated_at)
    VALUES (p_target_auth_uid, p_role, COALESCE(p_display_name, ''), COALESCE(p_email, ''), COALESCE(p_is_active, TRUE), (extract(epoch from now()) * 1000)::bigint)
    ON CONFLICT (auth_user_id) DO UPDATE SET
      role = EXCLUDED.role,
      is_active = EXCLUDED.is_active,
      display_name = CASE WHEN EXCLUDED.display_name <> '' THEN EXCLUDED.display_name ELSE public.platform_admins.display_name END,
      updated_at = (extract(epoch from now()) * 1000)::bigint;
    RETURN jsonb_build_object('ok', TRUE, 'role', p_role);
  END IF;
  RAISE EXCEPTION 'Unsupported action: %', p_action;
END;
$$;

-- Grant execute permissions strictly to authenticated users (functions enforce internal RBAC + AAL2)
GRANT EXECUTE ON FUNCTION public.register_merchant_workspace TO authenticated;
GRANT EXECUTE ON FUNCTION public.resolve_my_memberships TO authenticated;
GRANT EXECUTE ON FUNCTION public.resolve_my_platform_admin TO authenticated;
REVOKE ALL ON FUNCTION public.atomic_manage_merchant_user_with_audit(
  UUID, TEXT, TEXT, UUID, TEXT, JSONB, TEXT, BOOLEAN, BOOLEAN
) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.atomic_manage_merchant_user_with_audit(
  UUID, TEXT, TEXT, UUID, TEXT, JSONB, TEXT, BOOLEAN, BOOLEAN
) TO service_role;
GRANT EXECUTE ON FUNCTION public.manage_platform_settings TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_merchant_subscription TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_license_payment TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_platform_admin TO authenticated;

-- ============================================================================
-- TABLES 16-19 & RPC I: Custom Catalog Sync, GST Tax Sync & reserve_next_invoice_number
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.merchant_custom_catalog_items (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  item_id TEXT NOT NULL,
  name_gu TEXT NOT NULL CHECK (char_length(trim(name_gu)) > 0),
  name_en TEXT NOT NULL DEFAULT '',
  category TEXT NOT NULL DEFAULT '',
  sell_price DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (sell_price >= 0),
  cost_price DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (cost_price >= 0),
  unit TEXT NOT NULL DEFAULT 'નંગ (Pcs)',
  default_stock DOUBLE PRECISION NOT NULL DEFAULT 10 CHECK (default_stock >= 0),
  min_stock_alert DOUBLE PRECISION NOT NULL DEFAULT 5 CHECK (min_stock_alert >= 0),
  is_custom BOOLEAN NOT NULL DEFAULT TRUE,
  gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (gst_percent >= 0 AND gst_percent <= 100),
  tax_included BOOLEAN NOT NULL DEFAULT TRUE,
  hsn_code TEXT NOT NULL DEFAULT '',
  secondary_unit TEXT NOT NULL DEFAULT '',
  conversion_rate DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (conversion_rate > 0),
  opening_stock_date_millis BIGINT NOT NULL DEFAULT 0,
  photo_uri TEXT NOT NULL DEFAULT '',
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);
CREATE INDEX IF NOT EXISTS idx_custom_catalog_merchant ON public.merchant_custom_catalog_items (merchant_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS public.merchant_tax_configs (
  merchant_id TEXT PRIMARY KEY REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  is_gst_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  default_gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (default_gst_percent >= 0 AND default_gst_percent <= 100),
  default_tax_included BOOLEAN NOT NULL DEFAULT TRUE,
  supply_type TEXT NOT NULL DEFAULT 'INTRA_STATE' CHECK (supply_type IN ('INTRA_STATE', 'INTER_STATE')),
  apply_default_gst_to_all_items BOOLEAN NOT NULL DEFAULT FALSE,
  invoice_prefix TEXT NOT NULL DEFAULT 'INV' CHECK (char_length(trim(invoice_prefix)) > 0),
  next_invoice_number INTEGER NOT NULL DEFAULT 1 CHECK (next_invoice_number >= 1),
  default_invoice_template TEXT NOT NULL DEFAULT 'PREMIUM' CHECK (default_invoice_template IN ('PREMIUM', 'THERMAL', 'BASIC')),
  invoice_theme_color_hex BIGINT NOT NULL DEFAULT 4280110808,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

CREATE TABLE IF NOT EXISTS public.product_tax_meta (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  item_key TEXT NOT NULL,
  local_product_id BIGINT NOT NULL DEFAULT 0,
  gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (gst_percent >= 0 AND gst_percent <= 100),
  tax_included BOOLEAN NOT NULL DEFAULT TRUE,
  hsn_code TEXT NOT NULL DEFAULT '',
  primary_unit TEXT NOT NULL DEFAULT 'નંગ (Pcs)',
  secondary_unit TEXT NOT NULL DEFAULT '',
  conversion_rate DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (conversion_rate > 0),
  opening_stock_date_millis BIGINT NOT NULL DEFAULT 0,
  photo_uri TEXT NOT NULL DEFAULT '',
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);
CREATE INDEX IF NOT EXISTS idx_product_tax_meta_merchant ON public.product_tax_meta (merchant_id, local_product_id);

CREATE TABLE IF NOT EXISTS public.transaction_tax_records (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  tx_key TEXT NOT NULL,
  local_tx_id BIGINT NOT NULL DEFAULT 0,
  invoice_number TEXT NOT NULL DEFAULT '',
  customer_gstin TEXT NOT NULL DEFAULT '',
  taxable_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
  cgst_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
  sgst_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
  igst_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
  total_gst_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
  gst_rate_summary TEXT NOT NULL DEFAULT '',
  is_inter_state BOOLEAN NOT NULL DEFAULT FALSE,
  item_lines JSONB NOT NULL DEFAULT '[]'::jsonb,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);
CREATE INDEX IF NOT EXISTS idx_tx_tax_records_merchant ON public.transaction_tax_records (merchant_id, updated_at DESC);

ALTER TABLE public.merchant_custom_catalog_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.merchant_tax_configs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.product_tax_meta ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transaction_tax_records ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS custom_catalog_select ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_select ON public.merchant_custom_catalog_items FOR SELECT TO authenticated USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());
DROP POLICY IF EXISTS custom_catalog_insert ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_insert ON public.merchant_custom_catalog_items FOR INSERT TO authenticated WITH CHECK (public.has_merchant_permission(merchant_id, 'products_create'));
DROP POLICY IF EXISTS custom_catalog_update ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_update ON public.merchant_custom_catalog_items FOR UPDATE TO authenticated USING (public.has_merchant_permission(merchant_id, 'products_update') OR public.has_merchant_permission(merchant_id, 'products_create')) WITH CHECK (public.has_merchant_permission(merchant_id, 'products_update') OR public.has_merchant_permission(merchant_id, 'products_create'));
DROP POLICY IF EXISTS custom_catalog_delete ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_delete ON public.merchant_custom_catalog_items FOR DELETE TO authenticated USING (public.has_merchant_permission(merchant_id, 'products_delete'));

DROP POLICY IF EXISTS merchant_tax_configs_select ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_select ON public.merchant_tax_configs FOR SELECT TO authenticated USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());
DROP POLICY IF EXISTS merchant_tax_configs_insert ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_insert ON public.merchant_tax_configs FOR INSERT TO authenticated WITH CHECK (public.has_merchant_permission(merchant_id, 'settings_manage'));
DROP POLICY IF EXISTS merchant_tax_configs_update ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_update ON public.merchant_tax_configs FOR UPDATE TO authenticated USING (public.has_merchant_permission(merchant_id, 'settings_manage')) WITH CHECK (public.has_merchant_permission(merchant_id, 'settings_manage'));
DROP POLICY IF EXISTS merchant_tax_configs_delete ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_delete ON public.merchant_tax_configs FOR DELETE TO authenticated USING (public.is_merchant_owner(merchant_id));

DROP POLICY IF EXISTS product_tax_meta_select ON public.product_tax_meta;
CREATE POLICY product_tax_meta_select ON public.product_tax_meta FOR SELECT TO authenticated USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());
DROP POLICY IF EXISTS product_tax_meta_insert ON public.product_tax_meta;
CREATE POLICY product_tax_meta_insert ON public.product_tax_meta FOR INSERT TO authenticated WITH CHECK (public.has_merchant_permission(merchant_id, 'products_create') OR public.has_merchant_permission(merchant_id, 'products_update'));
DROP POLICY IF EXISTS product_tax_meta_update ON public.product_tax_meta;
CREATE POLICY product_tax_meta_update ON public.product_tax_meta FOR UPDATE TO authenticated USING (public.has_merchant_permission(merchant_id, 'products_update') OR public.has_merchant_permission(merchant_id, 'products_create')) WITH CHECK (public.has_merchant_permission(merchant_id, 'products_update') OR public.has_merchant_permission(merchant_id, 'products_create'));
DROP POLICY IF EXISTS product_tax_meta_delete ON public.product_tax_meta;
CREATE POLICY product_tax_meta_delete ON public.product_tax_meta FOR DELETE TO authenticated USING (public.has_merchant_permission(merchant_id, 'products_delete'));

DROP POLICY IF EXISTS tx_tax_records_select ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_select ON public.transaction_tax_records FOR SELECT TO authenticated USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());
DROP POLICY IF EXISTS tx_tax_records_insert ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_insert ON public.transaction_tax_records FOR INSERT TO authenticated WITH CHECK (public.has_merchant_permission(merchant_id, 'transactions_create'));
DROP POLICY IF EXISTS tx_tax_records_update ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_update ON public.transaction_tax_records FOR UPDATE TO authenticated USING (public.has_merchant_permission(merchant_id, 'transactions_create')) WITH CHECK (public.has_merchant_permission(merchant_id, 'transactions_create'));
DROP POLICY IF EXISTS tx_tax_records_delete ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_delete ON public.transaction_tax_records FOR DELETE TO authenticated USING (public.is_merchant_owner(merchant_id));

CREATE OR REPLACE FUNCTION public.reserve_next_invoice_number(
  p_merchant_id TEXT,
  p_prefix TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_merchant_id TEXT := trim(COALESCE(p_merchant_id, ''));
  v_clean_prefix TEXT := NULLIF(trim(COALESCE(p_prefix, '')), '');
  v_cfg public.merchant_tax_configs%ROWTYPE;
  v_allocated INTEGER;
  v_resolved_prefix TEXT;
  v_now BIGINT := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Unauthorized: valid JWT required' USING ERRCODE = '28000';
  END IF;
  IF char_length(v_merchant_id) = 0 THEN
    RAISE EXCEPTION 'Validation error: merchant_id is required' USING ERRCODE = '22023';
  END IF;
  IF NOT public.has_merchant_permission(v_merchant_id, 'transactions_create') THEN
    RAISE EXCEPTION 'Forbidden: transactions_create permission required' USING ERRCODE = '42501';
  END IF;

  INSERT INTO public.merchant_tax_configs (merchant_id, invoice_prefix, next_invoice_number, updated_at)
  VALUES (v_merchant_id, COALESCE(v_clean_prefix, 'INV'), 1, v_now)
  ON CONFLICT (merchant_id) DO NOTHING;

  SELECT * INTO v_cfg FROM public.merchant_tax_configs WHERE merchant_id = v_merchant_id FOR UPDATE;
  v_allocated := GREATEST(1, COALESCE(v_cfg.next_invoice_number, 1));
  v_resolved_prefix := COALESCE(v_clean_prefix, NULLIF(trim(v_cfg.invoice_prefix), ''), 'INV');

  UPDATE public.merchant_tax_configs
  SET next_invoice_number = v_allocated + 1, invoice_prefix = v_resolved_prefix, updated_at = v_now
  WHERE merchant_id = v_merchant_id;

  RETURN jsonb_build_object(
    'ok', TRUE,
    'merchant_id', v_merchant_id,
    'invoice_prefix', v_resolved_prefix,
    'allocated_number', v_allocated,
    'next_invoice_number', v_allocated + 1,
    'invoice_number', v_resolved_prefix || '-' || v_allocated::text
  );
END;
$$;

GRANT EXECUTE ON FUNCTION public.reserve_next_invoice_number(TEXT, TEXT) TO authenticated;

-- Seed baseline active subscription plans & referral schemes if empty
INSERT INTO public.subscription_plans (id, name, price, duration_days, badge, description, features, is_active) VALUES
  ('PLAN-TRIAL', '7-Day Free Trial', 0, 7, 'FREE', 'Free setup for all new merchants', '["Unlimited UPI QR Payments","Live Audio Soundbox","Full POS Billing & Stock","Daily Ledger Reports"]'::jsonb, TRUE),
  ('PLAN-1M', '1 Month Starter Pro', 199, 30, 'BUDGET', 'Ideal for small shops & daily counters', '["30 Days Full Pro Access","Unlimited Audio Soundbox","Auto Backup & Ledger Data","Priority Support"]'::jsonb, TRUE),
  ('PLAN-3M', '3 Months Smart Business', 499, 90, 'POPULAR', 'Most popular value business plan', '["90 Days Unlimited Access","SBI Instant Settlement Tracking","Multi-User Staff Support","Daily Report"]'::jsonb, TRUE),
  ('PLAN-1Y', '1 Year Premium Super Pro', 1499, 365, 'BEST VALUE', 'Worry-free full year merchant license', '["365 Days License Validity","Official Merchant Verification","Priority Support","Cloud Backup"]'::jsonb, TRUE),
  ('PLAN-LIFE', 'Lifetime Enterprise VIP', 3999, 3650, 'VIP LIFETIME', 'Never renew again', '["10 Years Lifetime License","All Future Updates Free","Zero Transaction Fees","Priority Service"]'::jsonb, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.referral_schemes (id, title, target_referrals, reward_days, reward_description, is_active) VALUES
  ('REF-1', '3 Merchant Referrals = 1 Month Free', 3, 30, 'Refer 3 merchant friends and unlock 1 month Pro free', TRUE),
  ('REF-2', '5 Merchant Referrals = 90 Days Free', 5, 90, 'Refer 5 shopkeepers to MyPay and get 3 months free', TRUE),
  ('REF-3', '10 Merchant Referrals = 1 Year Free', 10, 365, 'Refer 10 merchants and enjoy 1 full year completely free', TRUE)
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- ROLLOUT & ROLLBACK NOTES (Item 42)
-- Rollout Order:
--   1. Back up existing production Supabase database (pg_dump / snapshot).
--   2. Run this script in Supabase SQL Editor.
--   3. Deploy Edge Functions (`supabase functions deploy manage_merchant_user manage_merchant_subscription manage_platform_settings manage_license_payment manage_platform_admin`).
--   4. Insert your initial SUPER_ADMIN row manually via SQL Editor after creating Auth user & enrolling TOTP MFA:
--      INSERT INTO public.platform_admins (auth_user_id, role, display_name, email, is_active)
--      VALUES ('<YOUR_AUTH_USER_UUID>', 'SUPER_ADMIN', 'Owner Admin', 'admin@yourdomain.com', TRUE);
--   5. Roll out updated Android APK (with Supabase Auth JWT & zero x-merchant-id headers).
-- Rollback Trigger:
--   If severe regression occurs during staged rollout, temporarily restore snapshot or inspect
--   `audit_logs` before reverting RLS policies; never re-enable unauthenticated header spoofing in prod.
-- ============================================================================
