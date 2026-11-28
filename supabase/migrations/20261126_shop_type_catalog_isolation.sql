-- ============================================================================
-- MIGRATION: 20261126_shop_type_catalog_isolation.sql
-- Purpose:
--   1. Non-destructively add `shop_type` scoping to `public.merchant_custom_catalog_items`
--      with composite index `(merchant_id, shop_type)` so every uploaded catalog item
--      is permanently tagged with the merchant's registered shop type.
--   2. Update `public.bulk_import_catalog_items(...)` (preserving exact signature)
--      to persist `shop_type` on insert and update.
--   3. Create `public.global_shop_catalog_items` (Global Shop-Type Master Item List
--      uploaded by verified Super Admins) with strict RLS:
--        - SELECT: authenticated users can read active rows (`is_active = TRUE`)
--          or verified platform admins can read all rows.
--        - INSERT / UPDATE / DELETE: strictly restricted to verified platform
--          admins (`is_platform_admin() AND is_aal2() AND platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')`).
-- ============================================================================

-- 1. Non-destructively add `shop_type` to merchant_custom_catalog_items
ALTER TABLE public.merchant_custom_catalog_items
  ADD COLUMN IF NOT EXISTS shop_type TEXT NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_merchant_catalog_merchant_shop_type
  ON public.merchant_custom_catalog_items (merchant_id, shop_type);

