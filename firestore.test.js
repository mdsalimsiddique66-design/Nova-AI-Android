const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_shis_123";
const BOB_UID = "bob_shis_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validChatPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "What is photosynthesis?",
    lastMessagePreview: "Explain photosynthesis simply.",
    language: "en",
    messageCount: 1,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validMessagePayload(uid, chatId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    chatId,
    role: "user",
    text: "সালোকসংশ্লেষণ কী? সহজ ভাষায় ব্যাখ্যা করো।",
    sequence: 0,
    createdAt: now,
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

test("Default deny blocks arbitrary top-level collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("chats").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("secrets").doc("k").set({ v: 1 }));
});

test("Unauthenticated user cannot read or write chats or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("chats").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("chat_1")
      .set(validChatPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("chat_1")
      .collection("messages")
      .get()
  );
});

test("Owner can list empty chats and messages collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .orderBy("updatedAt", "desc")
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("chat_empty")
      .collection("messages")
      .orderBy("sequence", "asc")
      .get()
  );
});

test("Owner can atomically create chat and first Bengali message in WriteBatch", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("chat_bn_1");
  const msgRef = chatRef.collection("messages").doc("msg_1");

  const batch = aliceDb.batch();
  batch.set(
    chatRef,
    validChatPayload(ALICE_UID, {
      title: "সালোকসংশ্লেষণ কী?",
      lastMessagePreview: "সালোকসংশ্লেষণ কী? সহজ ভাষায় ব্যাখ্যা করো।",
      language: "bn",
      messageCount: 1,
    })
  );
  batch.set(msgRef, validMessagePayload(ALICE_UID, "chat_bn_1"));
  await assertSucceeds(batch.commit());

  await assertSucceeds(chatRef.get());
  await assertSucceeds(msgRef.get());
});

test("Orphaned message creation without parent chat is rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("nonexistent_chat")
      .collection("messages")
      .doc("msg_orphan")
      .set(validMessagePayload(ALICE_UID, "nonexistent_chat"))
  );
});

