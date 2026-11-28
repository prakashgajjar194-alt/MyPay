import { createClient } from "https://esm.sh/@supabase/supabase-js@2.45.4";
import {
  authenticateRequest,
  getPlatformAdmin,
  jsonResponse,
  writeAudit,
} from "../_shared/security.ts";

const VALID_ADMIN_ROLES = new Set(["SUPER_ADMIN", "ADMIN", "SUPPORT"]);

Deno.serve(async (req) => {
  const authResult = await authenticateRequest(req);
  if (authResult instanceof Response) return authResult;
  const actor = authResult;

  const admin = await getPlatformAdmin(actor);
  if (!admin || admin.role !== "SUPER_ADMIN" || !actor.isAal2) {
    return jsonResponse({ error: "Forbidden: SUPER_ADMIN with MFA AAL2 required" }, 403);
  }

  const body = await req.json().catch(() => ({}));
  const action = String(body.p_action ?? body.action ?? "UPSERT").toUpperCase();
  const targetUid = String(body.p_target_auth_uid ?? body.target_auth_uid ?? "").trim();
  const role = String(body.p_role ?? body.role ?? "ADMIN").toUpperCase();
  const isActive = Boolean(body.p_is_active ?? body.is_active ?? true);
  const displayName = String(body.p_display_name ?? body.display_name ?? "");
  const email = String(body.p_email ?? body.email ?? "");

  if (!targetUid || !VALID_ADMIN_ROLES.has(role)) {
    return jsonResponse({ error: "Valid target_auth_uid and role required" }, 400);
  }

  if (action === "UPSERT") {
    const { data: beforeRow } = await actor.adminClient
      .from("platform_admins")
      .select("*")
      .eq("auth_user_id", targetUid)
      .maybeSingle();

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const authHeader = req.headers.get("Authorization") ?? "";
    const userClient = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: authHeader } },
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error: rpcError } = await userClient.rpc("manage_platform_admin", {
      p_action: "UPSERT",
      p_target_auth_uid: targetUid,
      p_role: role,
      p_is_active: isActive,
      p_display_name: displayName,
      p_email: email,
    });

    if (rpcError) return jsonResponse({ error: rpcError.message }, 400);

    const { data: savedRow } = await actor.adminClient
      .from("platform_admins")
      .select("*")
      .eq("auth_user_id", targetUid)
      .maybeSingle();

    await writeAudit(actor, "", "UPSERT_PLATFORM_ADMIN", "platform_admins", targetUid, beforeRow, savedRow);
    return jsonResponse({ ok: true, admin: savedRow }, 200);
  }

  return jsonResponse({ error: `Unsupported action: ${action}` }, 400);
});