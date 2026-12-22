const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function validTrackPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Studio Vocal Take",
    artist: "Video to Audio Tool",
    album: "Sessions",
    genre: "Podcast",
    collectionName: "Voiceovers",
    format: "m4a",
    bitrateKbps: 192,
    sampleRateHz: 44100,
    channels: 2,
    durationMs: 42500,
    fileSizeBytes: 1024000,
    favorite: false,
    smartTags: ["podcast", "clean-voice"],
    aiSummary: "Intro and key highlights.",
    transcriptText: "1\n00:00:00,000 --> 00:00:04,000\nWelcome to the studio.",
    lyricsText: "[00:00.00] Welcome to the studio.",
    outputFileName: "studio_vocal_take.m4a",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated requests are denied across tracks, playlists, bookmarks, and profile", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("tracks").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").set(validTrackPayload(ALICE_UID))
  );
  await assertFails(db.collection("users").doc(ALICE_UID).collection("playlists").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("bookmarks").get());
});

test("Root /users list query is always denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
});

test("Owner can create, read, list, update, and delete tracks; rejects ghost fields & immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tracksRef = aliceDb.collection("users").doc(ALICE_UID).collection("tracks");

  // Empty collection list succeeds
  await assertSucceeds(tracksRef.get());

  // Valid create succeeds (no `id` field)
  await assertSucceeds(tracksRef.doc("track_1").set(validTrackPayload(ALICE_UID)));

  // Partial update succeeds
  await assertSucceeds(
    tracksRef.doc("track_1").update({
      title: "Mastered Vocal Take",
      favorite: true,
      smartTags: ["podcast", "mastered"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected on create
  await assertFails(
    tracksRef.doc("track_ghost").set(validTrackPayload(ALICE_UID, { id: "track_ghost" }))
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    tracksRef.doc("track_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Future timestamp rejected
  await assertFails(
    tracksRef.doc("track_future").set(
      validTrackPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Owner delete succeeds
  await assertSucceeds(tracksRef.doc("track_1").delete());
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 5000);
    await db.collection("users").doc(BOB_UID).collection("tracks").doc("b_track").set(validTrackPayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("playlists").doc("b_pl").set({
      userId: BOB_UID,
      name: "Bob Mix",
      description: "",
      accentHex: "#007AFF",
      trackSyncIds: ["b_track"],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tracks").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tracks").doc("b_track").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("tracks").doc("b_track").update({ title: "Hijack" })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("playlists").doc("b_pl").delete());

  // Spoofed userId in Alice's own subcollection is denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tracks").doc("spoof").set(validTrackPayload(BOB_UID))
  );
});

test("User profile, playlists, and bookmarks follow schema & ownership rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Studio",
      accentTheme: "AZURE",
      dynamicArtworkTint: true,
      defaultFormat: "M4A",
      defaultPreset: "MUSIC",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_1").set({
      userId: ALICE_UID,
      name: "Podcast Edits",
      description: "Final masters",
      accentHex: "#0A84FF",
      trackSyncIds: ["track_1"],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").set({
      userId: ALICE_UID,
      trackSyncId: "track_1",
      positionMs: 12500,
      label: "Chorus drop",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid bookmark trackSyncId rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_bad").set({
      userId: ALICE_UID,
      trackSyncId: "invalid id with spaces!",
      positionMs: 500,
      label: "Bad",
      createdAt: now,
      updatedAt: now,
    })
  );
});

function validCoverPayload(uid, trackId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    trackSyncId: trackId,
    mimeType: "image/jpeg",
    width: 256,
    height: 256,
    thumbnailBase64: "UklGRgAAAABXRUJQVlA4",
    sourceHash: "abc123def456",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Cover art thumbnails enforce ownership, mime type, size cap, and immutability", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("covers").doc("track_1").get()
  );

  const aliceCovers = aliceDb.collection("users").doc(ALICE_UID).collection("covers");
  await assertSucceeds(aliceCovers.get());
  await assertSucceeds(aliceCovers.doc("track_1").set(validCoverPayload(ALICE_UID, "track_1")));

  // Owner partial update succeeds
  await assertSucceeds(
    aliceCovers.doc("track_1").update({
      mimeType: "image/webp",
      sourceHash: "updatedhash789",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("covers").doc("track_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("covers").doc("track_1").delete()
  );

  // Oversized base64 rejected (> 131072 chars)
  await assertFails(
    aliceCovers.doc("track_big").set(
      validCoverPayload(ALICE_UID, "track_big", { thumbnailBase64: "A".repeat(131073) })
    )
  );

  // Invalid mimeType rejected
  await assertFails(
    aliceCovers.doc("track_badmime").set(
      validCoverPayload(ALICE_UID, "track_badmime", { mimeType: "image/svg+xml" })
    )
  );

  // Immutable trackSyncId mutation rejected
  await assertFails(
    aliceCovers.doc("track_1").update({
      trackSyncId: "track_other",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(aliceCovers.doc("track_1").delete());
});