test("Owner can append model response and partially update chat preview", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("chat_1");

  await assertSucceeds(chatRef.set(validChatPayload(ALICE_UID)));

  // Append model message
  await assertSucceeds(
    chatRef.collection("messages").doc("msg_model").set(
      validMessagePayload(ALICE_UID, "chat_1", {
        role: "model",
        text: "Photosynthesis is the process plants use to make food from sunlight.",
        sequence: 1,
      })
    )
  );

  // Action: update preview & messageCount
  await assertSucceeds(
    chatRef.update({
      lastMessagePreview: "Photosynthesis is the process plants use...",
      messageCount: 2,
      language: "en",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action: rename chat
  await assertSucceeds(
    chatRef.update({
      title: "Biology: Photosynthesis",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Shadow fields, @DocumentId id field, immutable edits, and future timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats");

  // Reject ghost field
  await assertFails(
    chatsCol.doc("chat_ghost").set(validChatPayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject redundant `id` field
  await assertFails(
    chatsCol.doc("chat_with_id").set(validChatPayload(ALICE_UID, { id: "chat_with_id" }))
  );

  // Reject future timestamp
  await assertFails(
    chatsCol.doc("chat_future").set(
      validChatPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Accept valid global ISO language codes (Hindi, Arabic, French, Japanese, Chinese)
  await assertSucceeds(
    chatsCol.doc("chat_lang_hi").set(validChatPayload(ALICE_UID, { language: "hi" }))
  );
  await assertSucceeds(
    chatsCol.doc("chat_lang_ar").set(validChatPayload(ALICE_UID, { language: "ar" }))
  );
  await assertSucceeds(
    chatsCol.doc("chat_lang_fr").set(validChatPayload(ALICE_UID, { language: "fr" }))
  );
  await assertSucceeds(
    chatsCol.doc("chat_lang_ja").set(validChatPayload(ALICE_UID, { language: "ja" }))
  );

  // Reject malformed / oversized language code
  await assertFails(
    chatsCol.doc("chat_lang_bad").set(validChatPayload(ALICE_UID, { language: "INVALID_123!" }))
  );
  await assertFails(
    chatsCol.doc("chat_lang_short").set(validChatPayload(ALICE_UID, { language: "x" }))
  );

  // Reject oversized title
  await assertFails(
    chatsCol.doc("chat_big").set(validChatPayload(ALICE_UID, { title: "a".repeat(121) }))
  );

  // Reject immutable field mutation on update
  await assertSucceeds(chatsCol.doc("chat_ok").set(validChatPayload(ALICE_UID)));
  await assertFails(
    chatsCol.doc("chat_ok").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    chatsCol.doc("chat_ok").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner can edit text of own user message, but cannot mutate immutable fields or model messages
  const msgRef = chatsCol.doc("chat_ok").collection("messages").doc("msg_1");
  await assertSucceeds(msgRef.set(validMessagePayload(ALICE_UID, "chat_ok")));
  await assertFails(msgRef.update({ text: "Tampered role", role: "model" }));
  await assertFails(msgRef.update({ text: "Tampered seq", sequence: 99 }));
  await assertFails(msgRef.update({ text: "" }));
  await assertFails(msgRef.update({ text: "a".repeat(32001) }));
  await assertFails(msgRef.update({ text: "Ghost key", extra: true }));

  // Reject invalid message role
  await assertFails(
    chatsCol
      .doc("chat_ok")
      .collection("messages")
      .doc("msg_bad_role")
      .set(validMessagePayload(ALICE_UID, "chat_ok", { role: "system" }))
  );
});

test("Cross-user isolation blocks Bob from reading, writing, or deleting Alice's data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("alice_chat");
  await assertSucceeds(chatRef.set(validChatPayload(ALICE_UID)));
  await assertSucceeds(
    chatRef
      .collection("messages")
      .doc("alice_msg")
      .set(validMessagePayload(ALICE_UID, "alice_chat"))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceChatAsBob = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("alice_chat");

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("chats").get()
  );
  await assertFails(aliceChatAsBob.get());
  await assertFails(
    aliceChatAsBob.update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceChatAsBob.delete());
  await assertFails(aliceChatAsBob.collection("messages").get());
  await assertFails(aliceChatAsBob.collection("messages").doc("alice_msg").delete());

  // Spoofed userId inside Bob's own path also rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("chats")
      .doc("spoof")
      .set(validChatPayload(ALICE_UID))
  );
});

test("Owner can delete messages and clear chat session", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("chat_del");
  const msgRef = chatRef.collection("messages").doc("msg_del");

  await assertSucceeds(chatRef.set(validChatPayload(ALICE_UID)));
  await assertSucceeds(msgRef.set(validMessagePayload(ALICE_UID, "chat_del")));
  await assertSucceeds(msgRef.delete());
  await assertSucceeds(chatRef.delete());
});

test("Owner can pin and unpin chats (including legacy docs without pinned) while invalid types are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("chat_pin_test");

  // Legacy doc without pinned field still succeeds
  await assertSucceeds(chatRef.set(validChatPayload(ALICE_UID)));

  // Pinning adds boolean pinned field
  await assertSucceeds(
    chatRef.update({
      pinned: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Unpinning toggles back to false
  await assertSucceeds(
    chatRef.update({
      pinned: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Non-boolean pinned rejected
  await assertFails(
    chatRef.update({
      pinned: "yes",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // New doc created with pinned: false succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("chat_pin_new")
      .set(validChatPayload(ALICE_UID, { pinned: false }))
  );

  // Cross-user pin attempt rejected
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("chat_pin_test")
      .update({ pinned: true, updatedAt: new Date(Date.now() - 50) })
  );
});

test("Owner can edit user message text (including Bengali & multiline) and truncate later messages; model edits and cross-user edits are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const chatRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chats")
    .doc("chat_edit_1");
  const userMsgRef = chatRef.collection("messages").doc("msg_u0");
  const modelMsgRef = chatRef.collection("messages").doc("msg_m1");

  await assertSucceeds(chatRef.set(validChatPayload(ALICE_UID, { messageCount: 2 })));
  await assertSucceeds(userMsgRef.set(validMessagePayload(ALICE_UID, "chat_edit_1", { role: "user", sequence: 0 })));
  await assertSucceeds(
    modelMsgRef.set(
      validMessagePayload(ALICE_UID, "chat_edit_1", {
        role: "model",
        text: "Original AI response.",
        sequence: 1,
      })
    )
  );

  // Model responses remain strictly immutable
  await assertFails(modelMsgRef.update({ text: "Altered AI reply" }));

  // Cross-user (Bob) cannot edit Alice's user message
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chats")
      .doc("chat_edit_1")
      .collection("messages")
      .doc("msg_u0")
      .update({ text: "Bob hijacked prompt" })
  );

  // Mirror Kotlin editUserMessageAndTruncateAfter WriteBatch (update user text, delete model reply, update chat doc)
  const batch = aliceDb.batch();
  batch.update(userMsgRef, {
    text: "সালোকসংশ্লেষণ ও শ্বসনের পার্থক্য কী?\nসহজ ভাষায় ৩টি পয়েন্ট লিখো।",
  });
  batch.delete(modelMsgRef);
  batch.update(chatRef, {
    title: "সালোকসংশ্লেষণ ও শ্বসনের পার্থক্য কী?",
    lastMessagePreview: "সালোকসংশ্লেষণ ও শ্বসনের পার্থক্য কী? সহজ ভাষায় ৩টি পয়েন্ট লিখো।",
    messageCount: 1,
    language: "bn",
    updatedAt: new Date(Date.now() - 100),
  });
  await assertSucceeds(batch.commit());
});


