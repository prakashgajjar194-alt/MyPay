-- ============================================================================
-- Migration: 20261119_catalog_gst_invoice_rpc.sql
-- Adds:
--   1. public.merchant_custom_catalog_items (Custom Catalog Cloud Sync)
--   2. public.merchant_tax_configs          (Store GST & Invoice Config Sync)
--   3. public.product_tax_meta              (Product GST, HSN, Units & Photo Sync)
--   4. public.transaction_tax_records       (Transaction Tax & Invoice Details Sync)
--   5. public.reserve_next_invoice_number() (Atomic Server-Side Unique Invoice RPC)
--   6. Strict Multi-Tenant RLS Policies (Owner, Manager, Cashier, Staff RBAC)
-- ============================================================================

-- TABLE 16: merchant_custom_catalog_items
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

CREATE INDEX IF NOT EXISTS idx_custom_catalog_merchant
  ON public.merchant_custom_catalog_items (merchant_id, updated_at DESC);

-- TABLE 17: merchant_tax_configs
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

-- TABLE 18: product_tax_meta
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

CREATE INDEX IF NOT EXISTS idx_product_tax_meta_merchant
  ON public.product_tax_meta (merchant_id, local_product_id);

-- TABLE 19: transaction_tax_records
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

CREATE INDEX IF NOT EXISTS idx_tx_tax_records_merchant
  ON public.transaction_tax_records (merchant_id, updated_at DESC);

-- Enable RLS
ALTER TABLE public.merchant_custom_catalog_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.merchant_tax_configs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.product_tax_meta ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.transaction_tax_records ENABLE ROW LEVEL SECURITY;

-- RLS: merchant_custom_catalog_items
DROP POLICY IF EXISTS custom_catalog_select ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_select ON public.merchant_custom_catalog_items
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

DROP POLICY IF EXISTS custom_catalog_insert ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_insert ON public.merchant_custom_catalog_items
  FOR INSERT TO authenticated
  WITH CHECK (public.has_merchant_permission(merchant_id, 'products_create'));

DROP POLICY IF EXISTS custom_catalog_update ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_update ON public.merchant_custom_catalog_items
  FOR UPDATE TO authenticated
  USING (
    public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'products_create')
  )
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'products_create')
  );

DROP POLICY IF EXISTS custom_catalog_delete ON public.merchant_custom_catalog_items;
CREATE POLICY custom_catalog_delete ON public.merchant_custom_catalog_items
  FOR DELETE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'products_delete'));

-- RLS: merchant_tax_configs (Owner / settings_manage only for writes; all active members can read)
DROP POLICY IF EXISTS merchant_tax_configs_select ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_select ON public.merchant_tax_configs
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

DROP POLICY IF EXISTS merchant_tax_configs_insert ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_insert ON public.merchant_tax_configs
  FOR INSERT TO authenticated
  WITH CHECK (public.has_merchant_permission(merchant_id, 'settings_manage'));

DROP POLICY IF EXISTS merchant_tax_configs_update ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_update ON public.merchant_tax_configs
  FOR UPDATE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'settings_manage'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'settings_manage'));

DROP POLICY IF EXISTS merchant_tax_configs_delete ON public.merchant_tax_configs;
CREATE POLICY merchant_tax_configs_delete ON public.merchant_tax_configs
  FOR DELETE TO authenticated
  USING (public.is_merchant_owner(merchant_id));

-- RLS: product_tax_meta
DROP POLICY IF EXISTS product_tax_meta_select ON public.product_tax_meta;
CREATE POLICY product_tax_meta_select ON public.product_tax_meta
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

DROP POLICY IF EXISTS product_tax_meta_insert ON public.product_tax_meta;
CREATE POLICY product_tax_meta_insert ON public.product_tax_meta
  FOR INSERT TO authenticated
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'products_create')
    OR public.has_merchant_permission(merchant_id, 'products_update')
  );

DROP POLICY IF EXISTS product_tax_meta_update ON public.product_tax_meta;
CREATE POLICY product_tax_meta_update ON public.product_tax_meta
  FOR UPDATE TO authenticated
  USING (
    public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'products_create')
  )
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'products_update')
    OR public.has_merchant_permission(merchant_id, 'products_create')
  );

DROP POLICY IF EXISTS product_tax_meta_delete ON public.product_tax_meta;
CREATE POLICY product_tax_meta_delete ON public.product_tax_meta
  FOR DELETE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'products_delete'));

-- RLS: transaction_tax_records
DROP POLICY IF EXISTS tx_tax_records_select ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_select ON public.transaction_tax_records
  FOR SELECT TO authenticated
  USING (public.is_merchant_member(merchant_id) OR public.is_platform_admin());

DROP POLICY IF EXISTS tx_tax_records_insert ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_insert ON public.transaction_tax_records
  FOR INSERT TO authenticated
  WITH CHECK (public.has_merchant_permission(merchant_id, 'transactions_create'));

DROP POLICY IF EXISTS tx_tax_records_update ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_update ON public.transaction_tax_records
  FOR UPDATE TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'transactions_create'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'transactions_create'));

DROP POLICY IF EXISTS tx_tax_records_delete ON public.transaction_tax_records;
CREATE POLICY tx_tax_records_delete ON public.transaction_tax_records
  FOR DELETE TO authenticated
  USING (public.is_merchant_owner(merchant_id));

-- Atomic Server-Side Invoice Number Allocation RPC (Multi-Device Collision-Free)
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
    RAISE EXCEPTION 'Unauthorized: valid JWT required'
      USING ERRCODE = '28000';
  END IF;
  IF char_length(v_merchant_id) = 0 THEN
    RAISE EXCEPTION 'Validation error: merchant_id is required'
      USING ERRCODE = '22023';
  END IF;
  IF NOT public.has_merchant_permission(v_merchant_id, 'transactions_create') THEN
    RAISE EXCEPTION 'Forbidden: transactions_create permission required'
      USING ERRCODE = '42501';
  END IF;

  INSERT INTO public.merchant_tax_configs (
    merchant_id, invoice_prefix, next_invoice_number, updated_at
  ) VALUES (
    v_merchant_id, COALESCE(v_clean_prefix, 'INV'), 1, v_now
  )
  ON CONFLICT (merchant_id) DO NOTHING;

  SELECT * INTO v_cfg
  FROM public.merchant_tax_configs
  WHERE merchant_id = v_merchant_id
  FOR UPDATE;

  IF v_cfg.merchant_id IS NULL THEN
    RAISE EXCEPTION 'Merchant tax config not found'
      USING ERRCODE = 'P0002';
  END IF;

  v_allocated := GREATEST(1, COALESCE(v_cfg.next_invoice_number, 1));
  v_resolved_prefix := COALESCE(v_clean_prefix, NULLIF(trim(v_cfg.invoice_prefix), ''), 'INV');

  UPDATE public.merchant_tax_configs
  SET next_invoice_number = v_allocated + 1,
      invoice_prefix = v_resolved_prefix,
      updated_at = v_now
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
