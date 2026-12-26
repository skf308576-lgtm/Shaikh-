const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validVideoPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    prompt: "एक सुंदर जंगल में दौड़ता हुआ शेर, सिनेमैटिक कैमरा",
    language: "hi",
    aspectRatio: "9:16",
    quality: "720p",
    durationSeconds: 10,
    providerName: "Gemini + Nano Banana -> MP4",
    scriptSummary: "Lion running through misty forest.",
    sceneCount: 3,
    localFilePath: "/data/user/0/app/files/videos/v1.mp4",
    fileSizeBytes: 2450000,
    status: "READY",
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("videos").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("videos").doc("vid1").set(validVideoPayload(ALICE_UID))
  );
});

test("Owner can create and update their own UserProfile without tokens", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Creator Alice",
      email: "alice@example.com",
      youtubeConnected: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update YouTube link metadata
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      youtubeConnected: true,
      youtubeChannelId: "UC123456",
      youtubeChannelTitle: "Alice Studio",
      youtubeChannelHandle: "@alicestudio",
      youtubeSubscribers: "12.4K",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow field (access token) must be rejected on fresh create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Creator Alice",
      youtubeConnected: false,
      accessToken: "secret_token",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation blocks Bob from Alice profile and videos", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      youtubeConnected: false,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
    await db.collection("users").doc(ALICE_UID).collection("videos").doc("v1").set(validVideoPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("v1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("v1").delete());
});

test("Video lifecycle, partial updates, metadata, and terminal UPLOADED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_101");

  await assertSucceeds(ref.set(validVideoPayload(ALICE_UID)));

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_bad").set(
      validVideoPayload(ALICE_UID, { id: "vid_bad" })
    )
  );

  // Action: select video and save thumbnail
  await assertSucceeds(
    ref.update({
      status: "SELECTED",
      thumbnailPrompt: "Dramatic golden hour lion sprinting in misty forest, ultra HD",
      localThumbnailPath: "/data/user/0/app/files/thumbs/t1.jpg",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: save SEO metadata
  await assertSucceeds(
    ref.update({
      youtubeTitle: "Lion Running Through Jungle | Cinematic AI Film",
      youtubeDescription: "Experience a breathtaking cinematic lion run generated with AI.",
      hashtags: ["#AI", "#Lion", "#Cinematic"],
      keywords: ["ai video", "lion"],
      tags: ["cinema", "wildlife"],
      privacyStatus: "unlisted",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Action: mark UPLOADED
  await assertSucceeds(
    ref.update({
      status: "UPLOADED",
      youtubeVideoId: "dQw4w9WgXcQ",
      youtubeUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
      privacyStatus: "unlisted",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Terminal state lock: cannot modify after UPLOADED
  await assertFails(
    ref.update({
      youtubeTitle: "Tampered Title",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List query scoped under owner path succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("videos").get());
});