-- 2. Create Global Shop-Type Master Item List (`public.global_shop_catalog_items`)
CREATE TABLE IF NOT EXISTS public.global_shop_catalog_items (
  id TEXT PRIMARY KEY,
  shop_type TEXT NOT NULL CHECK (char_length(trim(shop_type)) > 0),
  item_id TEXT NOT NULL CHECK (char_length(trim(item_id)) > 0),
  name_gu TEXT NOT NULL CHECK (char_length(trim(name_gu)) > 0),
  name_en TEXT NOT NULL DEFAULT '',
  category TEXT NOT NULL DEFAULT '',
  item_code TEXT NOT NULL DEFAULT '',
  barcode TEXT NOT NULL DEFAULT '',
  hsn_code TEXT NOT NULL DEFAULT '',
  gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (gst_percent >= 0 AND gst_percent <= 100),
  tax_included BOOLEAN NOT NULL DEFAULT TRUE,
  unit TEXT NOT NULL DEFAULT 'નંગ (Pcs)',
  secondary_unit TEXT NOT NULL DEFAULT '',
  conversion_rate DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (conversion_rate > 0),
  cost_price DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (cost_price >= 0),
  sell_price DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (sell_price >= 0),
  default_stock DOUBLE PRECISION NOT NULL DEFAULT 10 CHECK (default_stock >= 0),
  min_stock_alert DOUBLE PRECISION NOT NULL DEFAULT 5 CHECK (min_stock_alert >= 0),
  description TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_global_shop_catalog_shop_type_item_unique
  ON public.global_shop_catalog_items (shop_type, item_id);

CREATE INDEX IF NOT EXISTS idx_global_shop_catalog_shop_type_active
  ON public.global_shop_catalog_items (shop_type, is_active);

-- Enforce strict zero-trust Row Level Security on Global Shop-Type Catalog
ALTER TABLE public.global_shop_catalog_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.global_shop_catalog_items FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "global_shop_catalog_select_authenticated" ON public.global_shop_catalog_items;
CREATE POLICY "global_shop_catalog_select_authenticated"
  ON public.global_shop_catalog_items FOR SELECT
  TO authenticated
  USING (
    is_active = TRUE
    OR (
      public.is_platform_admin()
      AND public.is_aal2()
      AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
    )
  );

DROP POLICY IF EXISTS "global_shop_catalog_insert_platform_admin" ON public.global_shop_catalog_items;
CREATE POLICY "global_shop_catalog_insert_platform_admin"
  ON public.global_shop_catalog_items FOR INSERT
  TO authenticated
  WITH CHECK (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );

DROP POLICY IF EXISTS "global_shop_catalog_update_platform_admin" ON public.global_shop_catalog_items;
CREATE POLICY "global_shop_catalog_update_platform_admin"
  ON public.global_shop_catalog_items FOR UPDATE
  TO authenticated
  USING (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  )
  WITH CHECK (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );

DROP POLICY IF EXISTS "global_shop_catalog_delete_platform_admin" ON public.global_shop_catalog_items;
CREATE POLICY "global_shop_catalog_delete_platform_admin"
  ON public.global_shop_catalog_items FOR DELETE
  TO authenticated
  USING (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );

-- 3. Update `public.bulk_import_catalog_items` (same signature) to persist `shop_type`
CREATE OR REPLACE FUNCTION public.bulk_import_catalog_items(
  p_merchant_id TEXT,
  p_idempotency_key TEXT,
  p_file_name TEXT DEFAULT 'bulk_import.xlsx',
  p_source_type TEXT DEFAULT 'XLSX',
  p_total_rows INTEGER DEFAULT 0,
  p_valid_rows INTEGER DEFAULT 0,
  p_skipped_count INTEGER DEFAULT 0,
  p_failed_count INTEGER DEFAULT 0,
  p_new_categories_count INTEGER DEFAULT 0,
  p_items JSONB DEFAULT '[]'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid UUID := auth.uid();
  v_merchant_id TEXT := trim(coalesce(p_merchant_id, ''));
  v_idem_key TEXT := trim(coalesce(p_idempotency_key, ''));
  v_source_type TEXT := upper(trim(coalesce(p_source_type, 'XLSX')));
  v_existing_history RECORD;
  v_item JSONB;
  v_item_id TEXT;
  v_row_pk TEXT;
  v_name_gu TEXT;
  v_name_en TEXT;
  v_category TEXT;
  v_shop_type TEXT;
  v_item_code TEXT;
  v_barcode TEXT;
  v_hsn_code TEXT;
  v_gst_percent DOUBLE PRECISION;
  v_tax_included BOOLEAN;
  v_unit TEXT;
  v_secondary_unit TEXT;
  v_conversion_rate DOUBLE PRECISION;
  v_cost_price DOUBLE PRECISION;
  v_sell_price DOUBLE PRECISION;
  v_default_stock DOUBLE PRECISION;
  v_min_stock_alert DOUBLE PRECISION;
  v_description TEXT;
  v_updated_at BIGINT;
  v_exists BOOLEAN;
  v_inserted INTEGER := 0;
  v_updated INTEGER := 0;
  v_now_ms BIGINT := (extract(epoch from now()) * 1000)::bigint;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
  END IF;

  IF v_merchant_id = '' THEN
    RAISE EXCEPTION 'merchant_id is required' USING ERRCODE = '22023';
  END IF;

  IF v_idem_key = '' THEN
    RAISE EXCEPTION 'idempotency_key is required' USING ERRCODE = '22023';
  END IF;

  -- Server-side tenant & RBAC authorization: client CANNOT spoof another merchant_id
  IF NOT public.has_merchant_permission(v_merchant_id, 'products_create') THEN
    RAISE EXCEPTION 'Forbidden: insufficient permissions for merchant %', v_merchant_id USING ERRCODE = '42501';
  END IF;

  IF v_source_type NOT IN ('XLSX', 'CSV', 'MANUAL') THEN
    v_source_type := 'XLSX';
  END IF;

  -- Idempotency replay check: never duplicate items or history on offline sync retry
  SELECT *
  INTO v_existing_history
  FROM public.bulk_import_history
  WHERE merchant_id = v_merchant_id
    AND idempotency_key = v_idem_key
  LIMIT 1;

  IF FOUND THEN
    RETURN jsonb_build_object(
      'status', 'REPLAYED',
      'idempotency_key', v_idem_key,
      'inserted_count', v_existing_history.inserted_count,
      'updated_count', v_existing_history.updated_count,
      'skipped_count', v_existing_history.skipped_count,
      'failed_count', v_existing_history.failed_count
    );
  END IF;

  IF p_items IS NULL OR jsonb_typeof(p_items) <> 'array' THEN
    RAISE EXCEPTION 'p_items must be a JSON array' USING ERRCODE = '22023';
  END IF;

  FOR v_item IN SELECT * FROM jsonb_array_elements(p_items)
  LOOP
    v_item_id := trim(coalesce(v_item->>'item_id', ''));
    v_name_gu := trim(coalesce(v_item->>'name_gu', ''));
    v_name_en := trim(coalesce(nullif(v_item->>'name_en', ''), v_name_gu));
    v_category := trim(coalesce(v_item->>'category', ''));
    v_shop_type := trim(coalesce(v_item->>'shop_type', ''));

    IF v_item_id = '' OR v_name_gu = '' OR v_category = '' THEN
      CONTINUE;
    END IF;

    v_item_code := trim(coalesce(v_item->>'item_code', ''));
    v_barcode := trim(coalesce(v_item->>'barcode', ''));
    v_hsn_code := upper(trim(coalesce(v_item->>'hsn_code', '')));
    v_gst_percent := greatest(0.0, least(100.0, coalesce((v_item->>'gst_percent')::double precision, 0.0)));
    v_tax_included := coalesce((v_item->>'tax_included')::boolean, TRUE);
    v_unit := coalesce(nullif(trim(coalesce(v_item->>'unit', '')), ''), 'નંગ (Pcs)');
    v_secondary_unit := trim(coalesce(v_item->>'secondary_unit', ''));
    v_conversion_rate := greatest(0.0001, coalesce((v_item->>'conversion_rate')::double precision, 1.0));
    v_cost_price := greatest(0.0, coalesce((v_item->>'cost_price')::double precision, 0.0));
    v_sell_price := greatest(0.0, coalesce((v_item->>'sell_price')::double precision, 0.0));
    v_default_stock := greatest(0.0, coalesce((v_item->>'default_stock')::double precision, 0.0));
    v_min_stock_alert := greatest(0.0, coalesce((v_item->>'min_stock_alert')::double precision, 0.0));
    v_description := trim(coalesce(v_item->>'description', ''));
    v_updated_at := coalesce((v_item->>'updated_at')::bigint, v_now_ms);
    v_row_pk := v_merchant_id || '_' || v_item_id;

    SELECT EXISTS (
      SELECT 1
      FROM public.merchant_custom_catalog_items
      WHERE merchant_id = v_merchant_id
        AND item_id = v_item_id
    ) INTO v_exists;

    IF v_exists THEN
      IF NOT public.has_merchant_permission(v_merchant_id, 'products_update') THEN
        RAISE EXCEPTION 'Forbidden: products_update permission required to update existing items' USING ERRCODE = '42501';
      END IF;

      UPDATE public.merchant_custom_catalog_items
      SET
        name_gu = v_name_gu,
        name_en = v_name_en,
        category = v_category,
        shop_type = CASE WHEN v_shop_type <> '' THEN v_shop_type ELSE shop_type END,
        item_code = v_item_code,
        barcode = v_barcode,
        hsn_code = v_hsn_code,
        gst_percent = v_gst_percent,
        tax_included = v_tax_included,
        unit = v_unit,
        secondary_unit = v_secondary_unit,
        conversion_rate = v_conversion_rate,
        cost_price = v_cost_price,
        sell_price = v_sell_price,
        default_stock = v_default_stock,
        min_stock_alert = v_min_stock_alert,
        description = v_description,
        updated_at = v_updated_at
      WHERE merchant_id = v_merchant_id
        AND item_id = v_item_id;

      -- Single Source of Truth propagation to any already-linked Inventory item (never overwrites live stock)
      UPDATE public.products
      SET
        name_gu = v_name_gu,
        name_en = v_name_en,
        category = v_category,
        unit = v_unit,
        secondary_unit = v_secondary_unit,
        gst_percent = v_gst_percent,
        hsn_code = v_hsn_code,
        item_code = v_item_code,
        barcode = v_barcode,
        description = v_description,
        updated_at = v_updated_at
      WHERE merchant_id = v_merchant_id
        AND catalog_item_id = v_item_id;

      v_updated := v_updated + 1;
    ELSE
      INSERT INTO public.merchant_custom_catalog_items (
        id,
        merchant_id,
        item_id,
        name_gu,
        name_en,
        category,
        shop_type,
        item_code,
        barcode,
        hsn_code,
        gst_percent,
        tax_included,
        unit,
        secondary_unit,
        conversion_rate,
        cost_price,
        sell_price,
        default_stock,
        min_stock_alert,
        description,
        is_custom,
        updated_at
      )
      VALUES (
        v_row_pk,
        v_merchant_id,
        v_item_id,
        v_name_gu,
        v_name_en,
        v_category,
        v_shop_type,
        v_item_code,
        v_barcode,
        v_hsn_code,
        v_gst_percent,
        v_tax_included,
        v_unit,
        v_secondary_unit,
        v_conversion_rate,
        v_cost_price,
        v_sell_price,
        v_default_stock,
        v_min_stock_alert,
        v_description,
        TRUE,
        v_updated_at
      )
      ON CONFLICT (merchant_id, item_id) DO UPDATE SET
        name_gu = EXCLUDED.name_gu,
        name_en = EXCLUDED.name_en,
        category = EXCLUDED.category,
        shop_type = CASE WHEN EXCLUDED.shop_type <> '' THEN EXCLUDED.shop_type ELSE public.merchant_custom_catalog_items.shop_type END,
        item_code = EXCLUDED.item_code,
        barcode = EXCLUDED.barcode,
        hsn_code = EXCLUDED.hsn_code,
        gst_percent = EXCLUDED.gst_percent,
        tax_included = EXCLUDED.tax_included,
        unit = EXCLUDED.unit,
        secondary_unit = EXCLUDED.secondary_unit,
        conversion_rate = EXCLUDED.conversion_rate,
        cost_price = EXCLUDED.cost_price,
        sell_price = EXCLUDED.sell_price,
        default_stock = EXCLUDED.default_stock,
        min_stock_alert = EXCLUDED.min_stock_alert,
        description = EXCLUDED.description,
        updated_at = EXCLUDED.updated_at;

      v_inserted := v_inserted + 1;
    END IF;
  END LOOP;

  INSERT INTO public.bulk_import_history (
    id,
    merchant_id,
    idempotency_key,
    imported_by,
    file_name,
    source_type,
    total_rows,
    valid_rows,
    inserted_count,
    updated_count,
    skipped_count,
    failed_count,
    new_categories_count,
    sync_status,
    error_summary,
    imported_at
  )
  VALUES (
    v_merchant_id || '_' || v_idem_key,
    v_merchant_id,
    v_idem_key,
    v_uid,
    coalesce(p_file_name, 'bulk_import.xlsx'),
    v_source_type,
    greatest(coalesce(p_total_rows, v_inserted + v_updated), 0),
    greatest(coalesce(p_valid_rows, v_inserted + v_updated), 0),
    v_inserted,
    v_updated,
    greatest(coalesce(p_skipped_count, 0), 0),
    greatest(coalesce(p_failed_count, 0), 0),
    greatest(coalesce(p_new_categories_count, 0), 0),
    'SYNCED',
    '',
    v_now_ms
  );

  RETURN jsonb_build_object(
    'status', 'COMMITTED',
    'idempotency_key', v_idem_key,
    'inserted_count', v_inserted,
    'updated_count', v_updated,
    'skipped_count', greatest(coalesce(p_skipped_count, 0), 0),
    'failed_count', greatest(coalesce(p_failed_count, 0), 0)
  );
END;
$$;

REVOKE ALL ON FUNCTION public.bulk_import_catalog_items(TEXT, TEXT, TEXT, TEXT, INTEGER, INTEGER, INTEGER, INTEGER, INTEGER, JSONB) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.bulk_import_catalog_items(TEXT, TEXT, TEXT, TEXT, INTEGER, INTEGER, INTEGER, INTEGER, INTEGER, JSONB) TO authenticated;
