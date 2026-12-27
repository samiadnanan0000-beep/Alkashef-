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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validReviewPayload(userId, created = new Date(Date.now() - 5000)) {
  return {
    userId,
    title: "إعلان إطلاق منتج جديد",
    preset: "INSTAGRAM_POST",
    strictness: "COMPREHENSIVE",
    detectedLanguage: "العربية / English",
    overallScore: 78,
    spellingScore: 70,
    logicScore: 85,
    resolutionScore: 90,
    dimensionsScore: 95,
    visualDesignScore: 80,
    summary: "التصميم متناسق إجمالاً مع خطأين إملائيين يحتاجان للتعديل.",
    readinessVerdict: "NEEDS_FIXES",
    specs: {
      widthPx: 1080,
      heightPx: 1080,
      fileSizeBytes: 512000,
      aspectRatioLabel: "1:1",
      sharpnessScore: 88,
      clarityLabel: "واضح جداً",
      megapixels: 1.17,
      socialReady: true,
      printA4Ready: false,
    },
    recommendations: ["تصحيح الهمزة في العنوان الرئيسي", "رفع تباين النص الفرعي"],
    issues: [
      {
        issueId: "iss_1",
        pinNumber: 1,
        category: "SPELLING",
        severity: "CRITICAL",
        language: "العربية",
        originalText: "الاطلاق",
        suggestedFix: "الإطلاق",
        explanation: "همزة قطع واجبة في مصدر الفعل الرباعي.",
        reviewQuestion: "هل تريد اعتماد التصحيح إلى «الإطلاق»؟",
        boxX1: 120,
        boxY1: 180,
        boxX2: 460,
        boxY2: 260,
        status: "PENDING",
      },
    ],
    unresolvedCount: 1,
    criticalCount: 1,
    localImageUri: "content://media/picker/0/123",
    contextNote: "حملة رمضان",
    createdAt: created,
    updatedAt: created,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write reviews", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/reviews`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/reviews`).doc("rev_1").set(validReviewPayload(ALICE_UID)));
});

test("Owner can create, list, partial update, and delete review; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Empty list allowed for owner, denied for other user
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/reviews`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/reviews`).get());

  // Create aligned Kotlin payload (no id field)
  const docRef = aliceDb.collection(`users/${ALICE_UID}/reviews`).doc("rev_1");
  await assertSucceeds(docRef.set(validReviewPayload(ALICE_UID)));

  // Reject extra @DocumentId 'id' field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/reviews`).doc("rev_2").set({
      ...validReviewPayload(ALICE_UID),
      id: "rev_2",
    })
  );

  // Reject invalid future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/reviews`).doc("rev_future").set(
      validReviewPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Partial update on allowed mutable fields succeeds
  await assertSucceeds(
    docRef.update({
      unresolvedCount: 0,
      readinessVerdict: "READY",
      issues: [
        {
          issueId: "iss_1",
          pinNumber: 1,
          category: "SPELLING",
          severity: "CRITICAL",
          language: "العربية",
          originalText: "الاطلاق",
          suggestedFix: "الإطلاق",
          explanation: "همزة قطع واجبة.",
          reviewQuestion: "اعتماد؟",
          boxX1: 120,
          boxY1: 180,
          boxX2: 460,
          boxY2: 260,
          status: "ACCEPTED",
        },
      ],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable field mutation (createdAt) & ghost field
  await assertFails(docRef.update({ createdAt: new Date(Date.now() - 500), updatedAt: new Date(Date.now() - 500) }));
  await assertFails(docRef.update({ isAdmin: true, updatedAt: new Date(Date.now() - 500) }));

  // Bob cannot get/update/delete Alice's review
  const bobRef = bobDb.collection(`users/${ALICE_UID}/reviews`).doc("rev_1");
  await assertFails(bobRef.get());
  await assertFails(bobRef.update({ title: "hijack", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobRef.delete());

  // Messages subcollection checks
  const aliceMsgRef = aliceDb.collection(`users/${ALICE_UID}/reviews/rev_1/messages`).doc("msg_1");
  await assertSucceeds(
    aliceMsgRef.set({
      userId: ALICE_UID,
      role: "USER",
      text: "هل هذا الخط واضح للطباعة؟",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/reviews/rev_1/messages`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/reviews/rev_1/messages`).get());
  await assertFails(aliceMsgRef.update({ text: "tampered" }));

  // Owner can delete
  await assertSucceeds(aliceMsgRef.delete());
  await assertSucceeds(docRef.delete());
});

test("Rejects invalid score bounds and spoofed userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/reviews`).doc("rev_spoof").set(validReviewPayload(BOB_UID))
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/reviews`).doc("rev_bad_score").set({
      ...validReviewPayload(ALICE_UID),
      overallScore: 150,
    })
  );
});
