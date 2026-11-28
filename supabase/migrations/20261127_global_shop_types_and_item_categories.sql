-- ============================================================================
-- MIGRATION: 20261127_global_shop_types_and_item_categories.sql
-- Purpose:
--   1. Enforce strict zero-trust RLS on `public.shop_categories` (Global Shop Types):
--        - SELECT: authenticated users can read active rows (`is_active = TRUE`)
--          or verified platform admins can read all rows.
--        - INSERT / UPDATE / DELETE: strictly restricted to verified platform admins
--          (`is_platform_admin() AND is_aal2() AND platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')`).
--   2. Create `public.global_shop_item_categories` (Global Item Categories scoped
--      strictly to a `shop_type`) with identical zero-trust RLS policies so
--      product-level Item Categories remain strictly separated from store-level Shop Types.
-- ============================================================================

-- 1. Ensure `public.shop_categories` has required columns and idempotent RLS
CREATE TABLE IF NOT EXISTS public.shop_categories (
  id TEXT PRIMARY KEY,
  display_name TEXT NOT NULL CHECK (char_length(trim(display_name)) > 0),
  category_name_gu TEXT NOT NULL DEFAULT '',
  category_name_en TEXT NOT NULL DEFAULT '',
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  sort_order INTEGER NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint
);

ALTER TABLE public.shop_categories
  ADD COLUMN IF NOT EXISTS display_name TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS category_name_gu TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS category_name_en TEXT NOT NULL DEFAULT '',
  ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN IF NOT EXISTS sort_order INTEGER NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint;

CREATE INDEX IF NOT EXISTS idx_shop_categories_active_sort
  ON public.shop_categories (is_active, sort_order);

ALTER TABLE public.shop_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_categories FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "shop_categories_select_authenticated" ON public.shop_categories;
CREATE POLICY "shop_categories_select_authenticated"
  ON public.shop_categories FOR SELECT
  TO authenticated
  USING (
    is_active = TRUE
    OR (
      public.is_platform_admin()
      AND public.is_aal2()
      AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
    )
  );

DROP POLICY IF EXISTS "shop_categories_insert_platform_admin" ON public.shop_categories;
CREATE POLICY "shop_categories_insert_platform_admin"
  ON public.shop_categories FOR INSERT
  TO authenticated
  WITH CHECK (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );

DROP POLICY IF EXISTS "shop_categories_update_platform_admin" ON public.shop_categories;
CREATE POLICY "shop_categories_update_platform_admin"
  ON public.shop_categories FOR UPDATE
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

DROP POLICY IF EXISTS "shop_categories_delete_platform_admin" ON public.shop_categories;
CREATE POLICY "shop_categories_delete_platform_admin"
  ON public.shop_categories FOR DELETE
  TO authenticated
  USING (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );

-- 2. Create `public.global_shop_item_categories` (Shop-Type Scoped Product Item Categories)
CREATE TABLE IF NOT EXISTS public.global_shop_item_categories (
  id TEXT PRIMARY KEY,
  shop_type TEXT NOT NULL CHECK (char_length(trim(shop_type)) > 0),
  category_name TEXT NOT NULL CHECK (char_length(trim(category_name)) > 0),
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  sort_order INTEGER NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::bigint,
  UNIQUE (shop_type, category_name)
);

CREATE INDEX IF NOT EXISTS idx_global_shop_item_categories_shop_active
  ON public.global_shop_item_categories (shop_type, is_active, sort_order);

ALTER TABLE public.global_shop_item_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.global_shop_item_categories FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "global_shop_item_categories_select_authenticated" ON public.global_shop_item_categories;
CREATE POLICY "global_shop_item_categories_select_authenticated"
  ON public.global_shop_item_categories FOR SELECT
  TO authenticated
  USING (
    is_active = TRUE
    OR (
      public.is_platform_admin()
      AND public.is_aal2()
      AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
    )
  );

DROP POLICY IF EXISTS "global_shop_item_categories_insert_platform_admin" ON public.global_shop_item_categories;
CREATE POLICY "global_shop_item_categories_insert_platform_admin"
  ON public.global_shop_item_categories FOR INSERT
  TO authenticated
  WITH CHECK (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );

DROP POLICY IF EXISTS "global_shop_item_categories_update_platform_admin" ON public.global_shop_item_categories;
CREATE POLICY "global_shop_item_categories_update_platform_admin"
  ON public.global_shop_item_categories FOR UPDATE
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

DROP POLICY IF EXISTS "global_shop_item_categories_delete_platform_admin" ON public.global_shop_item_categories;
CREATE POLICY "global_shop_item_categories_delete_platform_admin"
  ON public.global_shop_item_categories FOR DELETE
  TO authenticated
  USING (
    public.is_platform_admin()
    AND public.is_aal2()
    AND public.platform_admin_role() IN ('SUPER_ADMIN', 'ADMIN')
  );
