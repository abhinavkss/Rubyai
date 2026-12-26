const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ruby_01";
const BOB_UID = "bob_ruby_02";
const DATABASE_ID = "ai-studio-android-rubyaifu-15203ad4-3993-4d36-ba10-ab75b98051ce";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users cannot read or write any Ruby AI subcollection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/memories`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/codeFiles`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").set({
      userId: ALICE_UID,
      fact: "Likes dark themes",
      category: "PREFERENCE",
      approved: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, update, list, and delete conversations and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Empty list query succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/conversations`).get());

  // Create conversation (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").set({
      userId: ALICE_UID,
      title: "Morning Briefing",
      lastMessagePreview: "Good morning!",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").update({
      lastMessagePreview: "Weather is sunny",
      messageCount: 2,
      updatedAt: updated,
    })
  );

  // Reject mutating createdAt or injecting ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_ghost").set({
      id: "conv_ghost",
      userId: ALICE_UID,
      title: "Bad ID Field",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create message without optional actionSummary
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_1").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      content: "Hey Ruby, kaise ho?",
      emotion: "IDLE",
      createdAt: created,
    })
  );

  // Create assistant message with actionSummary
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_2").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "ASSISTANT",
      content: "Main bilkul badhiya hoon! Flashlight on kar di hai.",
      emotion: "HAPPY",
      actionSummary: "Turned flashlight ON",
      createdAt: updated,
    })
  );

  // Messages are immutable
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_1").update({
      content: "Tampered",
    })
  );

  // Reject invalid emotion enum
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_3").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "ASSISTANT",
      content: "Oops",
      emotion: "ANGRY",
      createdAt: updated,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_future").set({
      userId: ALICE_UID,
      title: "Future",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or writing Alice's data", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection(`users/${ALICE_UID}/memories`).doc("mem_1").set({
      userId: ALICE_UID,
      fact: "User prefers Hinglish replies",
      category: "PREFERENCE",
      approved: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection(`users/${ALICE_UID}/codeFiles`).doc("file_1").set({
      userId: ALICE_UID,
      fileName: "index.html",
      language: "HTML",
      content: "<h1>Hello</h1>",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/memories`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/codeFiles`).doc("file_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/codeFiles`).doc("file_1").update({
      content: "hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Memories and codeFiles validate bounds, enums, and partial updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").set({
      userId: ALICE_UID,
      fact: "Prefers dark mode and Python",
      category: "PREFERENCE",
      approved: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/memories`).doc("mem_1").update({
      fact: "Prefers dark mode, Python, and Kotlin",
      category: "WORK",
      approved: true,
      updatedAt: updated,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/memories`).doc("mem_bad").set({
      userId: ALICE_UID,
      fact: "x".repeat(501),
      category: "GENERAL",
      approved: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/codeFiles`).doc("file_1").set({
      userId: ALICE_UID,
      fileName: "app.py",
      language: "PYTHON",
      content: "print('Namaste Ruby!')",
      explanation: "Simple greeting script",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/codeFiles`).doc("file_1").update({
      content: "print('Hello from Ruby AI!')",
      updatedAt: updated,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/codeFiles`).doc("file_bad_lang").set({
      userId: ALICE_UID,
      fileName: "script.rb",
      language: "RUBY_UNKNOWN",
      content: "puts 'hi'",
      createdAt: created,
      updatedAt: created,
    })
  );
});
