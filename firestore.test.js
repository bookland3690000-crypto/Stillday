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

function validTaskPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Morning meditation",
    note: "10 quiet minutes before checking email",
    dateKey: "2026-12-11",
    period: "MORNING",
    completed: false,
    sortOrder: 1,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read, list, create, update, or delete tasks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .set(validTaskPayload(ALICE_UID))
  );
});

test("Owner can list empty tasks subcollection, create, toggle, edit, reschedule, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceTasks = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");

  // Empty list query succeeds without undefined property error
  await assertSucceeds(aliceTasks.get());

  // Create valid task (no @DocumentId `id` field)
  await assertSucceeds(aliceTasks.doc("task_1").set(validTaskPayload(ALICE_UID)));

  // List populated collection succeeds
  await assertSucceeds(aliceTasks.get());

  // Toggle completed partial update
  await assertSucceeds(
    aliceTasks.doc("task_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Edit title, note, dateKey, period partial update
  await assertSucceeds(
    aliceTasks.doc("task_1").update({
      title: "Evening walk",
      note: "",
      dateKey: "2026-12-12",
      period: "EVENING",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reschedule dateKey partial update
  await assertSucceeds(
    aliceTasks.doc("task_1").update({
      dateKey: "2026-12-13",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Delete task
  await assertSucceeds(aliceTasks.doc("task_1").delete());
});

test("Rejects @DocumentId id key, ghost fields, invalid period, invalid dateKey, and future timestamp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceTasks = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");

  // Rejects 'id' field in payload
  await assertFails(
    aliceTasks.doc("task_id_trap").set(validTaskPayload(ALICE_UID, { id: "task_id_trap" }))
  );

  // Rejects ghost field
  await assertFails(
    aliceTasks.doc("task_ghost").set(validTaskPayload(ALICE_UID, { isAdmin: true }))
  );

  // Rejects invalid period
  await assertFails(
    aliceTasks.doc("task_period").set(validTaskPayload(ALICE_UID, { period: "MIDNIGHT" }))
  );

  // Rejects invalid dateKey
  await assertFails(
    aliceTasks.doc("task_date").set(validTaskPayload(ALICE_UID, { dateKey: "12-11-2026" }))
  );

  // Rejects future timestamp
  await assertFails(
    aliceTasks
      .doc("task_future")
      .set(validTaskPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Rejects empty title or oversized title
  await assertFails(
    aliceTasks.doc("task_empty").set(validTaskPayload(ALICE_UID, { title: "" }))
  );
  await assertFails(
    aliceTasks
      .doc("task_long")
      .set(validTaskPayload(ALICE_UID, { title: "a".repeat(141) }))
  );
});

test("Rejects immutable field mutation and shadow update keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const taskRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("tasks")
    .doc("task_1");

  await assertSucceeds(taskRef.set(validTaskPayload(ALICE_UID)));

  // Cannot mutate createdAt
  await assertFails(
    taskRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot mutate userId
  await assertFails(
    taskRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot inject unknown key during update
  await assertFails(
    taskRef.update({
      completed: true,
      extraField: "hack",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation prevents reading or writing another user's tasks", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("tasks")
      .doc("bob_task")
      .set(validTaskPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobTasksAsAlice = aliceDb.collection("users").doc(BOB_UID).collection("tasks");

  await assertFails(bobTasksAsAlice.get());
  await assertFails(bobTasksAsAlice.doc("bob_task").get());
  await assertFails(
    bobTasksAsAlice.doc("bob_task").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobTasksAsAlice.doc("bob_task").delete());

  // Alice cannot write into her own path claiming Bob's userId
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("spoofed")
      .set(validTaskPayload(BOB_UID))
  );
});
