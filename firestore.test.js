const {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");
const { readFileSync } = require("node:fs");
const { test, before, after, beforeEach } = require("node:test");
const {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  serverTimestamp,
  Timestamp,
} = require("firebase/firestore");

const PROJECT_ID = "gen-lang-client-0485699418";
let testEnv;

function validProject(overrides = {}) {
  return {
    displayName: "sample-compose-app.zip",
    appName: "Sample Compose",
    packageId: "com.example.sample",
    projectTypeLabel: "Android Compose",
    readinessScore: 95,
    fileCount: 24,
    folderCount: 8,
    totalSizeBytes: 128400,
    lastAction: "Synced",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function validPreset(overrides = {}) {
  return {
    name: "Hero Bounce",
    presetType: "SPRING_BOUNCE",
    durationMs: 650,
    dampingRatio: 0.55,
    stiffness: 380,
    kotlinCode: "spring(dampingRatio = 0.55f, stiffness = 380f)",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: readFileSync("firestore.rules", "utf8"),
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv?.cleanup();
});

test("unauthenticated users cannot read or write projects or animations", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.doc("users/alice/projects/p1").get());
  await assertFails(db.doc("users/alice/projects/p1").set(validProject()));
  await assertFails(db.doc("users/alice/animations/a1").get());
  await assertFails(db.doc("users/alice/animations/a1").set(validPreset()));
});

test("owner can create, read, list, update, and delete own project", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const ref = aliceDb.doc("users/alice/projects/p1");
  await assertSucceeds(ref.set(validProject()));
  await assertSucceeds(ref.get());
  await assertSucceeds(aliceDb.collection("users/alice/projects").get());
  await assertSucceeds(
    ref.update({ lastAction: "Built APK (Cloud)", updatedAt: serverTimestamp() })
  );
  await assertSucceeds(ref.delete());
});

test("cross-user access is denied for projects and animations", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc("users/alice/projects/p1").set(validProject({
      createdAt: Timestamp.now(),
      updatedAt: Timestamp.now(),
    }));
    await adminDb.doc("users/alice/animations/a1").set(validPreset({
      createdAt: Timestamp.now(),
      updatedAt: Timestamp.now(),
    }));
  });

  const bobDb = testEnv.authenticatedContext("bob").firestore();
  await assertFails(bobDb.doc("users/alice/projects/p1").get());
  await assertFails(bobDb.collection("users/alice/projects").get());
  await assertFails(bobDb.doc("users/alice/projects/p2").set(validProject()));
  await assertFails(bobDb.doc("users/alice/projects/p1").delete());
  await assertFails(bobDb.doc("users/alice/animations/a1").get());
  await assertFails(bobDb.doc("users/alice/animations/a1").delete());
});

test("project schema validation rejects extra keys, out-of-range score, and immutable createdAt change", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  await assertFails(
    aliceDb.doc("users/alice/projects/bad1").set(validProject({ extraField: "oops" }))
  );
  await assertFails(
    aliceDb.doc("users/alice/projects/bad2").set(validProject({ readinessScore: 150 }))
  );
  await assertFails(
    aliceDb.doc("users/alice/projects/bad3").set(validProject({ displayName: "" }))
  );
  await assertFails(
    aliceDb.doc("users/alice/projects/bad4").set(validProject({
      createdAt: Timestamp.fromMillis(Date.now() + 86400_000),
    }))
  );

  const ref = aliceDb.doc("users/alice/projects/p_imm");
  await assertSucceeds(ref.set(validProject()));
  await assertFails(
    ref.update({ createdAt: Timestamp.fromMillis(1000) })
  );
});

test("animation preset CRUD and validation work properly", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const ref = aliceDb.doc("users/alice/animations/a1");
  await assertSucceeds(ref.set(validPreset()));
  await assertSucceeds(aliceDb.collection("users/alice/animations").get());
  await assertSucceeds(
    ref.update({ name: "Updated Bounce", updatedAt: serverTimestamp() })
  );
  await assertFails(
    aliceDb.doc("users/alice/animations/bad_enum").set(validPreset({ presetType: "INVALID" }))
  );
  await assertFails(
    aliceDb.doc("users/alice/animations/bad_dur").set(validPreset({ durationMs: 10 }))
  );
  await assertSucceeds(ref.delete());
});

test("default deny blocks arbitrary root collections", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  await assertFails(aliceDb.doc("global_settings/app").get());
  await assertFails(aliceDb.doc("global_settings/app").set({ a: 1 }));
});
