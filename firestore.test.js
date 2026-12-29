const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, ts) {
  return {
    userId: uid,
    businessName: "Acme Studio Interiors",
    gstNumber: "27AAAAA0000A1Z5",
    address: "100 Commerce Avenue, Mumbai - 400001",
    email: "billing@acmestudio.example",
    phonePrimary: "+91 9800000001",
    phoneSecondary: "",
    supportPhone: "+91 9800000002",
    supportEmail: "support@acmestudio.example",
    invoicePrefix: "INV",
    nextInvoiceNumber: 1,
    defaultCurrency: "INR",
    defaultTax1Label: "CGST",
    defaultTax1Rate: 9.0,
    defaultTax2Label: "SGST",
    defaultTax2Rate: 9.0,
    useDualTax: true,
    terms: [
      "All goods and services are non-returnable and non-refundable.",
      "Payment must be made within 15 days from the invoice date.",
    ],
    signatoryLabel: "Authorised Signature",
    logoBase64: "",
    watermarkEnabled: true,
    recurringRemindersEnabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCustomerPayload(uid, ts) {
  return {
    userId: uid,
    accountName: "Horizon Builders Pvt Ltd",
    registeredAddress: "42 Park Lane, Bengaluru - 560001",
    shippingAddress: "Site Office B, Whitefield, Bengaluru",
    panNumber: "AAAAA0000A",
    gstNumber: "29AAAAA0000A1Z5",
    phone: "+91 9811111111",
    email: "accounts@horizon.example",
    preferredCurrency: "INR",
    notes: "Net 15 preferred",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validInvoicePayload(uid, ts) {
  return {
    userId: uid,
    invoiceNumber: "INV-2026-0001",
    issueDateMillis: 1763942400000,
    dueDateMillis: 1765238400000,
    status: "PENDING",
    currencyCode: "INR",
    customerId: "cust_1",
    customerName: "Horizon Builders Pvt Ltd",
    customerRegisteredAddress: "42 Park Lane, Bengaluru - 560001",
    customerShippingAddress: "Site Office B, Whitefield, Bengaluru",
    customerPan: "AAAAA0000A",
    customerGst: "29AAAAA0000A1Z5",
    customerPhone: "+91 9811111111",
    customerEmail: "accounts@horizon.example",
    businessName: "Acme Studio Interiors",
    businessGst: "27AAAAA0000A1Z5",
    businessAddress: "100 Commerce Avenue, Mumbai - 400001",
    businessEmail: "billing@acmestudio.example",
    businessPhones: "+91 9800000001",
    supportPhone: "+91 9800000002",
    supportEmail: "support@acmestudio.example",
    signatoryLabel: "Authorised Signature",
    items: [
      { description: "Conference Table", quantity: 1.0, unitPrice: 8000.0, amount: 8000.0 },
      { description: "Wooden Frame", quantity: 3.0, unitPrice: 2600.0, amount: 7800.0 },
    ],
    subtotal: 15800.0,
    tax1Label: "CGST",
    tax1Rate: 9.0,
    tax1Amount: 1422.0,
    tax2Label: "SGST",
    tax2Rate: 9.0,
    tax2Amount: 1422.0,
    useDualTax: true,
    grandTotal: 18644.0,
    amountInWords: "Rupees Eighteen Thousand Six Hundred Forty-Four Only",
    terms: ["Payment must be made within 15 days from the invoice date."],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validQuotationPayload(uid, ts) {
  return {
    userId: uid,
    quotationNumber: "QTN-2026-0001",
    issueDateMillis: 1763942400000,
    validUntilMillis: 1765238400000,
    status: "DRAFT",
    currencyCode: "INR",
    customerId: "cust_1",
    customerName: "Horizon Builders Pvt Ltd",
    customerRegisteredAddress: "42 Park Lane, Bengaluru - 560001",
    customerShippingAddress: "Site Office B, Whitefield, Bengaluru",
    customerPan: "AAAAA0000A",
    customerGst: "29AAAAA0000A1Z5",
    customerPhone: "+91 9811111111",
    customerEmail: "accounts@horizon.example",
    businessName: "Acme Studio Interiors",
    businessGst: "27AAAAA0000A1Z5",
    businessAddress: "100 Commerce Avenue, Mumbai - 400001",
    businessEmail: "billing@acmestudio.example",
    businessPhones: "+91 9800000001",
    supportPhone: "+91 9800000002",
    supportEmail: "support@acmestudio.example",
    signatoryLabel: "Authorised Signature",
    items: [
      { description: "Conference Table", quantity: 1.0, unitPrice: 8000.0, amount: 8000.0 },
    ],
    subtotal: 8000.0,
    tax1Label: "CGST",
    tax1Rate: 9.0,
    tax1Amount: 720.0,
    tax2Label: "SGST",
    tax2Rate: 9.0,
    tax2Amount: 720.0,
    useDualTax: true,
    nonGst: false,
    grandTotal: 9440.0,
    amountInWords: "Rupees Nine Thousand Four Hundred Forty Only",
    terms: ["This quotation is valid for 15 days from the date of issue."],
    notes: "Prices include standard delivery in Mumbai.",
    convertedInvoiceId: "",
    convertedInvoiceNumber: "",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTaxPresetPayload(uid, ts) {
  return {
    userId: uid,
    name: "India Standard GST (18%)",
    region: "India (Local)",
    currencyCode: "INR",
    tax1Label: "CGST",
    tax1Rate: 9.0,
    tax2Label: "SGST",
    tax2Rate: 9.0,
    useDualTax: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRecurringPayload(uid, ts) {
  return {
    userId: uid,
    title: "Monthly Interior Retainer",
    customerId: "cust_1",
    customerName: "Horizon Builders Pvt Ltd",
    currencyCode: "INR",
    frequency: "MONTHLY",
    nextDueDateMillis: 1766534400000,
    lastGeneratedDateMillis: 0,
    active: true,
    items: [
      { description: "Design Consultation", quantity: 1.0, unitPrice: 25000.0, amount: 25000.0 },
    ],
    tax1Label: "CGST",
    tax1Rate: 9.0,
    tax2Label: "SGST",
    tax2Rate: 9.0,
    useDualTax: true,
    estimatedTotal: 29500.0,
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("profile").doc("business").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("invoices").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("quotations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("taxPresets").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recurringSchedules").get());

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("customers").doc("c1").set(validCustomerPayload(ALICE_UID, ts))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv1").set(validInvoicePayload(ALICE_UID, ts))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("quotations").doc("qtn1").set(validQuotationPayload(ALICE_UID, ts))
  );
});

test("Owner can CRUD BusinessProfile and rejects ghost fields or invalid profileId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("business");

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID, created)));
  await assertSucceeds(profileRef.get());
  await assertSucceeds(
    profileRef.update({
      businessName: "Updated Interiors",
      nextInvoiceNumber: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject wrong profileId
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("other").set(validProfilePayload(ALICE_UID, created))
  );

  // Reject immutable createdAt change
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can CRUD Customers, Invoices, TaxPresets, and RecurringSchedules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Customer
  const custRef = aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1");
  await assertSucceeds(custRef.set(validCustomerPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertSucceeds(custRef.update({ phone: "+91 9822222222", updatedAt: updated }));

  // Invoice
  const invRef = aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1");
  await assertSucceeds(invRef.set(validInvoicePayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("invoices").get());
  await assertSucceeds(invRef.update({ status: "PAID", updatedAt: updated }));

  // TaxPreset
  const presetRef = aliceDb.collection("users").doc(ALICE_UID).collection("taxPresets").doc("preset_1");
  await assertSucceeds(presetRef.set(validTaxPresetPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("taxPresets").get());
  await assertSucceeds(presetRef.update({ tax1Rate: 6.0, tax2Rate: 6.0, updatedAt: updated }));

  // RecurringSchedule
  const recRef = aliceDb.collection("users").doc(ALICE_UID).collection("recurringSchedules").doc("rec_1");
  await assertSucceeds(recRef.set(validRecurringPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recurringSchedules").get());
  await assertSucceeds(recRef.update({ active: false, updatedAt: updated }));
  await assertSucceeds(recRef.update({ nextDueDateMillis: 1769126400000, lastGeneratedDateMillis: 1766534400000, updatedAt: updated }));

  // Deletes
  await assertSucceeds(recRef.delete());
  await assertSucceeds(presetRef.delete());
  await assertSucceeds(invRef.delete());
  await assertSucceeds(custRef.delete());
});

test("Cross-user isolation: Bob cannot read or mutate Alice's data", async () => {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("profile").doc("business").set(validProfilePayload(ALICE_UID, ts));
    await db.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").set(validCustomerPayload(ALICE_UID, ts));
    await db.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").set(validInvoicePayload(ALICE_UID, ts));
    await db.collection("users").doc(ALICE_UID).collection("recurringSchedules").doc("rec_1").set(validRecurringPayload(ALICE_UID, ts));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profile").doc("business").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").update({ status: "PAID", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recurringSchedules").doc("rec_1").delete());
});

test("Security bounds reject future timestamps, invalid enums, empty items, and @DocumentId id key", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const future = new Date(Date.now() + 60000);
  const validTs = new Date(Date.now() - 2000);

  // Future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("c_future").set(validCustomerPayload(ALICE_UID, future))
  );

  // Invalid invoice status
  const badStatus = validInvoicePayload(ALICE_UID, validTs);
  badStatus.status = "CANCELLED_HACK";
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_bad").set(badStatus)
  );

  // Empty invoice items
  const emptyItems = validInvoicePayload(ALICE_UID, validTs);
  emptyItems.items = [];
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_empty").set(emptyItems)
  );

  // @DocumentId `id` field must not be stored in body
  const withIdField = validCustomerPayload(ALICE_UID, validTs);
  withIdField.id = "c_extra_id";
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("c_extra_id").set(withIdField)
  );

  // Invalid recurring frequency
  const badFreq = validRecurringPayload(ALICE_UID, validTs);
  badFreq.frequency = "DAILY";
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recurringSchedules").doc("rec_bad").set(badFreq)
  );
});

test("Supports Non-GST invoices, VOID status, and independent Non-GST numbering counter", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Profile with Non-GST numbering series fields
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("business");
  const profilePayload = {
    ...validProfilePayload(ALICE_UID, created),
    nonGstPrefix: "BILL",
    nextNonGstInvoiceNumber: 1,
  };
  await assertSucceeds(profileRef.set(profilePayload));
  await assertSucceeds(
    profileRef.update({
      nextNonGstInvoiceNumber: 2,
      updatedAt: updated,
    })
  );

  // Reject invalid Non-GST sequence counter (<= 0)
  await assertFails(
    profileRef.update({
      nextNonGstInvoiceNumber: 0,
      updatedAt: updated,
    })
  );

  // Create Non-GST invoice (no GSTIN, zero taxes, isNonGst: true)
  const nonGstRef = aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("bill_1");
  const nonGstInvoice = {
    ...validInvoicePayload(ALICE_UID, created),
    invoiceNumber: "BILL-0001",
    isNonGst: true,
    customerGst: "",
    businessGst: "",
    tax1Label: "",
    tax1Rate: 0.0,
    tax1Amount: 0.0,
    tax2Label: "",
    tax2Rate: 0.0,
    tax2Amount: 0.0,
    useDualTax: false,
    grandTotal: 15800.0,
  };
  await assertSucceeds(nonGstRef.set(nonGstInvoice));

  // Mark regular GST invoice as VOID
  const gstRef = aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("gst_1");
  await assertSucceeds(gstRef.set(validInvoicePayload(ALICE_UID, created)));
  await assertSucceeds(gstRef.update({ status: "VOID", updatedAt: updated }));
});

test("Supports optional recoveryEmail and linkedLocalUserId with length bounds on BusinessProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("business");
  const payload = {
    ...validProfilePayload(ALICE_UID, created),
    recoveryEmail: "recovery@acmestudio.example",
    linkedLocalUserId: "MAS_ALICE_01",
  };
  await assertSucceeds(profileRef.set(payload));
  await assertSucceeds(
    profileRef.update({
      recoveryEmail: "billing-backup@acmestudio.example",
      linkedLocalUserId: "MAS_ALICE_02",
      updatedAt: updated,
    })
  );

  // Reject oversized recoveryEmail (> 120 chars)
  await assertFails(
    profileRef.update({
      recoveryEmail: "a".repeat(121),
      updatedAt: updated,
    })
  );

  // Reject oversized linkedLocalUserId (> 24 chars)
  await assertFails(
    profileRef.update({
      linkedLocalUserId: "U".repeat(25),
      updatedAt: updated,
    })
  );
});

test("Owner can CRUD Quotations, update conversion state, and isolate quotations per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Profile quotation sequence update
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("business");
  await assertSucceeds(
    profileRef.set({
      ...validProfilePayload(ALICE_UID, created),
      quotationPrefix: "QTN",
      nextQuotationNumber: 1,
    })
  );
  await assertSucceeds(profileRef.update({ nextQuotationNumber: 2, updatedAt: updated }));

  // Owner CRUD on Quotation
  const quoteRef = aliceDb.collection("users").doc(ALICE_UID).collection("quotations").doc("qtn_1");
  await assertSucceeds(quoteRef.set(validQuotationPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("quotations").get());
  await assertSucceeds(quoteRef.update({ status: "SENT", updatedAt: updated }));
  await assertSucceeds(
    quoteRef.update({
      status: "CONVERTED",
      convertedInvoiceId: "inv_1",
      convertedInvoiceNumber: "INV-2026-0001",
      updatedAt: updated,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("quotations").doc("qtn_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("quotations").doc("qtn_1").delete());

  // Validation checks: invalid status, empty items, and ghost field
  const badStatus = validQuotationPayload(ALICE_UID, created);
  badStatus.status = "EXPIRED"; // dynamically computed client-side, never persisted directly
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("quotations").doc("q_bad").set(badStatus));

  const emptyItems = validQuotationPayload(ALICE_UID, created);
  emptyItems.items = [];
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("quotations").doc("q_empty").set(emptyItems));

  await assertSucceeds(quoteRef.delete());
});


