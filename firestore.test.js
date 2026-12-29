const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner";
const BOB_UID = "bob_respondent";
const CHARLIE_UID = "charlie_other";
const ADMIN_EMAIL = "h43426779@gmail.com";
const ADMIN_UID = "admin_uid_1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function makeForm(ownerId = ALICE_UID, overrides = {}) {
  const ts = pastDate(10000);
  return {
    ownerId,
    ownerName: "Alice",
    title: "Customer Feedback Survey",
    description: "Tell us how we can improve.",
    category: "Feedback",
    published: true,
    acceptingResponses: true,
    accentHex: "#1E3A8A",
    questionCount: 1,
    responseCount: 0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeQuestion(formId = "form_1", ownerId = ALICE_UID, overrides = {}) {
  const ts = pastDate(10000);
  return {
    formId,
    ownerId,
    published: true,
    title: "How satisfied are you?",
    description: "Select one option.",
    type: "MULTIPLE_CHOICE",
    required: true,
    options: ["Very satisfied", "Neutral", "Unsatisfied"],
    orderIndex: 0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeResponse(formId = "form_1", formOwnerId = ALICE_UID, respondentId = BOB_UID, overrides = {}) {
  return {
    formId,
    formOwnerId,
    respondentId,
    respondentName: "Bob",
    respondentEmail: "bob@example.com",
    answers: { q_1: "Very satisfied" },
    submittedAt: pastDate(2000),
    ...overrides,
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

test("Unauthenticated user cannot read or write forms, questions, or responses", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("forms").where("published", "==", true).get());
  await assertFails(unauthDb.collection("forms").doc("form_1").set(makeForm()));
  await assertFails(unauthDb.collection("forms").doc("form_1").collection("questions").doc("q_1").set(makeQuestion()));
  await assertFails(unauthDb.collection("forms").doc("form_1").collection("responses").doc("r_1").set(makeResponse()));
});

test("User profile: owner can create/update/read; others denied; admin cannot be self-assigned", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      createdAt: ts,
    })
  );
});

test("Form CRUD, draft isolation, shadow field rejection, and future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Valid form creation (no `id` field)
  await assertSucceeds(aliceDb.collection("forms").doc("form_1").set(makeForm(ALICE_UID, { published: false })));

  // Reject draft form read by non-owner
  await assertFails(bobDb.collection("forms").doc("form_1").get());

  // Reject extra `id` field (matches @DocumentId invariant)
  await assertFails(aliceDb.collection("forms").doc("form_bad").set(makeForm(ALICE_UID, { id: "form_bad" })));

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("forms").doc("form_future").set(makeForm(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject ghost shadow field
  await assertFails(
    aliceDb.collection("forms").doc("form_ghost").set(makeForm(ALICE_UID, { isVerified: true }))
  );

  // Owner updates title and publishes
  await assertSucceeds(
    aliceDb.collection("forms").doc("form_1").update({
      title: "Updated Survey",
      published: true,
      updatedAt: pastDate(1000),
    })
  );

  // Bob can now read published form via matching query
  await assertSucceeds(bobDb.collection("forms").where("published", "==", true).get());
  // Bob cannot run unfiltered list query
  await assertFails(bobDb.collection("forms").get());
  // Bob cannot edit or delete Alice's form
  await assertFails(bobDb.collection("forms").doc("form_1").update({ title: "Hacked", updatedAt: pastDate(1000) }));
  await assertFails(bobDb.collection("forms").doc("form_1").delete());
});

test("Batched form + question creation and admin question add/remove", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();

  // Atomic batch create form + question (exercises existsAfter / getAfter)
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("forms").doc("form_1"), makeForm(ALICE_UID));
  batch.set(aliceDb.collection("forms").doc("form_1").collection("questions").doc("q_1"), makeQuestion("form_1", ALICE_UID));
  await assertSucceeds(batch.commit());

  // Respondent can list published questions
  await assertSucceeds(
    bobDb.collection("forms").doc("form_1").collection("questions").where("published", "==", true).get()
  );

  // Respondent cannot add or remove questions
  await assertFails(
    bobDb.collection("forms").doc("form_1").collection("questions").doc("q_2").set(makeQuestion("form_1", BOB_UID))
  );
  await assertFails(
    bobDb.collection("forms").doc("form_1").collection("questions").doc("q_1").delete()
  );

  // Spoofed unverified admin email rejected
  await assertFails(
    spoofedAdminDb.collection("forms").doc("form_1").collection("questions").doc("q_spoof").set(makeQuestion("form_1", ALICE_UID))
  );

  // Verified admin CAN add and remove questions on any form
  await assertSucceeds(
    verifiedAdminDb.collection("forms").doc("form_1").collection("questions").doc("q_admin").set(makeQuestion("form_1", ALICE_UID, { orderIndex: 1, title: "Admin added question" }))
  );
  await assertSucceeds(
    verifiedAdminDb.collection("forms").doc("form_1").collection("questions").doc("q_admin").delete()
  );
});

test("Responses: PII isolation, respondent submission + atomic counter increment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("forms").doc("form_1").set(makeForm(ALICE_UID));
  });

  // Bob submits response and increments responseCount by +1
  const submitBatch = bobDb.batch();
  submitBatch.set(
    bobDb.collection("forms").doc("form_1").collection("responses").doc("resp_1"),
    makeResponse("form_1", ALICE_UID, BOB_UID)
  );
  submitBatch.update(bobDb.collection("forms").doc("form_1"), {
    responseCount: 1,
    updatedAt: pastDate(500),
  });
  await assertSucceeds(submitBatch.commit());

  // Bob cannot jump responseCount by +5
  await assertFails(
    bobDb.collection("forms").doc("form_1").update({
      responseCount: 6,
      updatedAt: pastDate(500),
    })
  );

  // Owner Alice can read & list responses by formOwnerId
  await assertSucceeds(
    aliceDb.collection("forms").doc("form_1").collection("responses").where("formOwnerId", "==", ALICE_UID).get()
  );

  // Bob can read own response
  await assertSucceeds(
    bobDb.collection("forms").doc("form_1").collection("responses").doc("resp_1").get()
  );

  // Charlie cannot read Bob's response (PII isolation)
  await assertFails(
    charlieDb.collection("forms").doc("form_1").collection("responses").doc("resp_1").get()
  );
  await assertFails(
    charlieDb.collection("forms").doc("form_1").collection("responses").where("formOwnerId", "==", ALICE_UID).get()
  );
});
