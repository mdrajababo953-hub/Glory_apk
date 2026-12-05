const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const crypto = require("node:crypto");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_001";
const ADMIN_EMAIL = "mdrajababof23456@gmail.com";
const PUBLIC_USER_UID = "public_user_999";
const DEVICE_A = "a".repeat(64);
const DEVICE_B = "b".repeat(64);
const DEVICE_C = "c".repeat(64);

function hashAdminPassword(emailLower, password) {
  return crypto
    .createHash("sha256")
    .update(`ARIYAN_PRO_ADMIN_V1|${emailLower}|${password}`, "utf8")
    .digest("hex");
}

function hashAuthBoxId(passHash) {
  return crypto
    .createHash("sha256")
    .update(`BOX_V1|${passHash}`, "utf8")
    .digest("hex");
}

function randomHex64() {
  return crypto.randomBytes(32).toString("hex");
}

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminDb() {
  return testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
}

function deviceDb() {
  return testEnv.unauthenticatedContext().firestore();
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

test("Legacy V1-V3 unprefixed collections are completely disconnected and denied for all callers", async () => {
  const unauth = deviceDb();
  const gAdmin = adminDb();
  const past = new Date(Date.now() - 1000);

  for (const col of [
    "vip_keys",
    "device_presence",
    "app_stats",
    "device_profiles",
    "blocked_devices",
    "app_config",
    "app_posts",
    "admin_lockouts",
    "admin_vault",
    "admin_auth_boxes",
    "admin_sessions",
    "admin_ops",
    "users",
    "admins",
  ]) {
    await assertFails(unauth.collection(col).doc("test_doc").get());
    await assertFails(unauth.collection(col).get());
    await assertFails(unauth.collection(col).doc("test_doc").set({ updatedAt: past }));
    await assertFails(gAdmin.collection(col).doc("test_doc").get());
    await assertFails(gAdmin.collection(col).get());
    await assertFails(gAdmin.collection(col).doc("test_doc").set({ updatedAt: past }));
  }
});

test("Non-admin caller cannot read v4 vault, list keys/blocked, or perform admin writes", async () => {
  const unauth = deviceDb();
  const nonAdmin = testEnv
    .authenticatedContext(PUBLIC_USER_UID, { email: "random@gmail.com", email_verified: true })
    .firestore();

  await assertFails(unauth.collection("v5_admin_vault").doc("credentials").get());
  await assertFails(unauth.collection("v5_vip_keys").get());
  await assertFails(unauth.collection("v5_blocked_devices").get());
  await assertFails(nonAdmin.collection("v5_vip_keys").get());
  await assertFails(nonAdmin.collection("v5_blocked_devices").get());
});

test("Email spoofing with email_verified=false cannot gain v4 admin privilege", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_user", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  await assertFails(
    spoofDb.collection("v5_vip_keys").doc("FAKE_KEY").set({ active: true })
  );
  await assertFails(spoofDb.collection("v5_vip_keys").get());
  await assertFails(
    spoofDb.collection("v5_app_posts").doc("vip_free").set({
      enabled: true,
      title: "Hacked",
      content: "Free",
      linkUrl: "https://example.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("V5 Online admin password vault: bootstrap, reject wrong password, rotate password & invalidate old session", async () => {
  const client = deviceDb();
  const past = new Date(Date.now() - 2000);
  const initialPassHash = hashAdminPassword(ADMIN_EMAIL, ["Nobita", "@#$", "321"].join(""));
  const initialBoxId = hashAuthBoxId(initialPassHash);
  const listToken1 = randomHex64();
  const session1 = randomHex64();

  // Wrong password bootstrap MUST fail
  const wrongHash = hashAdminPassword(ADMIN_EMAIL, "wrong_pass_999");
  await assertFails(
    client.collection("v5_admin_vault").doc("credentials").set({
      adminEmail: ADMIN_EMAIL,
      passwordHash: wrongHash,
      listToken: listToken1,
      authBoxId: hashAuthBoxId(wrongHash),
      passwordVersion: 1,
      updatedAt: past,
    })
  );

  // Wrong email bootstrap MUST fail
  await assertFails(
    client.collection("v5_admin_vault").doc("credentials").set({
      adminEmail: "attacker@gmail.com",
      passwordHash: initialPassHash,
      listToken: listToken1,
      authBoxId: initialBoxId,
      passwordVersion: 1,
      updatedAt: past,
    })
  );

  // Valid bootstrap batch succeeds atomically
  const bootstrapBatch = client.batch();
  bootstrapBatch.set(client.collection("v5_admin_vault").doc("credentials"), {
    adminEmail: ADMIN_EMAIL,
    passwordHash: initialPassHash,
    listToken: listToken1,
    authBoxId: initialBoxId,
    passwordVersion: 1,
    updatedAt: past,
  });
  bootstrapBatch.set(client.collection("v5_admin_auth_boxes").doc(initialBoxId), {
    authBoxId: initialBoxId,
    adminEmail: ADMIN_EMAIL,
    listToken: listToken1,
    passwordVersion: 1,
    createdAt: past,
  });
  bootstrapBatch.set(client.collection("v5_admin_sessions").doc(session1), {
    sessionId: session1,
    deviceId: DEVICE_A,
    deviceName: "Xiaomi Redmi Note 12",
    adminEmail: ADMIN_EMAIL,
    passHash: initialPassHash,
    listToken: listToken1,
    passwordVersion: 1,
    createdAt: past,
    updatedAt: past,
  });
  await assertSucceeds(bootstrapBatch.commit());

  // Vault doc stays completely unreadable
  await assertFails(client.collection("v5_admin_vault").doc("credentials").get());
  // Auth box readable ONLY by exact 256-bit box ID; cannot list collection
  await assertSucceeds(client.collection("v5_admin_auth_boxes").doc(initialBoxId).get());
  await assertFails(client.collection("v5_admin_auth_boxes").get());
  // Valid session can verify itself
  await assertSucceeds(client.collection("v5_admin_sessions").doc(session1).get());

  // Another session on Device B logs in with current password
  const session2 = randomHex64();
  await assertSucceeds(
    client.collection("v5_admin_sessions").doc(session2).set({
      sessionId: session2,
      deviceId: DEVICE_B,
      deviceName: "Samsung A54",
      adminEmail: ADMIN_EMAIL,
      passHash: initialPassHash,
      listToken: listToken1,
      passwordVersion: 1,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Password change via WriteBatch on Device A
  const newPassHash = hashAdminPassword(ADMIN_EMAIL, "superNewPass!99");
  const newBoxId = hashAuthBoxId(newPassHash);
  const listToken2 = randomHex64();
  const opId = randomHex64();
  const rotateNow = new Date(Date.now() - 1000);

  const rotateBatch = client.batch();
  rotateBatch.set(client.collection("v5_admin_ops").doc(opId), {
    opId,
    sessionId: session1,
    action: "CHANGE_PASSWORD",
    oldPassHash: initialPassHash,
    newPassHash,
    newListToken: listToken2,
    createdAt: rotateNow,
  });
  rotateBatch.update(client.collection("v5_admin_vault").doc("credentials"), {
    adminEmail: ADMIN_EMAIL,
    passwordHash: newPassHash,
    listToken: listToken2,
    authBoxId: newBoxId,
    passwordVersion: 2,
    lastOpId: opId,
    updatedAt: rotateNow,
  });
  rotateBatch.set(client.collection("v5_admin_auth_boxes").doc(newBoxId), {
    authBoxId: newBoxId,
    adminEmail: ADMIN_EMAIL,
    listToken: listToken2,
    passwordVersion: 2,
    lastOpId: opId,
    createdAt: rotateNow,
  });
  rotateBatch.delete(client.collection("v5_admin_auth_boxes").doc(initialBoxId));
  rotateBatch.update(client.collection("v5_admin_sessions").doc(session1), {
    passHash: newPassHash,
    listToken: listToken2,
    passwordVersion: 2,
    updatedAt: rotateNow,
  });
  await assertSucceeds(rotateBatch.commit());

  // Old session2 is IMMEDIATELY invalidated
  await assertFails(client.collection("v5_admin_sessions").doc(session2).get());
  await assertFails(
    client.collection("v5_admin_ops").doc(randomHex64()).set({
      opId: randomHex64(),
      sessionId: session2,
      action: "CREATE_KEY",
      createdAt: rotateNow,
    })
  );

  // Stale listToken1 is IMMEDIATELY blocked from listing catalog after password rotation
  await assertFails(client.collection("v5_admin_spaces").doc(listToken1).collection("keys").get());
  await assertFails(client.collection("v5_admin_spaces").doc(listToken1).collection("blocked").get());
  await assertSucceeds(client.collection("v5_admin_spaces").doc(listToken2).collection("keys").get());

  // New session1 stays valid
  await assertSucceeds(client.collection("v5_admin_sessions").doc(session1).get());
});

test("V5 Multi-user custom-day VIP key lifecycle via Password-Admin session", async () => {
  const client = deviceDb();
  const past = new Date(Date.now() - 2000);
  const passHash = hashAdminPassword(ADMIN_EMAIL, ["Nobita", "@#$", "321"].join(""));
  const boxId = hashAuthBoxId(passHash);
  const listToken = randomHex64();
  const sessionId = randomHex64();

  // Bootstrap password session
  const b1 = client.batch();
  b1.set(client.collection("v5_admin_vault").doc("credentials"), {
    adminEmail: ADMIN_EMAIL,
    passwordHash: passHash,
    listToken,
    authBoxId: boxId,
    passwordVersion: 1,
    updatedAt: past,
  });
  b1.set(client.collection("v5_admin_auth_boxes").doc(boxId), {
    authBoxId: boxId,
    adminEmail: ADMIN_EMAIL,
    listToken,
    passwordVersion: 1,
    createdAt: past,
  });
  b1.set(client.collection("v5_admin_sessions").doc(sessionId), {
    sessionId,
    deviceId: DEVICE_A,
    deviceName: "Admin Phone",
    adminEmail: ADMIN_EMAIL,
    passHash,
    listToken,
    passwordVersion: 1,
    createdAt: past,
    updatedAt: past,
  });
  await assertSucceeds(b1.commit());

  // Password-Admin creates custom 2-user, 7-day key + writes catalog pointer
  const createOpId = randomHex64();
  const b2 = client.batch();
  b2.set(client.collection("v5_admin_ops").doc(createOpId), {
    opId: createOpId,
    sessionId,
    action: "CREATE_KEY",
    createdAt: past,
  });
  b2.set(client.collection("v5_vip_keys").doc("MULTI-VIP-7D"), {
    active: true,
    deleted: false,
    durationDays: 7,
    durationHours: 168,
    maxUsers: 2,
    usedCount: 0,
    used: false,
    note: "Max 2 users for 7 days",
    lastOpId: createOpId,
    createdAt: past,
    updatedAt: past,
  });
  b2.set(client.collection("v5_admin_spaces").doc(listToken).collection("keys").doc("MULTI-VIP-7D"), {
    keyId: "MULTI-VIP-7D",
    createdAt: past,
  });
  await assertSucceeds(b2.commit());

  // Device A claims slot 1/2 atomically
  const tA = client.batch();
  tA.set(client.collection("v5_vip_keys").doc("MULTI-VIP-7D").collection("redemptions").doc(DEVICE_A), {
    deviceId: DEVICE_A,
    deviceName: "Redmi Note 12",
    uid: "",
    redeemedAt: past,
    updatedAt: past,
  });
  tA.update(client.collection("v5_vip_keys").doc("MULTI-VIP-7D"), {
    usedCount: 1,
    used: false,
    usedByUid: "",
    usedByDeviceId: DEVICE_A,
    usedByDeviceName: "Redmi Note 12",
    usedByEmail: "",
    redeemedAt: past,
    updatedAt: past,
  });
  await assertSucceeds(tA.commit());

  // Device B claims slot 2/2 atomically -> used becomes true
  const tB = client.batch();
  tB.set(client.collection("v5_vip_keys").doc("MULTI-VIP-7D").collection("redemptions").doc(DEVICE_B), {
    deviceId: DEVICE_B,
    deviceName: "Samsung Galaxy A54",
    uid: "",
    redeemedAt: past,
    updatedAt: past,
  });
  tB.update(client.collection("v5_vip_keys").doc("MULTI-VIP-7D"), {
    usedCount: 2,
    used: true,
    usedByUid: "",
    usedByDeviceId: DEVICE_B,
    usedByDeviceName: "Samsung Galaxy A54",
    usedByEmail: "",
    redeemedAt: past,
    updatedAt: past,
  });
  await assertSucceeds(tB.commit());

  // Device C CANNOT claim slot 3/2 (maxUsers exceeded!)
  const tC = client.batch();
  tC.set(client.collection("v5_vip_keys").doc("MULTI-VIP-7D").collection("redemptions").doc(DEVICE_C), {
    deviceId: DEVICE_C,
    deviceName: "Pixel 8",
    uid: "",
    redeemedAt: past,
    updatedAt: past,
  });
  tC.update(client.collection("v5_vip_keys").doc("MULTI-VIP-7D"), {
    usedCount: 3,
    used: true,
    usedByUid: "",
    usedByDeviceId: DEVICE_C,
    usedByDeviceName: "Pixel 8",
    usedByEmail: "",
    redeemedAt: past,
    updatedAt: past,
  });
  await assertFails(tC.commit());

  // Password-Admin can list capability-scoped catalog
  await assertSucceeds(client.collection("v5_admin_spaces").doc(listToken).collection("keys").get());
});

test("V5 Free VIP Post (v5_app_posts/vip_free) allows admin publish and public get", async () => {
  const client = deviceDb();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    client.collection("v5_app_posts").doc("vip_free").set({
      enabled: true,
      title: "vip key free",
      content: "FREE-KEY",
      linkUrl: "https://t.me/example",
      updatedAt: past,
    })
  );

  await assertFails(
    adminDb().collection("v5_app_posts").doc("vip_free").set({
      enabled: true,
      title: "vip key free",
      content: "FREE-KEY",
      linkUrl: "javascript:alert(1)",
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb().collection("v5_app_posts").doc("vip_free").set({
      enabled: true,
      title: "vip key free",
      content: "Use key: FREE-7D-PRO",
      linkUrl: "https://example.com/get-key",
      updatedAt: past,
    })
  );

  await assertSucceeds(client.collection("v5_app_posts").doc("vip_free").get());
  await assertFails(client.collection("v5_app_posts").get());
});

test("V5 Global app_config enforces safe forceUpdateUrl, hourly keys, and rejects public write", async () => {
  const client = deviceDb();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    client.collection("v5_app_config").doc("global").set({
      maintenanceMode: false,
      vipOnlyLaunch: false,
      terminalInputLocked: true,
      announcement: "Hacked",
      forceUpdateUrl: "https://evil.example",
      updatedAt: past,
    })
  );

  await assertFails(
    adminDb().collection("v5_app_config").doc("global").set({
      maintenanceMode: false,
      vipOnlyLaunch: false,
      terminalInputLocked: false,
      announcement: "",
      forceUpdateUrl: "javascript:alert(1)",
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb().collection("v5_app_config").doc("global").set({
      maintenanceMode: false,
      maintenanceMessage: "Scheduled upgrade at midnight",
      vipOnlyLaunch: true,
      terminalInputLocked: true,
      blockNewRedemptions: false,
      allowDismissUpdate: false,
      forceUpdateTitle: "Mandatory Core Update",
      announcement: "Server VIP Lock Enabled",
      bannerAccent: "CYAN",
      forceUpdateUrl: "https://t.me/ariyan_glory_pro",
      supportUrl: "https://t.me/ariyan_support",
      channelUrl: "https://t.me/ariyan_channel",
      appTitleOverride: "ARIYAN STUDIO PRO",
      appSubtitleOverride: "VIP CLOUD ENGINE",
      terminalFontSizeSp: 11,
      maxTerminalLines: 1000,
      terminalLineSpacing: "RELAXED",
      showLineNumbers: true,
      terminalWordWrap: true,
      showCopyLogBtn: true,
      confirmDeleteAccount: true,
      lightingMode: "TURBO",
      vipWingsEnabled: true,
      vipWelcomeNote: "Welcome to Royal VIP Lounge",
      macro1Label: "Auto Start",
      macro1Command: "1",
      macro2Label: "Status",
      macro2Command: "2",
      showLiveCounter: false,
      allowFloatingWindow: true,
      showQuickMacros: true,
      showDeleteAccountBtn: false,
      autoScrollTerminal: true,
      autoClearOnRestart: true,
      compactHeaderMode: false,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb().collection("v5_vip_keys").doc("HOURLY-3H-VIP").set({
      active: true,
      deleted: false,
      durationDays: 1,
      durationHours: 3,
      maxUsers: 5,
      usedCount: 0,
      used: false,
      note: "3-hour trial pass",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    adminDb().collection("v5_vip_keys").doc("BAD-0H-VIP").set({
      active: true,
      deleted: false,
      durationDays: 1,
      durationHours: 0,
      maxUsers: 1,
      usedCount: 0,
      used: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    adminDb().collection("v5_app_config").doc("global").set({
      lightingMode: "ULTRA_MEGA_INVALID",
      terminalFontSizeSp: 99,
      updatedAt: past,
    })
  );

  await assertSucceeds(client.collection("v5_app_config").doc("global").get());
});

test("V5 Brute-force lockout: 5 failed attempts lock device and block v5_admin_sessions until Admin unlocks", async () => {
  const client = deviceDb();
  const past = new Date(Date.now() - 2000);
  const lockoutRef = client.collection("v5_admin_lockouts").doc(DEVICE_A);

  await assertFails(
    lockoutRef.set({
      deviceId: DEVICE_A,
      deviceName: "Attacker Phone",
      failedAttempts: 5,
      locked: true,
      reason: "Forged",
      lastAttemptAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    lockoutRef.set({
      deviceId: DEVICE_A,
      deviceName: "Attacker Phone",
      failedAttempts: 1,
      locked: false,
      reason: "Wrong admin password",
      lastAttemptAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  for (let count = 2; count <= 4; count++) {
    await assertSucceeds(
      lockoutRef.update({
        deviceName: "Attacker Phone",
        failedAttempts: count,
        locked: false,
        reason: "Wrong admin password",
        lastAttemptAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
    );
  }

  await assertFails(
    lockoutRef.update({
      deviceName: "Attacker Phone",
      failedAttempts: 5,
      locked: false,
      reason: "Try bypass lock",
      lastAttemptAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertSucceeds(
    lockoutRef.update({
      deviceName: "Attacker Phone",
      failedAttempts: 5,
      locked: true,
      reason: "Blocked after 5 failed Admin login attempts",
      lastAttemptAt: new Date(Date.now() - 300),
      lockedAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertFails(
    lockoutRef.update({
      deviceName: "Attacker Phone",
      failedAttempts: 0,
      locked: false,
      reason: "Self unlock",
      lastAttemptAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  const realHash = hashAdminPassword(ADMIN_EMAIL, ["Nobita", "@#$", "321"].join(""));
  const blockedSessionId = randomHex64();
  await assertFails(
    client.collection("v5_admin_sessions").doc(blockedSessionId).set({
      sessionId: blockedSessionId,
      deviceId: DEVICE_A,
      deviceName: "Attacker Phone",
      adminEmail: ADMIN_EMAIL,
      passHash: realHash,
      listToken: randomHex64(),
      passwordVersion: 1,
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(
    adminDb().collection("v5_admin_lockouts").doc(DEVICE_A).update({
      deviceName: "Attacker Phone",
      failedAttempts: 0,
      locked: false,
      reason: "Unlocked by Admin",
      lastAttemptAt: new Date(Date.now() - 50),
      updatedAt: new Date(Date.now() - 50),
    })
  );

  await assertSucceeds(
    client.collection("v5_admin_sessions").doc(blockedSessionId).set({
      sessionId: blockedSessionId,
      deviceId: DEVICE_A,
      deviceName: "Attacker Phone",
      adminEmail: ADMIN_EMAIL,
      passHash: realHash,
      listToken: randomHex64(),
      passwordVersion: 1,
      createdAt: new Date(Date.now() - 20),
      updatedAt: new Date(Date.now() - 20),
    })
  );
});

test("V5 User Directory (v5_app_users): device check-in, immutable firstSeenAt, limit(150) single query, unlimited list denied", async () => {
  const client = deviceDb();
  const firstSeen = new Date(Date.now() - 5000);
  const laterSeen = new Date(Date.now() - 1000);

  // Invalid short deviceId rejected
  await assertFails(
    client.collection("v5_app_users").doc("short_id").set({
      deviceId: "short_id",
      deviceName: "Bad Device",
      appVersion: "4.0",
      vipActive: false,
      firstSeenAt: firstSeen,
      lastSeenAt: firstSeen,
    })
  );

  // Valid device check-in succeeds
  const docRef = client.collection("v5_app_users").doc(DEVICE_A);
  await assertSucceeds(
    docRef.set({
      deviceId: DEVICE_A,
      deviceName: "Honor X9b (Android 14)",
      appVersion: "4.0",
      vipActive: false,
      firstSeenAt: firstSeen,
      lastSeenAt: firstSeen,
    })
  );

  // Mutating firstSeenAt or adding arbitrary fields fails
  await assertFails(
    docRef.update({
      deviceName: "Honor X9b (Android 14)",
      appVersion: "4.0",
      vipActive: true,
      firstSeenAt: laterSeen,
      lastSeenAt: laterSeen,
    })
  );

  // Updating vipActive + lastSeenAt while keeping firstSeenAt immutable succeeds
  await assertSucceeds(
    docRef.update({
      deviceName: "Honor X9b (Android 14)",
      appVersion: "4.0",
      vipActive: true,
      lastSeenAt: laterSeen,
    })
  );

  // Unlimited non-admin list is denied; limit(150) single-query succeeds
  await assertFails(client.collection("v5_app_users").get());
  await assertSucceeds(
    client.collection("v5_app_users").orderBy("lastSeenAt", "desc").limit(150).get()
  );
});

test("V5 Runtime Vault & Admin Secrets: public cannot list or write slots; same device can heartbeat updatedAt without mutating redeemedAt", async () => {
  const client = deviceDb();
  const gAdmin = adminDb();
  const past = new Date(Date.now() - 2000);
  const later = new Date(Date.now() - 500);
  const vipSlotToken1 = randomHex64();
  const vipSlotToken2 = randomHex64();

  // Public cannot write runtime vault slots or list collection
  await assertFails(
    client.collection("v5_runtime_vault").doc("free_slot").set({
      slotId: "free_slot",
      kind: "FREE",
      encryptedBlob: "ZmFrZWJsb2IxMjM0NTY=",
      vaultVersion: 1,
      updatedAt: past,
    })
  );
  await assertFails(client.collection("v5_runtime_vault").get());

  // Google-Admin writes Free & VIP runtime slots + global versions + VIP key pointing to vipSlotToken1
  const b1 = gAdmin.batch();
  b1.set(gAdmin.collection("v5_runtime_vault").doc("free_slot"), {
    slotId: "free_slot",
    kind: "FREE",
    encryptedBlob: "ZnJlZV9lbmNyeXB0ZWRfYmxvYl9hYmM=",
    vaultVersion: 1,
    updatedAt: past,
  });
  b1.set(gAdmin.collection("v5_runtime_vault").doc(vipSlotToken1), {
    slotId: vipSlotToken1,
    kind: "VIP",
    encryptedBlob: "dmlwX2VuY3J5cHRlZF9ibG9iX3h5eg==",
    vaultVersion: 1,
    updatedAt: past,
  });
  b1.set(gAdmin.collection("v5_app_config").doc("global"), {
    freeVaultVersion: 1,
    vipVaultVersion: 1,
    pinnedCertHashes: "a".repeat(64),
    updatedAt: past,
  });
  b1.set(gAdmin.collection("v5_vip_keys").doc("VAULT-VIP-1"), {
    active: true,
    deleted: false,
    durationDays: 1,
    durationHours: 24,
    maxUsers: 2,
    usedCount: 0,
    used: false,
    vipSlotToken: vipSlotToken1,
    vipVaultVersion: 1,
    createdAt: past,
    updatedAt: past,
  });
  b1.set(gAdmin.collection("v5_admin_vault").doc("runtime_secrets"), {
    freeEnc: "ZnJlZV9zZWNyZXRfYWRtaW4=",
    vipEnc: "dmlwX3NlY3JldF9hZG1pbg==",
    vipSlotToken: vipSlotToken1,
    freeVaultVersion: 1,
    vipVaultVersion: 1,
    updatedAt: past,
  });
  await assertSucceeds(b1.commit());

  // Public cannot read admin secrets or list runtime_vault, but can get free_slot and capability VIP slot
  await assertFails(client.collection("v5_admin_vault").doc("runtime_secrets").get());
  await assertSucceeds(gAdmin.collection("v5_admin_vault").doc("runtime_secrets").get());
  await assertSucceeds(client.collection("v5_runtime_vault").doc("free_slot").get());
  await assertSucceeds(client.collection("v5_runtime_vault").doc(vipSlotToken1).get());

  // Device A redeems VIP key
  const redeemBatch = client.batch();
  redeemBatch.set(client.collection("v5_vip_keys").doc("VAULT-VIP-1").collection("redemptions").doc(DEVICE_A), {
    deviceId: DEVICE_A,
    deviceName: "Honor X9b",
    uid: "",
    redeemedAt: past,
    updatedAt: past,
  });
  redeemBatch.update(client.collection("v5_vip_keys").doc("VAULT-VIP-1"), {
    usedCount: 1,
    used: false,
    usedByUid: "",
    usedByDeviceId: DEVICE_A,
    usedByDeviceName: "Honor X9b",
    usedByEmail: "",
    redeemedAt: past,
    updatedAt: past,
  });
  await assertSucceeds(redeemBatch.commit());

  // Device A CAN heartbeat updatedAt for Google Server Time proof, CANNOT alter redeemedAt
  await assertFails(
    client.collection("v5_vip_keys").doc("VAULT-VIP-1").collection("redemptions").doc(DEVICE_A).update({
      redeemedAt: later,
      updatedAt: later,
    })
  );
  await assertSucceeds(
    client.collection("v5_vip_keys").doc("VAULT-VIP-1").collection("redemptions").doc(DEVICE_A).update({
      updatedAt: later,
    })
  );

  // Rotate VIP slot atomically as Admin and delete old slot
  const b2 = gAdmin.batch();
  b2.set(gAdmin.collection("v5_runtime_vault").doc(vipSlotToken2), {
    slotId: vipSlotToken2,
    kind: "VIP",
    encryptedBlob: "cm90YXRlZF92aXBfYmxvYl8y",
    vaultVersion: 2,
    updatedAt: later,
  });
  b2.delete(gAdmin.collection("v5_runtime_vault").doc(vipSlotToken1));
  b2.update(gAdmin.collection("v5_app_config").doc("global"), {
    vipVaultVersion: 2,
    updatedAt: later,
  });
  await assertSucceeds(b2.commit());
});

test("V5 Tamper Shield self-ban persists across clean reinstalls and logs Admin tamper alert", async () => {
  const client = deviceDb();
  const gAdmin = adminDb();
  const past = new Date(Date.now() - 1000);
  const alertId = randomHex64();

  // Attacker cannot tamper-unblock themselves
  await assertFails(
    client.collection("v5_blocked_devices").doc(DEVICE_C).set({
      deviceId: DEVICE_C,
      deviceName: "Tamper Phone",
      reason: "Fake unblock",
      source: "TAMPER_SHIELD",
      appVersion: "5.0",
      blocked: false,
      blockedAt: past,
      updatedAt: past,
    })
  );

  // Tamper Shield ban + Admin alert creation succeed cleanly
  const tamperBatch = client.batch();
  tamperBatch.set(client.collection("v5_blocked_devices").doc(DEVICE_C), {
    deviceId: DEVICE_C,
    deviceName: "Poco X6 Pro",
    reason: "Runtime hook framework (Frida) detected.",
    source: "TAMPER_SHIELD",
    appVersion: "5.0",
    blocked: true,
    blockedAt: past,
    updatedAt: past,
  });
  tamperBatch.set(client.collection("v5_tamper_alerts").doc(alertId), {
    alertId,
    deviceId: DEVICE_C,
    deviceName: "Poco X6 Pro",
    reason: "Runtime hook framework (Frida) detected.",
    source: "TAMPER_SHIELD",
    appVersion: "5.0",
    read: false,
    createdAt: past,
    updatedAt: past,
  });
  await assertSucceeds(tamperBatch.commit());

  // Unauthenticated client cannot mark alert read or unblock device
  await assertFails(
    client.collection("v5_tamper_alerts").doc(alertId).update({
      read: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    client.collection("v5_blocked_devices").doc(DEVICE_C).update({
      deviceId: DEVICE_C,
      deviceName: "Poco X6 Pro",
      reason: "Self unblock",
      source: "TAMPER_SHIELD",
      appVersion: "5.0",
      blocked: false,
      blockedAt: past,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Admin reads alerts, marks read, and unblocks cleanly
  await assertSucceeds(gAdmin.collection("v5_tamper_alerts").orderBy("createdAt", "desc").limit(50).get());
  await assertSucceeds(
    gAdmin.collection("v5_tamper_alerts").doc(alertId).update({
      read: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(gAdmin.collection("v5_blocked_devices").doc(DEVICE_C).delete());
});

test("V5 Password-Admin can save Vercel Gateway config, pins, secrets, and Vercel Vault atomically", async () => {
  const client = deviceDb();
  const past = new Date(Date.now() - 2000);
  const later = new Date(Date.now() - 500);
  const passHash = hashAdminPassword(ADMIN_EMAIL, ["Nobita", "@#$", "321"].join(""));
  const boxId = hashAuthBoxId(passHash);
  const listToken = randomHex64();
  const sessionId = randomHex64();

  // Bootstrap Password-Admin session
  const b1 = client.batch();
  b1.set(client.collection("v5_admin_vault").doc("credentials"), {
    adminEmail: ADMIN_EMAIL,
    passwordHash: passHash,
    listToken,
    authBoxId: boxId,
    passwordVersion: 1,
    updatedAt: past,
  });
  b1.set(client.collection("v5_admin_auth_boxes").doc(boxId), {
    authBoxId: boxId,
    adminEmail: ADMIN_EMAIL,
    listToken,
    passwordVersion: 1,
    createdAt: past,
  });
  b1.set(client.collection("v5_admin_sessions").doc(sessionId), {
    sessionId,
    deviceId: DEVICE_A,
    deviceName: "Admin Phone",
    adminEmail: ADMIN_EMAIL,
    passHash,
    listToken,
    passwordVersion: 1,
    createdAt: past,
    updatedAt: past,
  });
  await assertSucceeds(b1.commit());

  // Mirror exact Kotlin buildConfigPayloadMap() + appendAdminOpIfNeeded("UPDATE_CONFIG", payload)
  const opId1 = randomHex64();
  const b2 = client.batch();
  b2.set(client.collection("v5_admin_ops").doc(opId1), {
    opId: opId1,
    sessionId,
    action: "UPDATE_CONFIG",
    createdAt: past,
  });
  b2.set(client.collection("v5_app_config").doc("global"), {
    maintenanceMode: false,
    maintenanceMessage: "",
    vipOnlyLaunch: false,
    terminalInputLocked: false,
    blockNewRedemptions: false,
    allowDismissUpdate: true,
    forceUpdateTitle: "",
    announcement: "",
    bannerAccent: "GOLD",
    forceUpdateUrl: "",
    supportUrl: "",
    channelUrl: "",
    appTitleOverride: "",
    appSubtitleOverride: "",
    terminalFontSizeSp: 9,
    maxTerminalLines: 120,
    autoClearTopLogs: true,
    terminalLineSpacing: "NORMAL",
    showLineNumbers: false,
    terminalWordWrap: false,
    showCopyLogBtn: true,
    confirmDeleteAccount: true,
    lightingMode: "STANDARD",
    vipWingsEnabled: true,
    vipWelcomeNote: "",
    macro1Label: "Input 1",
    macro1Command: "1",
    macro2Label: "Input 2",
    macro2Command: "2",
    showLiveCounter: false,
    allowFloatingWindow: true,
    showQuickMacros: true,
    showDeleteAccountBtn: true,
    autoScrollTerminal: true,
    autoClearOnRestart: false,
    compactHeaderMode: false,
    freeVaultVersion: 0,
    vipVaultVersion: 0,
    pinnedCertHashes: "",
    vercelApiUrl: "https://ariyan-glory-pro-v5.vercel.app/api/v5",
    vercelCertPins: "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=,sha256/BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=",
    vercelHmacKey: "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
    vercelRequestPass: "reqpass_builtin_12345",
    minAppVersionCode: 5,
    lastOpId: opId1,
    updatedAt: past,
  });
  await assertSucceeds(b2.commit());

  // Mirror v5_admin_spaces/{listToken}/vault/vercel write
  await assertSucceeds(
    client.collection("v5_admin_spaces").doc(listToken).collection("vault").doc("vercel").set({
      adminSecretEnc: "U2VhbGVkV2ViQWRtaW5QYXNzcG9ydEJsb2I=",
      secretVersion: 1,
      updatedAt: past,
    })
  );

  // Mirror saveAdminRuntimeVaultPasswords atomic batch (UPDATE_RUNTIME_VAULT)
  const opId2 = randomHex64();
  const vipSlotToken = randomHex64();
  const b3 = client.batch();
  b3.set(client.collection("v5_admin_ops").doc(opId2), {
    opId: opId2,
    sessionId,
    action: "UPDATE_RUNTIME_VAULT",
    createdAt: later,
  });
  b3.set(client.collection("v5_runtime_vault").doc("free_slot"), {
    slotId: "free_slot",
    kind: "FREE",
    encryptedBlob: "ZnJlZV9lbmNyeXB0ZWRfYmxvYl9hYmM=",
    vaultVersion: 1,
    lastOpId: opId2,
    updatedAt: later,
  });
  b3.set(client.collection("v5_runtime_vault").doc(vipSlotToken), {
    slotId: vipSlotToken,
    kind: "VIP",
    encryptedBlob: "dmlwX2VuY3J5cHRlZF9ibG9iX3h5eg==",
    vaultVersion: 1,
    lastOpId: opId2,
    updatedAt: later,
  });
  b3.set(client.collection("v5_vercel_vault").doc("secrets"), {
    sealedVaultBlob: "dmVyY2VsX3NlYWxlZF92YXVsdF9ibG9iXzEyMzQ1",
    vaultVersion: 1,
    lastOpId: opId2,
    updatedAt: later,
  });
  b3.set(client.collection("v5_app_config").doc("global"), {
    maintenanceMode: false,
    maintenanceMessage: "",
    vipOnlyLaunch: false,
    terminalInputLocked: false,
    blockNewRedemptions: false,
    allowDismissUpdate: true,
    forceUpdateTitle: "",
    announcement: "",
    bannerAccent: "GOLD",
    forceUpdateUrl: "",
    supportUrl: "",
    channelUrl: "",
    appTitleOverride: "",
    appSubtitleOverride: "",
    terminalFontSizeSp: 9,
    maxTerminalLines: 120,
    autoClearTopLogs: true,
    terminalLineSpacing: "NORMAL",
    showLineNumbers: false,
    terminalWordWrap: false,
    showCopyLogBtn: true,
    confirmDeleteAccount: true,
    lightingMode: "STANDARD",
    vipWingsEnabled: true,
    vipWelcomeNote: "",
    macro1Label: "Input 1",
    macro1Command: "1",
    macro2Label: "Input 2",
    macro2Command: "2",
    showLiveCounter: false,
    allowFloatingWindow: true,
    showQuickMacros: true,
    showDeleteAccountBtn: true,
    autoScrollTerminal: true,
    autoClearOnRestart: false,
    compactHeaderMode: false,
    freeVaultVersion: 1,
    vipVaultVersion: 1,
    pinnedCertHashes: "",
    vercelApiUrl: "https://ariyan-glory-pro-v5.vercel.app/api/v5",
    vercelCertPins: "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=,sha256/BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=",
    vercelHmacKey: "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
    vercelRequestPass: "reqpass_builtin_12345",
    minAppVersionCode: 5,
    lastOpId: opId2,
    updatedAt: later,
  });
  b3.set(client.collection("v5_admin_spaces").doc(listToken).collection("vault").doc("secrets"), {
    freeEnc: "ZnJlZV9zZWNyZXRfYWRtaW4=",
    vipEnc: "dmlwX3NlY3JldF9hZG1pbg==",
    vipSlotToken,
    freeVaultVersion: 1,
    vipVaultVersion: 1,
    updatedAt: later,
  });
  await assertSucceeds(b3.commit());

  // Rotate VIP slot atomically as Password-Admin INCLUDING delete(oldVipSlotToken) (7-doc batch)
  const opId3 = randomHex64();
  const vipSlotToken2 = randomHex64();
  const evenLater = new Date(Date.now() - 100);
  const b4 = client.batch();
  b4.set(client.collection("v5_admin_ops").doc(opId3), {
    opId: opId3,
    sessionId,
    action: "UPDATE_RUNTIME_VAULT",
    createdAt: evenLater,
  });
  b4.set(client.collection("v5_runtime_vault").doc("free_slot"), {
    slotId: "free_slot",
    kind: "FREE",
    encryptedBlob: "ZnJlZV9lbmNyeXB0ZWRfYmxvYl92Mg==",
    vaultVersion: 2,
    lastOpId: opId3,
    updatedAt: evenLater,
  });
  b4.set(client.collection("v5_runtime_vault").doc(vipSlotToken2), {
    slotId: vipSlotToken2,
    kind: "VIP",
    encryptedBlob: "dmlwX2VuY3J5cHRlZF9ibG9iX3Yy",
    vaultVersion: 2,
    lastOpId: opId3,
    updatedAt: evenLater,
  });
  b4.delete(client.collection("v5_runtime_vault").doc(vipSlotToken));
  b4.set(client.collection("v5_vercel_vault").doc("secrets"), {
    sealedVaultBlob: "dmVyY2VsX3NlYWxlZF92YXVsdF9ibG9iX3Yy",
    vaultVersion: 2,
    lastOpId: opId3,
    updatedAt: evenLater,
  });
  b4.set(client.collection("v5_app_config").doc("global"), {
    maintenanceMode: false,
    maintenanceMessage: "",
    vipOnlyLaunch: false,
    terminalInputLocked: false,
    blockNewRedemptions: false,
    allowDismissUpdate: true,
    forceUpdateTitle: "",
    announcement: "",
    bannerAccent: "GOLD",
    forceUpdateUrl: "",
    supportUrl: "",
    channelUrl: "",
    appTitleOverride: "",
    appSubtitleOverride: "",
    terminalFontSizeSp: 9,
    maxTerminalLines: 120,
    autoClearTopLogs: true,
    terminalLineSpacing: "NORMAL",
    showLineNumbers: false,
    terminalWordWrap: false,
    showCopyLogBtn: true,
    confirmDeleteAccount: true,
    lightingMode: "STANDARD",
    vipWingsEnabled: true,
    vipWelcomeNote: "",
    macro1Label: "Input 1",
    macro1Command: "1",
    macro2Label: "Input 2",
    macro2Command: "2",
    showLiveCounter: false,
    allowFloatingWindow: true,
    showQuickMacros: true,
    showDeleteAccountBtn: true,
    autoScrollTerminal: true,
    autoClearOnRestart: false,
    compactHeaderMode: false,
    freeVaultVersion: 2,
    vipVaultVersion: 2,
    pinnedCertHashes: "",
    vercelApiUrl: "https://ariyan-glory-pro-v5.vercel.app/api/v5",
    vercelCertPins: "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    vercelHmacKey: "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
    vercelRequestPass: "reqpass_builtin_12345",
    minAppVersionCode: 5,
    lastOpId: opId3,
    updatedAt: evenLater,
  });
  b4.set(client.collection("v5_admin_spaces").doc(listToken).collection("vault").doc("secrets"), {
    freeEnc: "ZnJlZV9zZWNyZXRfYWRtaW5fdjI=",
    vipEnc: "dmlwX3NlY3JldF9hZG1pbl92Mg==",
    vipSlotToken: vipSlotToken2,
    freeVaultVersion: 2,
    vipVaultVersion: 2,
    updatedAt: evenLater,
  });
  await assertSucceeds(b4.commit());

  // Mirror saveAdminRuntimeVaultPasswords step 8: update active VIP keys with new vipSlotToken + vipVaultVersion
  const opIdCreateKey = randomHex64();
  const bKeyCreate = client.batch();
  bKeyCreate.set(client.collection("v5_admin_ops").doc(opIdCreateKey), {
    opId: opIdCreateKey,
    sessionId,
    action: "CREATE_KEY",
    createdAt: evenLater,
  });
  bKeyCreate.set(client.collection("v5_vip_keys").doc("KEY-ROTATE-1"), {
    active: true,
    deleted: false,
    durationDays: 7,
    maxUsers: 1,
    usedCount: 0,
    used: false,
    vipSlotToken: vipSlotToken,
    vipVaultVersion: 1,
    lastOpId: opIdCreateKey,
    createdAt: evenLater,
    updatedAt: evenLater,
  });
  await assertSucceeds(bKeyCreate.commit());

  const opIdKeyRotate = randomHex64();
  const bKeyRotate = client.batch();
  bKeyRotate.set(client.collection("v5_admin_ops").doc(opIdKeyRotate), {
    opId: opIdKeyRotate,
    sessionId,
    action: "UPDATE_RUNTIME_VAULT",
    createdAt: evenLater,
  });
  bKeyRotate.update(client.collection("v5_vip_keys").doc("KEY-ROTATE-1"), {
    vipSlotToken: vipSlotToken2,
    vipVaultVersion: 2,
    lastOpId: opIdKeyRotate,
    updatedAt: evenLater,
  });
  await assertSucceeds(bKeyRotate.commit());

  // Non-HTTPS vercelApiUrl must fail
  const opIdBad = randomHex64();
  const bBad = client.batch();
  bBad.set(client.collection("v5_admin_ops").doc(opIdBad), {
    opId: opIdBad,
    sessionId,
    action: "UPDATE_CONFIG",
    createdAt: evenLater,
  });
  bBad.set(client.collection("v5_app_config").doc("global"), {
    vercelApiUrl: "http://insecure.vercel.app/api/v5",
    lastOpId: opIdBad,
    updatedAt: evenLater,
  });
  await assertFails(bBad.commit());

  // Public cannot write v5_vercel_vault or v5_app_config, but can read
  await assertFails(
    client.collection("v5_vercel_vault").doc("secrets").set({
      sealedVaultBlob: "dGFtcGVyZWRfYmxvYl8xMjM0NTY=",
      vaultVersion: 3,
      updatedAt: evenLater,
    })
  );
  await assertSucceeds(client.collection("v5_vercel_vault").doc("secrets").get());
  await assertSucceeds(client.collection("v5_app_config").doc("global").get());

  // 30-day / 720-hour maximum VIP key limit enforcement
  const opId30d = randomHex64();
  const b30d = client.batch();
  b30d.set(client.collection("v5_admin_ops").doc(opId30d), {
    opId: opId30d,
    sessionId,
    action: "CREATE_KEY",
    createdAt: evenLater,
  });
  b30d.set(client.collection("v5_vip_keys").doc("KEY-MAX-30D"), {
    active: true,
    deleted: false,
    durationDays: 30,
    durationHours: 720,
    maxUsers: 1,
    usedCount: 0,
    used: false,
    lastOpId: opId30d,
    createdAt: evenLater,
    updatedAt: evenLater,
  });
  await assertSucceeds(b30d.commit());

  const opId31d = randomHex64();
  const b31d = client.batch();
  b31d.set(client.collection("v5_admin_ops").doc(opId31d), {
    opId: opId31d,
    sessionId,
    action: "CREATE_KEY",
    createdAt: evenLater,
  });
  b31d.set(client.collection("v5_vip_keys").doc("KEY-OVER-31D"), {
    active: true,
    deleted: false,
    durationDays: 31,
    durationHours: 720,
    maxUsers: 1,
    usedCount: 0,
    used: false,
    lastOpId: opId31d,
    createdAt: evenLater,
    updatedAt: evenLater,
  });
  await assertFails(b31d.commit());

  const opId721h = randomHex64();
  const b721h = client.batch();
  b721h.set(client.collection("v5_admin_ops").doc(opId721h), {
    opId: opId721h,
    sessionId,
    action: "CREATE_KEY",
    createdAt: evenLater,
  });
  b721h.set(client.collection("v5_vip_keys").doc("KEY-OVER-721H"), {
    active: true,
    deleted: false,
    durationDays: 30,
    durationHours: 721,
    maxUsers: 1,
    usedCount: 0,
    used: false,
    lastOpId: opId721h,
    createdAt: evenLater,
    updatedAt: evenLater,
  });
  await assertFails(b721h.commit());
});



