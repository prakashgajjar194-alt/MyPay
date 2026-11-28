import {
  authenticateRequest,
  getPlatformAdmin,
  jsonResponse,
} from "../_shared/security.ts";

Deno.serve(async (req) => {
  const authResult = await authenticateRequest(req);
  if (authResult instanceof Response) return authResult;
  const actor = authResult;

  if (req.method !== "POST") {
    return jsonResponse({ ok: false, error: "Method not allowed. Use POST." }, 405);
  }

  // 1. Strict guard: NEVER allow deleting a SUPER_ADMIN / Platform Admin account from the merchant app UI.
  const activeAdmin = await getPlatformAdmin(actor);
  if (activeAdmin !== null) {
    return jsonResponse(
      {
        ok: false,
        error: "Forbidden: Super Admin / Platform Admin accounts cannot be deleted from the merchant app.",
      },
      403,
    );
  }

  const { data: anyAdminRecord, error: adminCheckErr } = await actor.adminClient
    .from("platform_admins")
    .select("role")
    .eq("auth_user_id", actor.uid)
    .maybeSingle();

  if (adminCheckErr) {
    console.error("Platform admin check failed:", adminCheckErr.message);
    return jsonResponse({ ok: false, error: "Unable to verify account role." }, 500);
  }
  if (anyAdminRecord && String(anyAdminRecord.role ?? "").toUpperCase() === "SUPER_ADMIN") {
    return jsonResponse(
      {
        ok: false,
        error: "Forbidden: Super Admin accounts cannot be deleted from the merchant app.",
      },
      403,
    );
  }

  // 2. Inspect caller's memberships and owned merchants strictly by verified JWT user ID (never trust client input).
  const { data: memberships, error: membershipsErr } = await actor.adminClient
    .from("merchant_users")
    .select("id, merchant_id, role, is_active")
    .eq("auth_user_id", actor.uid);

  if (membershipsErr) {
    console.error("Failed to fetch merchant_users for deletion:", membershipsErr.message);
    return jsonResponse({ ok: false, error: "Failed to verify account memberships." }, 500);
  }

  const { data: ownedMerchants, error: ownedMerchantsErr } = await actor.adminClient
    .from("merchants")
    .select("merchant_id")
    .eq("owner_auth_user_id", actor.uid);

  if (ownedMerchantsErr) {
    console.error("Failed to fetch owned merchants for deletion:", ownedMerchantsErr.message);
    return jsonResponse({ ok: false, error: "Failed to verify merchant ownership." }, 500);
  }

  const ownerMerchantIds = new Set<string>();
  for (const row of ownedMerchants ?? []) {
    const mid = String(row.merchant_id ?? "").trim();
    if (mid) ownerMerchantIds.add(mid);
  }
  for (const m of memberships ?? []) {
    const role = String(m.role ?? "").trim().toUpperCase();
    const mid = String(m.merchant_id ?? "").trim();
    if (role === "OWNER" && mid) {
      ownerMerchantIds.add(mid);
    }
  }

  const isOwner = ownerMerchantIds.size > 0;

  if (isOwner) {
    // OWNER deletion: delete caller's non-owner staff memberships first (if any),
    // then delete owned public.merchants rows (cascading all merchant-scoped cloud tables via ON DELETE CASCADE).
    const { error: cleanupMembershipsErr } = await actor.adminClient
      .from("merchant_users")
      .delete()
      .eq("auth_user_id", actor.uid);

    if (cleanupMembershipsErr) {
      console.error("Failed to remove owner merchant_users rows:", cleanupMembershipsErr.message);
      return jsonResponse({ ok: false, error: "Failed to delete account memberships." }, 500);
    }

    const ownedIdsArray = Array.from(ownerMerchantIds);
    const { error: deleteMerchantsErr } = await actor.adminClient
      .from("merchants")
      .delete()
      .in("merchant_id", ownedIdsArray);

    if (deleteMerchantsErr) {
      console.error("Failed to cascade-delete owned merchants:", deleteMerchantsErr.message);
      return jsonResponse({ ok: false, error: "Failed to delete merchant workspace data." }, 500);
    }

    const { error: deleteAuthErr } = await actor.adminClient.auth.admin.deleteUser(actor.uid);
    if (deleteAuthErr) {
      console.error("Failed to delete Supabase Auth user (OWNER):", deleteAuthErr.message);
      return jsonResponse({ ok: false, error: "Failed to delete authentication user record." }, 500);
    }

    return jsonResponse(
      {
        ok: true,
        deletedScope: "OWNER_WORKSPACE",
        deletedMerchantCount: ownedIdsArray.length,
      },
      200,
    );
  }

  // STAFF / MANAGER / CASHIER deletion: delete ONLY caller's own public.merchant_users rows
  // and caller's own Supabase Auth user without touching the Owner's business ledger data.
  const { error: deleteStaffMembershipErr } = await actor.adminClient
    .from("merchant_users")
    .delete()
    .eq("auth_user_id", actor.uid);

  if (deleteStaffMembershipErr) {
    console.error("Failed to delete staff merchant_users membership:", deleteStaffMembershipErr.message);
    return jsonResponse({ ok: false, error: "Failed to delete staff membership." }, 500);
  }

  const { error: deleteStaffAuthErr } = await actor.adminClient.auth.admin.deleteUser(actor.uid);
  if (deleteStaffAuthErr) {
    console.error("Failed to delete Supabase Auth user (STAFF):", deleteStaffAuthErr.message);
    return jsonResponse({ ok: false, error: "Failed to delete authentication user record." }, 500);
  }

  return jsonResponse(
    {
      ok: true,
      deletedScope: "STAFF_ACCOUNT",
    },
    200,
  );
});
