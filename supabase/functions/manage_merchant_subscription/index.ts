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

  const admin = await getPlatformAdmin(actor);
  if (!admin || !["SUPER_ADMIN", "ADMIN"].includes(admin.role) || !actor.isAal2) {
    return jsonResponse({ error: "Forbidden: verified Admin with MFA AAL2 required" }, 403);
  }

  const body = await req.json().catch(() => ({}));
  const action = String(body.p_action ?? body.action ?? "").toUpperCase();
  const merchantId = String(body.p_merchant_id ?? body.merchant_id ?? "").trim();
  const days = Math.max(1, Number(body.p_add_days ?? body.p_days ?? body.days ?? 30));
  const requestedStatus = String(body.p_status ?? body.status ?? "ACTIVE").toUpperCase();
  const planName = String(body.p_plan_name ?? body.plan_name ?? "Vyapar Pro").trim();

  if (!merchantId) return jsonResponse({ error: "merchant_id required" }, 400);

  const { data: current, error: fetchErr } = await actor.adminClient
    .from("merchants")
    .select("*")
    .eq("merchant_id", merchantId)
    .single();

  if (fetchErr || !current) return jsonResponse({ error: "Merchant not found" }, 404);

  if (action === "DELETE_MERCHANT") {
    if (admin.role !== "SUPER_ADMIN") {
      return jsonResponse({ error: "Forbidden: SUPER_ADMIN with MFA AAL2 required" }, 403);
    }
    const { error: delErr } = await actor.adminClient
      .from("merchants")
      .delete()
      .eq("merchant_id", merchantId);
    if (delErr) return jsonResponse({ error: delErr.message }, 400);
    await writeAudit(actor, merchantId, action, "merchants", merchantId, current, null);
    return jsonResponse({ ok: true, deleted: true, merchant_id: merchantId }, 200);
  }

  let updatePayload: Record<string, unknown>;
  if (action === "TOGGLE_STATUS") {
    updatePayload = {
      status: current.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE",
      updated_at: Date.now(),
    };
  } else if (action === "SET_STATUS") {
    updatePayload = {
      status: requestedStatus === "SUSPENDED" ? "SUSPENDED" : "ACTIVE",
      updated_at: Date.now(),
    };
  } else if (action === "EXTEND_DAYS" || action === "ACTIVATE_PRO") {
    const newDays = action === "EXTEND_DAYS" ? Number(current.days_remaining ?? 0) + days : days;
    updatePayload = {
      active_plan: planName || current.active_plan,
      days_remaining: newDays,
      is_trial_active: false,
      status: "ACTIVE",
      updated_at: Date.now(),
    };
  } else {
    return jsonResponse({ error: `Unsupported action: ${action}` }, 400);
  }

  const { data: updated, error: updateErr } = await actor.adminClient
    .from("merchants")
    .update(updatePayload)
    .eq("merchant_id", merchantId)
    .select()
    .single();

  if (updateErr) return jsonResponse({ error: updateErr.message }, 400);

  await writeAudit(actor, merchantId, action, "merchants", merchantId, current, updated);
  return jsonResponse({ ok: true, merchant: updated }, 200);
});
