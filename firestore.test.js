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

test("Unauthenticated user cannot read or write any user document", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("quizzes").get());
});

test("Owner can create and update profile; cross-user denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد العراقي",
      stageId: "prep_6_sci",
      dailyGoal: 5,
      streakDays: 1,
      totalCorrect: 0,
      totalAnswered: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      stageId: "int_3",
      totalCorrect: 4,
      totalAnswered: 5,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt cannot be mutated
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access denied
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({
    displayName: "Hijack",
    updatedAt: new Date(Date.now() - 500),
  }));

  // totalCorrect > totalAnswered rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      totalCorrect: 10,
      totalAnswered: 5,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, list, toggle completed, update, and delete tasks", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Empty list succeeds without resource.data errors
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tasks").get());

  // Mirror StudyRepository.addTask payload (no @DocumentId id field)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "حل تمارين المتسعات ص 24",
      subject: "الفيزياء",
      stageName: "السادس العلمي",
      details: "الأسئلة 1 إلى 5",
      taskType: "HOMEWORK",
      priority: "HIGH",
      completed: false,
      dueLabel: "غداً",
      listGroup: "واجبات اليوم",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Toggle completed partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("tasks").doc("task_2").set({
      id: "task_2",
      userId: ALICE_UID,
      title: "Extra ID",
      subject: "الرياضيات",
      taskType: "LESSON",
      priority: "LOW",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").delete());

  // Future timestamp rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("tasks").doc("task_3").set({
      userId: ALICE_UID,
      title: "Future",
      subject: "الكيمياء",
      taskType: "REVIEW",
      priority: "LOW",
      completed: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").delete());
});

test("Owner can save and list quiz records; updates denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("quizzes").doc("quiz_1").set({
      userId: ALICE_UID,
      subject: "الأحياء",
      stageName: "السادس العلمي",
      topic: "الانقسام الخلوي",
      sourceType: "PHOTO",
      extractedText: "مراحل الانقسام الخيطي...",
      correctCount: 4,
      totalQuestions: 5,
      feedbackSummary: "أداء ممتاز! راجع الطور الاستوائي.",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("quizzes").get());
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("quizzes").doc("quiz_1").update({
      correctCount: 5,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("quizzes").get());
});

test("Cloud parent linking via 4-digit code or token enforces zero-trust claim and revocation", async () => {
  const student = testEnv.authenticatedContext(ALICE_UID).firestore();
  const parent = testEnv.authenticatedContext(BOB_UID).firestore();
  const intruder = testEnv.authenticatedContext("mallory_789").firestore();
  const now = new Date(Date.now() - 2000);
  const CODE = "4821";

  // Listing link codes or snapshots is strictly denied
  await assertFails(parent.collection("parentLinkCodes").get());
  await assertFails(parent.collection("parentSnapshots").get());

  // Student creates link code and snapshot
  await assertSucceeds(
    student.collection("parentLinkCodes").doc(CODE).set({
      studentUid: ALICE_UID,
      studentName: "أحمد العراقي",
      parentUid: "",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    student.collection("parentSnapshots").doc(ALICE_UID).set({
      studentUid: ALICE_UID,
      linkCode: CODE,
      parentUid: "",
      active: true,
      displayName: "أحمد العراقي",
      stageName: "السادس العلمي",
      dailyGoal: 5,
      totalCorrect: 4,
      totalAnswered: 5,
      completedCount: 1,
      pendingCount: 2,
      completedTitles: ["حل تمارين الفيزياء"],
      pendingTitles: ["تحضير الكيمياء", "مراجعة العربي"],
      recentQuizSummaries: ["الفيزياء: المتسعات — 4/5"],
      lastEvent: "أنجز: حل تمارين الفيزياء",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Before claiming, parent cannot read student snapshot
  await assertFails(parent.collection("parentSnapshots").doc(ALICE_UID).get());

  // Parent looks up exact code and claims both code & snapshot
  await assertSucceeds(parent.collection("parentLinkCodes").doc(CODE).get());
  await assertSucceeds(
    parent.collection("parentLinkCodes").doc(CODE).update({
      parentUid: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    parent.collection("parentSnapshots").doc(ALICE_UID).update({
      parentUid: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Linked parent CAN read snapshot and send homework inbox task
  await assertSucceeds(parent.collection("parentSnapshots").doc(ALICE_UID).get());
  await assertSucceeds(
    parent.collection("parentSnapshots").doc(ALICE_UID).collection("inbox").doc("msg_1").set({
      studentUid: ALICE_UID,
      parentUid: BOB_UID,
      title: "حل مسائل ص 30",
      subject: "الرياضيات",
      details: "راجع القوانين أولاً",
      priority: "HIGH",
      dueLabel: "اليوم",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Intruder cannot claim already-claimed code, read snapshot, or send inbox task
  await assertFails(
    intruder.collection("parentLinkCodes").doc(CODE).update({
      parentUid: "mallory_789",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(intruder.collection("parentSnapshots").doc(ALICE_UID).get());
  await assertFails(
    intruder.collection("parentSnapshots").doc(ALICE_UID).collection("inbox").doc("msg_bad").set({
      studentUid: ALICE_UID,
      parentUid: "mallory_789",
      title: "Spam",
      subject: "عام",
      details: "",
      priority: "LOW",
      dueLabel: "اليوم",
      createdAt: new Date(Date.now() - 300),
    })
  );

  // Student reads & deletes inbox task and revokes parent access
  await assertSucceeds(student.collection("parentSnapshots").doc(ALICE_UID).collection("inbox").get());
  await assertSucceeds(student.collection("parentSnapshots").doc(ALICE_UID).collection("inbox").doc("msg_1").delete());
  await assertSucceeds(
    student.collection("parentSnapshots").doc(ALICE_UID).update({
      active: false,
      parentUid: "",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Once revoked, parent is immediately denied
  await assertFails(parent.collection("parentSnapshots").doc(ALICE_UID).get());
});

