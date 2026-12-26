const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_director";
const BOB = "bob_editor";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProject(userId, now = new Date(Date.now() - 5000)) {
  return {
    userId,
    title: "Coastal Horizon Trailer",
    prompt: "Create a dramatic 3D twilight coastal highway story",
    status: "READY",
    aspectRatio: "16:9",
    resolution: "4K",
    colorGradePreset: "CINEMA_TEAL_AMBER",
    colorContrast: 1.15,
    colorSaturation: 1.1,
    colorWarmth: 0.15,
    colorExposure: 0.05,
    transitionStyle: "ZOOM_WARP",
    subtitleStyle: "KINETIC_POP",
    musicMood: "CINEMATIC_PULSE",
    musicBpm: 120,
    voiceStyle: "TRAILER_DRAMATIC",
    narrationScript: "Beyond the mist lies a road nobody forgets.",
    directorNotes: "Push dolly forward on beat drops.",
    totalDurationSec: 18,
    scenesCount: 3,
    createdAt: now,
    updatedAt: now,
  };
}

function validScene(userId, projectId, now = new Date(Date.now() - 5000)) {
  return {
    userId,
    projectId,
    orderIndex: 0,
    title: "Opening Cliff Reveal",
    visualPrompt: "3D aerial parallax gliding over wet coastal highway at blue hour",
    narrationLine: "Beyond the mist lies a road nobody forgets.",
    subtitleText: "Beyond the mist...",
    cameraMotion: "DOLLY_IN",
    transitionOut: "LIGHT_LEAK",
    durationMs: 5000,
    colorAccentHex: "#22D3EE",
    beatSyncEmphasis: 0.8,
    aiEnhanced: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validExport(userId, projectId, now = new Date(Date.now() - 5000)) {
  return {
    userId,
    projectId,
    projectTitle: "Coastal Horizon Trailer",
    resolution: "4K",
    width: 3840,
    height: 2160,
    fps: 30,
    durationSec: 18,
    fileSizeBytes: 24500000,
    outputUri: "content://media/external/video/media/42",
    codec: "video/avc",
    hasNarration: true,
    hasBeatAudio: true,
    createdAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write projects, scenes, or exports", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection(`users/${ALICE}/projects`).get());
  await assertFails(unauth.collection(`users/${ALICE}/projects`).doc("proj_1").set(validProject(ALICE)));
  await assertFails(unauth.collection(`users/${ALICE}/exports`).get());
});

test("Owner can list empty collections, create, partially update, and delete project & scenes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  // Empty subcollection list must succeed
  await assertSucceeds(aliceDb.collection(`users/${ALICE}/projects`).get());

  const projectRef = aliceDb.collection(`users/${ALICE}/projects`).doc("proj_1");
  await assertSucceeds(projectRef.set(validProject(ALICE)));

  // Partial update preserving createdAt & userId
  await assertSucceeds(
    projectRef.update({
      title: "Coastal Horizon 4K Cut",
      colorGradePreset: "ANAMORPHIC_GOLD",
      status: "EXPORTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE}/projects`).doc("proj_ghost").set({
      ...validProject(ALICE),
      adminVerified: true,
    })
  );

  // Reject @DocumentId `id` inside document body
  await assertFails(
    aliceDb.collection(`users/${ALICE}/projects`).doc("proj_id").set({
      id: "proj_id",
      ...validProject(ALICE),
    })
  );

  // Scene CRUD
  const sceneRef = projectRef.collection("scenes").doc("scene_0");
  await assertSucceeds(projectRef.collection("scenes").get());
  await assertSucceeds(sceneRef.set(validScene(ALICE, "proj_1")));
  await assertSucceeds(
    sceneRef.update({
      subtitleText: "Updated kinetic caption",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(sceneRef.delete());

  // Export create + immutable update denial
  const exportRef = aliceDb.collection(`users/${ALICE}/exports`).doc("exp_1");
  await assertSucceeds(exportRef.set(validExport(ALICE, "proj_1")));
  await assertFails(exportRef.update({ resolution: "1080P" }));

  // Delete project
  await assertSucceeds(projectRef.delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${ALICE}/projects`).doc("proj_1").set(validProject(ALICE));
    await db.collection(`users/${ALICE}/projects/proj_1/scenes`).doc("scene_0").set(validScene(ALICE, "proj_1"));
    await db.collection(`users/${ALICE}/exports`).doc("exp_1").set(validExport(ALICE, "proj_1"));
  });

  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  await assertFails(bobDb.collection(`users/${ALICE}/projects`).get());
  await assertFails(bobDb.collection(`users/${ALICE}/projects`).doc("proj_1").get());
  await assertFails(bobDb.collection(`users/${ALICE}/projects`).doc("proj_1").update({ title: "Hijack" }));
  await assertFails(bobDb.collection(`users/${ALICE}/projects/proj_1/scenes`).get());
  await assertFails(bobDb.collection(`users/${ALICE}/exports`).get());
});

test("Future timestamps and out-of-bounds values are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(
    aliceDb.collection(`users/${ALICE}/projects`).doc("proj_future").set(
      validProject(ALICE, new Date(Date.now() + 60000))
    )
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE}/projects`).doc("proj_bpm").set({
      ...validProject(ALICE),
      musicBpm: 999,
    })
  );
});
