import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  isValidUuid,
  issueSupportTokens,
  sha256Hex,
  timingSafeEqualStrings,
  validateMessageText,
  validateStartFormPayload,
  verifyHs256Jwt,
  type SupportSessionClaims,
} from "../_shared/security.ts";

describe("Supabase Edge Function Security & Validation", () => {
  it("validates UUIDs, Persian phone numbers, and bounds on form & message payloads", () => {
    assert.equal(isValidUuid("22222222-2222-4222-8222-222222222222"), true);
    assert.equal(isValidUuid("not-a-uuid"), false);

    const badPhone = validateStartFormPayload({
      fullName: "علی",
      contactPhone: "123",
      shortProblem: "مشکل در صفحه گزارش",
    });
    assert.equal(badPhone.ok, false);

    const good = validateStartFormPayload({
      fullName: " سارا رضایی ",
      contactPhone: "۰۹۱۲۳۴۵۶۷۸۹",
      shortProblem: "یادآورها پس از ریستارت فعال نمی‌شوند.",
    });
    assert.equal(good.ok, true);
    if (good.ok) {
      assert.equal(good.fullName, "سارا رضایی");
      assert.equal(good.contactPhone, "09123456789");
    }

    assert.equal(validateMessageText("   ").ok, false);
    assert.equal(validateMessageText("x".repeat(1001)).ok, false);
    assert.equal(validateMessageText("سلام پشتیبانی").ok, true);
  });

  it("issues and verifies HMAC-SHA256 customer tokens and rejects tampering or expiry", async () => {
    const customerId = "33333333-3333-4333-8333-333333333333";
    const sessionSecret = "test-session-secret-with-high-entropy-value";
    const supabaseJwtSecret = "test-supabase-jwt-secret-with-high-entropy";

    const tokens = await issueSupportTokens({
      customerId,
      sessionSecret,
      supabaseJwtSecret,
      ttlSeconds: 300,
      nowEpochSeconds: 1_700_000_000,
    });

    const claims = await verifyHs256Jwt<SupportSessionClaims>(
      tokens.sessionToken,
      sessionSecret,
      1_700_000_100
    );
    assert.ok(claims);
    assert.equal(claims?.customerId, customerId);
    assert.equal(claims?.scope, "support_customer");

    // Expired token rejected
    const expired = await verifyHs256Jwt<SupportSessionClaims>(
      tokens.sessionToken,
      sessionSecret,
      1_700_000_301
    );
    assert.equal(expired, null);

    // Tampered token rejected
    const tampered = tokens.sessionToken.slice(0, -4) + "AAAA";
    const invalid = await verifyHs256Jwt<SupportSessionClaims>(
      tampered,
      sessionSecret,
      1_700_000_100
    );
    assert.equal(invalid, null);

    // Scoped Supabase Realtime JWT carries tak1_scope & sub=customerId
    assert.ok(tokens.realtimeJwt);
    const rtClaims = await verifyHs256Jwt<{ sub: string; tak1_scope: string; role: string }>(
      tokens.realtimeJwt!,
      supabaseJwtSecret,
      1_700_000_100
    );
    assert.equal(rtClaims?.sub, customerId);
    assert.equal(rtClaims?.tak1_scope, "support_customer");
    assert.equal(rtClaims?.role, "authenticated");
  });

  it("verifies constant-time session secret hashing", async () => {
    const h1 = await sha256Hex("cust:secret-1:pepper");
    const h2 = await sha256Hex("cust:secret-1:pepper");
    const h3 = await sha256Hex("cust:wrong:pepper");
    assert.equal(timingSafeEqualStrings(h1, h2), true);
    assert.equal(timingSafeEqualStrings(h1, h3), false);
  });
});
