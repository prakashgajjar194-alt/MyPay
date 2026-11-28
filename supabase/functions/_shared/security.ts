import { createClient } from "https://esm.sh/@supabase/supabase-js@2.45.4";

export const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

export interface VerifiedActor {
  uid: string;
  email: string;
  aal: string;
  isAal2: boolean;
  adminClient: ReturnType<typeof createClient>;
}

const SECRET_KEYS = [
  "security_pin_hash",
  "pin",
  "password",
  "license_key",
  "utr_number",
  "sbi_account",
  "access_token",
  "refresh_token",
  "token",
  "secret",
  "service_role",
  "apikey",
];

export function redactAuditPayload(obj: unknown): Record<string, unknown> | null {
  if (!obj || typeof obj !== "object") return null;
  const copy: Record<string, unknown> = { ...(obj as Record<string, unknown>) };
  for (const k of SECRET_KEYS) {
    if (k in copy && copy[k] !== null && copy[k] !== undefined && String(copy[k]).trim() !== "") {
      copy[k] = "***REDACTED***";
    }
  }
  return copy;
}

export function decodeJwtAal(token: string): string {
  try {
    const parts = token.split(".");
    if (parts.length < 2) return "aal1";
    const b64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
    const padded = b64.padEnd(b64.length + ((4 - (b64.length % 4)) % 4), "=");
    const payload = JSON.parse(atob(padded));
    return typeof payload?.aal === "string" ? payload.aal : "aal1";
  } catch {
    return "aal1";
  }
}

export async function authenticateRequest(req: Request): Promise<VerifiedActor | Response> {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!token) {
    return jsonResponse({ error: "Unauthorized: Bearer JWT required" }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !serviceRoleKey) {
    return jsonResponse({ error: "Server misconfiguration" }, 500);
  }

  const adminClient = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data, error } = await adminClient.auth.getUser(token);
  if (error || !data?.user) {
    return jsonResponse({ error: "Unauthorized: invalid or expired JWT" }, 401);
  }

  const aal = decodeJwtAal(token);
  return {
    uid: data.user.id,
    email: data.user.email ?? "",
    aal,
    isAal2: aal === "aal2",
    adminClient,
  };
}

export async function getPlatformAdmin(actor: VerifiedActor): Promise<{ role: string; isActive: boolean } | null> {
  const { data, error } = await actor.adminClient
    .from("platform_admins")
    .select("role, is_active")
    .eq("auth_user_id", actor.uid)
    .eq("is_active", true)
    .maybeSingle();

  if (error || !data) return null;
  return { role: data.role, isActive: Boolean(data.is_active) };
}

export async function hasActiveCloudMfa(actor: VerifiedActor): Promise<boolean> {
  try {
    const { data, error } = await actor.adminClient.auth.admin.getUserById(actor.uid);
    if (error || !data?.user) return false;
    const factors = (data.user as { factors?: Array<{ factor_type?: string; status?: string }> }).factors ?? [];
    return factors.some(
      (f) => String(f.factor_type ?? "").toLowerCase() === "totp" && String(f.status ?? "").toLowerCase() === "verified",
    );
  } catch {
    // Fail-closed: if MFA lookup fails while token is not AAL2, treat as requiring AAL2
    return !actor.isAal2;
  }
}

export async function writeAudit(
  actor: VerifiedActor,
  merchantId: string,
  action: string,
  targetTable: string,
  targetId: string,
  beforeData: unknown,
  afterData: unknown
) {
  const { error } = await actor.adminClient.from("audit_logs").insert({
    actor_uid: actor.uid,
    merchant_id: merchantId,
    action,
    target_table: targetTable,
    target_id: targetId,
    before_data: redactAuditPayload(beforeData),
    after_data: redactAuditPayload(afterData),
    // Live audit_logs.created_at is TIMESTAMPTZ; PostgreSQL supplies DEFAULT now().
  });

  if (error) {
    console.error("Audit log insert failed:", error.message);
    throw new Error("Audit log write failed");
  }
}

export function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
