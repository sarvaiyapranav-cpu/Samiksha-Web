const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const VALID_RECORD_ID = "0123456789abcdef0123456789abcdef";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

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

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test("Unauthenticated users cannot read or write vault config or encrypted records", async () => {
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(anonDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").get());
  await assertFails(anonDb.collection("users").doc(ALICE_UID).collection("records").get());
  await assertFails(
    anonDb.collection("users").doc(ALICE_UID).collection("records").doc(VALID_RECORD_ID).set({
      v: 1,
      iv: "AAAAAAAAAAAAAAAA",
      ct: "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation: Bob cannot read, update, or delete Alice's vault or encrypted records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").set({
      version: 1,
      algorithm: "PBKDF2-SHA256-AES-256-GCM",
      iterations: 250000,
      saltBase64: "MTIzNDU2Nzg5MDEyMzQ1Ng==",
      verifierIvBase64: "MTIzNDU2Nzg5MDEy",
      verifierCiphertextBase64: "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo0NTY3ODkw",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc(VALID_RECORD_ID).set({
      v: 1,
      iv: "MTIzNDU2Nzg5MDEy",
      ct: "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo0NTY3ODkw",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("records").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("records").doc(VALID_RECORD_ID).update({
      iv: "OTg3NjU0MzIxMDk4",
      ct: "WlZYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkE=",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("records").doc(VALID_RECORD_ID).delete()
  );
});

test("Vault config & opaque encrypted records validate strict schema, hex IDs, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const future = new Date(Date.now() + 60000);

  const vaultRef = aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config");
  await assertSucceeds(
    vaultRef.set({
      version: 1,
      algorithm: "PBKDF2-SHA256-AES-256-GCM",
      iterations: 250000,
      saltBase64: "MTIzNDU2Nzg5MDEyMzQ1Ng==",
      verifierIvBase64: "MTIzNDU2Nzg5MDEy",
      verifierCiphertextBase64: "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo0NTY3ODkw",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject weak iterations or wrong vault doc ID
  await assertFails(
    vaultRef.update({
      iterations: 1000,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("other").set({
      version: 1,
      algorithm: "PBKDF2-SHA256-AES-256-GCM",
      iterations: 250000,
      saltBase64: "MTIzNDU2Nzg5MDEyMzQ1Ng==",
      verifierIvBase64: "MTIzNDU2Nzg5MDEy",
      verifierCiphertextBase64: "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo0NTY3ODkw",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Encrypted record CRUD
  const recRef = aliceDb.collection("users").doc(ALICE_UID).collection("records").doc(VALID_RECORD_ID);
  await assertSucceeds(
    recRef.set({
      v: 1,
      iv: "MTIzNDU2Nzg5MDEy",
      ct: "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo0NTY3ODkw",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    recRef.update({
      v: 1,
      iv: "OTg3NjU0MzIxMDk4",
      ct: "WlZYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkE=",
      updatedAt: updated,
    })
  );

  // Reject non-hex/readable record IDs, plaintext extra fields, future timestamps, and createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("2026-12-28__core_krodh").set({
      v: 1,
      iv: "MTIzNDU2Nzg5MDEy",
      ct: "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo0NTY3ODkw",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    recRef.update({
      iv: "OTg3NjU0MzIxMDk4",
      ct: "WlZYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkE=",
      note: "plaintext leak",
      updatedAt: updated,
    })
  );
  await assertFails(
    recRef.update({
      iv: "OTg3NjU0MzIxMDk4",
      ct: "WlZYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkE=",
      updatedAt: future,
    })
  );
  await assertFails(
    recRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  await assertSucceeds(recRef.delete());
});

test("Legacy plaintext collections reject all new writes while allowing owner cleanup", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("2026-12-28").set({
      dateIso: "2026-12-28",
      note: "Should be blocked in plaintext",
      updatedAtMillis: 1700000000000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scores").doc("2026-12-28__core_krodh").set({
      categoryId: "core_krodh",
      dateIso: "2026-12-28",
      score: 7,
      updatedAtMillis: 1700000000000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notes").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("2026-12-28").delete()
  );
});
