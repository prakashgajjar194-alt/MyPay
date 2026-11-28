-- ============================================================================
-- MIGRATION: 20261123_bulk_item_import_and_inventory_sync.sql
-- Purpose:
--   1. Non-destructively link Inventory (`public.products`) to the Single Source
--      of Truth Item List (`public.merchant_custom_catalog_items`) via stable
--      `catalog_item_id` + SKU / Barcode / HSN / GST / Secondary Unit / Opening Stock.
--   2. Enforce duplicate Inventory prevention per `(merchant_id, catalog_item_id)`
--      and duplicate Item List prevention per `(merchant_id, item_id)`.
--   3. Create `public.bulk_import_history` with `(merchant_id, idempotency_key)`
--      idempotency protection and strict tenant-isolated RLS.
--   4. Provide transactional RPC `public.bulk_import_catalog_items(...)` with
--      server-side `auth.uid()` + `has_merchant_permission` enforcement (no
--      client-side merchant_id spoofing), atomic upsert into Item List ONLY,
--      master-field sync to already-linked Inventory items (preserving live stock),
--      and audit logging into `bulk_import_history`.
-- ============================================================================

-- 1. Extend `public.products` non-destructively (zero data loss)
ALTER TABLE public.products
  ADD COLUMN IF NOT EXISTS catalog_item_id TEXT,
  ADD COLUMN IF NOT EXISTS item_code TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS barcode TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS secondary_unit TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS opening_stock DOUBLE PRECISION NOT NULL DEFAULT 0.0,
  ADD COLUMN IF NOT EXISTS gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0.0,
  ADD COLUMN IF NOT EXISTS hsn_code TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS description TEXT NOT NULL DEFAULT '';

-- Enforce non-negative opening_stock & valid gst_percent range if not already constrained
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'chk_products_opening_stock_nonneg'
      AND conrelid = 'public.products'::regclass
  ) THEN
    ALTER TABLE public.products
      ADD CONSTRAINT chk_products_opening_stock_nonneg CHECK (opening_stock >= 0);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'chk_products_gst_percent_range'
      AND conrelid = 'public.products'::regclass
  ) THEN
    ALTER TABLE public.products
      ADD CONSTRAINT chk_products_gst_percent_range CHECK (gst_percent >= 0 AND gst_percent <= 100);
  END IF;
END $$;

-- Partial UNIQUE index prevents duplicate Inventory entries for the same stable Product ID per merchant
-- while allowing legacy rows where catalog_item_id IS NULL or ''
CREATE UNIQUE INDEX IF NOT EXISTS idx_products_merchant_catalog_item_unique
  ON public.products (merchant_id, catalog_item_id)
  WHERE catalog_item_id IS NOT NULL AND catalog_item_id <> '';

CREATE INDEX IF NOT EXISTS idx_products_merchant_barcode
  ON public.products (merchant_id, barcode)
  WHERE barcode <> '';

CREATE INDEX IF NOT EXISTS idx_products_merchant_item_code
  ON public.products (merchant_id, item_code)
  WHERE item_code <> '';

-- 2. Extend `public.merchant_custom_catalog_items` (Item List Single Source of Truth)
ALTER TABLE public.merchant_custom_catalog_items
  ADD COLUMN IF NOT EXISTS item_code TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS barcode TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS description TEXT NOT NULL DEFAULT '';

CREATE UNIQUE INDEX IF NOT EXISTS idx_merchant_catalog_merchant_item_unique
  ON public.merchant_custom_catalog_items (merchant_id, item_id);

CREATE INDEX IF NOT EXISTS idx_merchant_catalog_merchant_category
  ON public.merchant_custom_catalog_items (merchant_id, category);

-- 3. Create `public.bulk_import_history` for audit trail & idempotent offline-to-cloud sync
CREATE TABLE IF NOT EXISTS public.bulk_import_history (
  id TEXT PRIMARY KEY,
  merchant_id TEXT NOT NULL REFERENCES public.merchants(merchant_id) ON DELETE CASCADE,
  idempotency_key TEXT NOT NULL CHECK (char_length(trim(idempotency_key)) > 0),
  imported_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
  file_name TEXT NOT NULL DEFAULT '',
  source_type TEXT NOT NULL DEFAULT 'XLSX' CHECK (source_type IN ('XLSX', 'CSV', 'MANUAL')),
  total_rows INTEGER NOT NULL DEFAULT 0 CHECK (total_rows >= 0),
  valid_rows INTEGER NOT NULL DEFAULT 0 CHECK (valid_rows >= 0),
  inserted_count INTEGER NOT NULL DEFAULT 0 CHECK (inserted_count >= 0),
  updated_count INTEGER NOT NULL DEFAULT 0 CHECK (updated_count >= 0),
  skipped_count INTEGER NOT NULL DEFAULT 0 CHECK (skipped_count >= 0),
  failed_count INTEGER NOT NULL DEFAULT 0 CHECK (failed_count >= 0),
  new_categories_count INTEGER NOT NULL DEFAULT 0 CHECK (new_categories_count >= 0),
  sync_status TEXT NOT NULL DEFAULT 'SYNCED',
  error_summary TEXT NOT NULL DEFAULT '',
  imported_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_bulk_import_history_merchant_idempotency
  ON public.bulk_import_history (merchant_id, idempotency_key);

CREATE INDEX IF NOT EXISTS idx_bulk_import_history_merchant_time
  ON public.bulk_import_history (merchant_id, imported_at DESC);

ALTER TABLE public.bulk_import_history ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "bulk_import_history_select_member" ON public.bulk_import_history;
CREATE POLICY "bulk_import_history_select_member"
  ON public.bulk_import_history FOR SELECT
  TO authenticated
  USING (public.is_merchant_member(merchant_id));

DROP POLICY IF EXISTS "bulk_import_history_insert_authorized" ON public.bulk_import_history;
CREATE POLICY "bulk_import_history_insert_authorized"
  ON public.bulk_import_history FOR INSERT
  TO authenticated
  WITH CHECK (
    public.has_merchant_permission(merchant_id, 'products_create')
    AND (imported_by IS NULL OR imported_by = auth.uid())
  );

DROP POLICY IF EXISTS "bulk_import_history_update_authorized" ON public.bulk_import_history;
CREATE POLICY "bulk_import_history_update_authorized"
  ON public.bulk_import_history FOR UPDATE
  TO authenticated
  USING (public.has_merchant_permission(merchant_id, 'products_update'))
  WITH CHECK (public.has_merchant_permission(merchant_id, 'products_update'));

-- 4. Server-side transactional & idempotent Bulk Import RPC (Item List ONLY + Master Sync)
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
