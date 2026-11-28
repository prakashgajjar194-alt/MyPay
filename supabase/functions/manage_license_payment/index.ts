import {
  authenticateRequest,
  getPlatformAdmin,
  hasActiveCloudMfa,
  jsonResponse,
  writeAudit,
} from "../_shared/security.ts";

Deno.serve(async (req) => {
  const authResult = await authenticateRequest(req);
  if (authResult instanceof Response) return authResult;
  const actor = authResult;

  const body = await req.json().catch(() => ({}));
  const action = String(body.p_action ?? body.action ?? "").toUpperCase();
  const merchantId = String(body.p_merchant_id ?? body.merchant_id ?? "").trim();
  const now = Date.now();

  if (action === "SUBMIT_UTR" || action === "REDEEM_KEY") {
    if (!merchantId) return jsonResponse({ error: "merchant_id required" }, 400);
    const { data: member } = await actor.adminClient
      .from("merchant_users")
      .select("role, permissions, is_active")
      .eq("merchant_id", merchantId)
      .eq("auth_user_id", actor.uid)
      .eq("is_active", true)
      .maybeSingle();
    if (member?.role !== "OWNER") {
      return jsonResponse({ error: "Forbidden: merchant OWNER role strictly required for plan_change" }, 403);
    }
    if ((await hasActiveCloudMfa(actor)) && !actor.isAal2) {
      return jsonResponse({ error: "Forbidden: MFA AAL2 required for plan_change" }, 403);
    }
  }

  if (action === "SUBMIT_UTR") {
    const utr = String(body.p_utr_number ?? body.utr_number ?? "").trim();
    if (utr.length < 6) return jsonResponse({ error: "Valid UTR reference required" }, 400);
    const recordId = `UTR-${now}-${Math.floor(Math.random() * 900 + 100)}`;
    const insertData = {
      id: recordId,
      record_type: "UTR_PAYMENT",
      merchant_id: merchantId,
      plan_id: String(body.p_plan_id ?? body.plan_id ?? ""),
      plan_name: String(body.p_plan_name ?? body.plan_name ?? ""),
      amount: Math.max(0, Number(body.p_amount ?? body.amount ?? 0)),
      duration_days: Math.max(1, Number(body.p_duration_days ?? body.duration_days ?? 30)),
      utr_number: utr,
      status: "SUBMITTED",
      submitted_by: actor.uid,
      created_at: now,
      updated_at: now,
    };
    const { error } = await actor.adminClient.from("license_payments_and_keys").insert(insertData);
    if (error) return jsonResponse({ error: error.message }, 400);
    await writeAudit(actor, merchantId, "SUBMIT_UTR", "license_payments_and_keys", recordId, null, insertData);
    return jsonResponse({ ok: true, id: recordId, status: "SUBMITTED" }, 200);
  }

  if (action === "GENERATE_KEY") {
    const admin = await getPlatformAdmin(actor);
    if (!admin || !["SUPER_ADMIN", "ADMIN"].includes(admin.role) || !actor.isAal2) {
      return jsonResponse({ error: "Forbidden: Admin + AAL2 required to generate license key" }, 403);
    }
    const rawKey = String(body.p_license_key ?? body.license_key ?? "").trim().toUpperCase();
    const key = rawKey || `1MONTH-MYPAY-${Math.floor(1000 + Math.random() * 9000)}`;
    const durationDays = Math.max(1, Number(body.p_duration_days ?? body.duration_days ?? 30));
    const row = {
      id: `KEY-${key}`,
      record_type: "LICENSE_KEY",
      merchant_id: merchantId,
      license_key: key,
      plan_id: String(body.p_plan_id ?? body.plan_id ?? ""),
      plan_name: String(body.p_plan_name ?? body.plan_name ?? "Starter Pro"),
      duration_days: durationDays,
      status: "GENERATED",
      verified_by: actor.uid,
      created_at: now,
      updated_at: now,
    };
    const { error } = await actor.adminClient.from("license_payments_and_keys").insert(row);
    if (error) return jsonResponse({ error: error.message }, 400);
    await writeAudit(actor, merchantId, "GENERATE_KEY", "license_payments_and_keys", row.id, null, row);
    return jsonResponse({ ok: true, license_key: key, duration_days: durationDays }, 200);
  }

  if (action === "REDEEM_KEY") {
    const key = String(body.p_license_key ?? body.license_key ?? "").trim().toUpperCase();
    if (!key) return jsonResponse({ error: "License key required" }, 400);

    const { data: keyRow } = await actor.adminClient
      .from("license_payments_and_keys")
      .select("*")
      .eq("record_type", "LICENSE_KEY")
      .eq("license_key", key)
      .eq("status", "GENERATED")
      .maybeSingle();

    if (!keyRow) return jsonResponse({ error: "Invalid or already redeemed license key" }, 400);
    if (keyRow.merchant_id && keyRow.merchant_id !== merchantId) {
      return jsonResponse({ error: "License key belongs to another merchant" }, 403);
    }

    const { data: updatedKey, error: redeemErr } = await actor.adminClient
      .from("license_payments_and_keys")
      .update({
        status: "REDEEMED",
        redeemed_by_merchant_id: merchantId,
        submitted_by: actor.uid,
        updated_at: now,
      })
      .eq("id", keyRow.id)
      .eq("status", "GENERATED")
      .select()
      .maybeSingle();

    if (redeemErr || !updatedKey) {
      return jsonResponse({ error: "License redemption race conflict" }, 409);
    }

    const { data: merchantRow } = await actor.adminClient
      .from("merchants")
      .select("days_remaining, active_plan")
      .eq("merchant_id", merchantId)
      .single();

    const newDays = Number(merchantRow?.days_remaining ?? 0) + Number(keyRow.duration_days ?? 30);
    await actor.adminClient
      .from("merchants")
      .update({
        days_remaining: newDays,
        active_plan: keyRow.plan_name || merchantRow?.active_plan,
        is_trial_active: false,
        status: "ACTIVE",
        updated_at: now,
      })
      .eq("merchant_id", merchantId);

    await writeAudit(actor, merchantId, "REDEEM_KEY", "license_payments_and_keys", keyRow.id, keyRow, updatedKey);
    return jsonResponse({ ok: true, days_added: keyRow.duration_days, days_remaining: newDays }, 200);
  }

  return jsonResponse({ error: `Unsupported action: ${action}` }, 400);
});
