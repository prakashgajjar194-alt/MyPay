import {
  authenticateRequest,
  getPlatformAdmin,
  hasActiveCloudMfa,
  jsonResponse,
} from "../_shared/security.ts";

const VALID_ROLES = new Set(["OWNER", "MANAGER", "CASHIER", "STAFF"]);
const UPSERT_ACTIONS = new Set(["UPSERT", "INVITE_OR_UPSERT", "ADD", "INVITE", "UPDATE"]);

function mapRpcErrorStatus(message: string, code?: string): number {
  if (code === "42501" || message.toLowerCase().includes("forbidden")) return 403;
  if (code === "P0002" || message.toLowerCase().includes("not found")) return 404;
  if (code === "P0001" || message.toLowerCase().includes("last active owner")) return 409;
  if (code === "22023" || message.toLowerCase().includes("invalid") || message.toLowerCase().includes("must be")) return 400;
  return 500;
}

Deno.serve(async (req) => {
  const authResult = await authenticateRequest(req);
  if (authResult instanceof Response) return authResult;
  const actor = authResult;

  const body = await req.json().catch(() => ({}));
  const action = String(body.p_action ?? body.action ?? "LIST").trim().toUpperCase();
  const merchantId = String(body.p_merchant_id ?? body.merchant_id ?? "").trim();
  if (!merchantId) {
    return jsonResponse({ error: "merchant_id is required" }, 400);
  }

  const admin = await getPlatformAdmin(actor);
  const isPrivilegedAdmin = admin !== null && ["SUPER_ADMIN", "ADMIN"].includes(admin.role) && actor.isAal2;

  const { data: callerMembership } = await actor.adminClient
    .from("merchant_users")
    .select("role, is_active")
    .eq("merchant_id", merchantId)
    .eq("auth_user_id", actor.uid)
    .eq("is_active", true)
    .maybeSingle();

  const isOwner = callerMembership?.role === "OWNER";
  if (!isOwner && !isPrivilegedAdmin) {
    return jsonResponse({ error: "Forbidden: OWNER or Admin+AAL2 required" }, 403);
  }

  if (action === "LIST") {
    const { data, error } = await actor.adminClient
      .from("merchant_users")
      .select("id, merchant_id, auth_user_id, role, permissions, full_name, is_active")
      .eq("merchant_id", merchantId);
    if (error) return jsonResponse({ error: error.message }, 400);
    return jsonResponse(data ?? [], 200);
  }

  const isRemoveAction = action === "REMOVE" || action === "DEACTIVATE";
  if (!isRemoveAction && !UPSERT_ACTIONS.has(action)) {
    return jsonResponse({ error: `Unsupported action: ${action}` }, 400);
  }

  // Enforce AAL2 for MFA-enrolled merchant OWNER performing staff invite / role change / revoke
  if (!isPrivilegedAdmin && (await hasActiveCloudMfa(actor)) && !actor.isAal2) {
    return jsonResponse({ error: "Forbidden: MFA AAL2 required for staff management mutations" }, 403);
  }

  const targetEmail = String(body.p_target_email ?? body.target_email ?? "").trim().toLowerCase();
  let targetUid = String(body.p_target_auth_uid ?? body.target_auth_uid ?? "").trim();
  if (!targetUid && targetEmail) {
    const { data: usersList } = await actor.adminClient.auth.admin.listUsers();
    const matched = usersList?.users?.find((u) => (u.email ?? "").toLowerCase() === targetEmail);
    targetUid = matched?.id ?? "";
  }
  if (!targetUid) {
    return jsonResponse({ error: "Target Auth user not found" }, 404);
  }

  const { data: beforeRow, error: beforeErr } = await actor.adminClient
    .from("merchant_users")
    .select("id, merchant_id, auth_user_id, role, permissions, full_name, is_active")
    .eq("merchant_id", merchantId)
    .eq("auth_user_id", targetUid)
    .maybeSingle();

  if (beforeErr) {
    return jsonResponse({ error: beforeErr.message }, 400);
  }

  if (isRemoveAction) {
    if (!beforeRow) {
      return jsonResponse({ error: "Merchant user membership not found" }, 404);
    }
    if (beforeRow.role === "OWNER" && !isPrivilegedAdmin) {
      return jsonResponse({ error: "Forbidden: only Platform Admin with MFA AAL2 can deactivate an OWNER" }, 403);
    }
    if (targetUid === actor.uid && !isPrivilegedAdmin) {
      return jsonResponse({ error: "Forbidden: cannot deactivate own active membership" }, 403);
    }

    // 2. Last OWNER Protection
    if (beforeRow.role === "OWNER" && beforeRow.is_active === true) {
      const { count: otherActiveOwners, error: ownerCountErr } = await actor.adminClient
        .from("merchant_users")
        .select("id", { count: "exact", head: true })
        .eq("merchant_id", merchantId)
        .eq("role", "OWNER")
        .eq("is_active", true)
        .neq("auth_user_id", targetUid);

      if (ownerCountErr) return jsonResponse({ error: ownerCountErr.message }, 400);
      if ((otherActiveOwners ?? 0) === 0) {
        return jsonResponse({ error: "Cannot deactivate or downgrade the last active OWNER of the merchant" }, 409);
      }
    }

    // 4. Atomic Update + Audit Log in single PostgreSQL transaction
    const { data: member, error: rpcErr } = await actor.adminClient.rpc("atomic_manage_merchant_user_with_audit", {
      p_actor_uid: actor.uid,
      p_merchant_id: merchantId,
      p_action: "REMOVE",
      p_target_auth_uid: targetUid,
      p_role: beforeRow.role,
      p_permissions: beforeRow.permissions ?? {},
      p_full_name: beforeRow.full_name ?? "",
      p_is_active: false,
      p_is_privileged_admin: isPrivilegedAdmin,
    });

    if (rpcErr) {
      return jsonResponse({ error: rpcErr.message }, mapRpcErrorStatus(rpcErr.message, rpcErr.code));
    }
    return jsonResponse({ ok: true, member }, 200);
  }

  // UPSERT validation
  const targetRole = String(body.p_role ?? body.role ?? "STAFF").trim().toUpperCase();
  if (!VALID_ROLES.has(targetRole)) {
    return jsonResponse({ error: "Invalid role" }, 400);
  }

  // 3. Strict Boolean Validation
  const rawIsActive = body.p_is_active ?? body.is_active ?? true;

  if (typeof rawIsActive !== "boolean") {
    return jsonResponse({
      error: "p_is_active must be a boolean",
    }, 400);
  }

  const isActive = rawIsActive;

  // 1. OWNER Role Protection
  if (beforeRow?.role === "OWNER") {
    if (targetRole !== "OWNER" && !isPrivilegedAdmin) {
      return jsonResponse({ error: "Forbidden: only Platform Admin with MFA AAL2 can downgrade an OWNER" }, 403);
    }
    if (!isActive && !isPrivilegedAdmin) {
      return jsonResponse({ error: "Forbidden: only Platform Admin with MFA AAL2 can deactivate an OWNER" }, 403);
    }
  }
  if (targetRole === "OWNER" && beforeRow?.role !== "OWNER" && !isPrivilegedAdmin) {
    return jsonResponse({ error: "Forbidden: privilege escalation to OWNER denied" }, 403);
  }

  // 2. Last OWNER Protection (prevent downgrading or deactivating last active OWNER)
  if (beforeRow?.role === "OWNER" && beforeRow.is_active === true && (targetRole !== "OWNER" || !isActive)) {
    const { count: otherActiveOwners, error: ownerCountErr } = await actor.adminClient
      .from("merchant_users")
      .select("id", { count: "exact", head: true })
      .eq("merchant_id", merchantId)
      .eq("role", "OWNER")
      .eq("is_active", true)
      .neq("auth_user_id", targetUid);

    if (ownerCountErr) return jsonResponse({ error: ownerCountErr.message }, 400);
    if ((otherActiveOwners ?? 0) === 0) {
      return jsonResponse({ error: "Cannot deactivate or downgrade the last active OWNER of the merchant" }, 409);
    }
  }

  const rawPermissions = body.p_permissions ?? body.permissions ?? {};
  const permissions =
    rawPermissions !== null && typeof rawPermissions === "object" && !Array.isArray(rawPermissions)
      ? rawPermissions
      : {};
  const fullName = String(body.p_full_name ?? body.full_name ?? body.p_display_name ?? body.display_name ?? "");

  // 4. Atomic UPSERT + Audit Log in single PostgreSQL transaction
  const { data: member, error: rpcErr } = await actor.adminClient.rpc("atomic_manage_merchant_user_with_audit", {
    p_actor_uid: actor.uid,
    p_merchant_id: merchantId,
    p_action: action,
    p_target_auth_uid: targetUid,
    p_role: targetRole,
    p_permissions: permissions,
    p_full_name: fullName,
    p_is_active: isActive,
    p_is_privileged_admin: isPrivilegedAdmin,
  });

  if (rpcErr) {
    return jsonResponse({ error: rpcErr.message }, mapRpcErrorStatus(rpcErr.message, rpcErr.code));
  }

  return jsonResponse({ ok: true, member }, 200);
});
