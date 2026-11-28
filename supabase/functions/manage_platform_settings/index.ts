import {
  authenticateRequest,
  getPlatformAdmin,
  jsonResponse,
  writeAudit,
} from "../_shared/security.ts";

Deno.serve(async (req) => {
  const authResult = await authenticateRequest(req);
  if (authResult instanceof Response) return authResult;
  const actor = authResult;

  const body = await req.json().catch(() => ({}));
  const action = String(body.p_action ?? body.action ?? "GET").toUpperCase();

  if (action === "UPDATE") {
    const admin = await getPlatformAdmin(actor);
    if (!admin || admin.role !== "SUPER_ADMIN" || !actor.isAal2) {
      return jsonResponse({ error: "Forbidden: SUPER_ADMIN + MFA AAL2 required to update platform SBI settings" }, 403);
    }

    const { data: beforeRow } = await actor.adminClient
      .from("platform_settings")
      .select("*")
      .eq("setting_key", "sbi_settlement")
      .maybeSingle();

    const sbiAccount = String(body.p_sbi_account ?? body.sbi_account ?? beforeRow?.sbi_account ?? "").trim();
    const sbiIfsc = String(body.p_sbi_ifsc ?? body.sbi_ifsc ?? beforeRow?.sbi_ifsc ?? "").trim();
    const sbiBranch = String(body.p_sbi_branch ?? body.sbi_branch ?? beforeRow?.sbi_branch ?? "").trim();

    const { data: updated, error } = await actor.adminClient
      .from("platform_settings")
      .upsert({
        setting_key: "sbi_settlement",
        sbi_account: sbiAccount,
        sbi_ifsc: sbiIfsc,
        sbi_branch: sbiBranch,
        updated_at: Date.now(),
      })
      .select()
      .single();

    if (error) return jsonResponse({ error: error.message }, 400);
    await writeAudit(actor, "", "UPDATE_SETTINGS", "platform_settings", "sbi_settlement", beforeRow, updated);
    return jsonResponse(updated, 200);
  }

  const { data } = await actor.adminClient
    .from("platform_settings")
    .select("setting_key, sbi_account, sbi_ifsc, sbi_branch, updated_at")
    .eq("setting_key", "sbi_settlement")
    .maybeSingle();

  return jsonResponse(data ?? {
    setting_key: "sbi_settlement",
    sbi_account: "",
    sbi_ifsc: "",
    sbi_branch: "",
    updated_at: 0,
  }, 200);
});
