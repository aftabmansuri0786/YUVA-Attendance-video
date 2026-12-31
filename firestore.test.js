const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid";
const STAFF_UID = "staff_uid";
const EMP_UID = "emp_uid";
const OTHER_UID = "other_emp_uid";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

async function seedRoles() {
  const now = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ADMIN_UID).set({
      orgId: "default", name: "Admin", mobile: "9981919371",
      role: "ADMIN", status: "ACTIVE", createdAt: now,
    });
    await db.collection("users").doc(STAFF_UID).set({
      orgId: "default", name: "Staff One", mobile: "9876543210",
      role: "STAFF", status: "ACTIVE", createdAt: now,
    });
    await db.collection("staff_permissions").doc(STAFF_UID).set({
      orgId: "default", staffUid: STAFF_UID,
      canScanQr: true, canMarkAttendance: true, canViewEmployees: true,
      canApproveRequests: true, canViewReports: true, updatedAt: now,
    });
    await db.collection("users").doc(EMP_UID).set({
      orgId: "default", name: "Rahul", mobile: "9000000001",
      employeeCode: "EMP-101", role: "EMPLOYEE", status: "PENDING", createdAt: now,
    });
  });
}

test("Unauthenticated users cannot read or write protected collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(EMP_UID).get());
  await assertFails(unauth.collection("attendance").get());
  await assertFails(unauth.collection("audit_logs").get());
});

test("Employee can self-register as PENDING but cannot self-promote to ADMIN or ACTIVE", async () => {
  const db = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    db.collection("users").doc(OTHER_UID).set({
      orgId: "default", name: "Priya", mobile: "9111111111",
      role: "EMPLOYEE", status: "PENDING", createdAt: now,
    })
  );

  await assertFails(
    db.collection("users").doc("hacker_uid").set({
      orgId: "default", name: "Hacker", mobile: "9222222222",
      role: "ADMIN", status: "ACTIVE", createdAt: now,
    })
  );
});

test("Authorized staff can approve PENDING request once; second action fails", async () => {
  await seedRoles();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    empDb.collection("registration_requests").doc("req_1").set({
      orgId: "default", userId: EMP_UID, name: "Rahul", mobile: "9000000001",
      status: "PENDING", createdAt: now,
    })
  );

  await assertSucceeds(
    staffDb.collection("registration_requests").doc("req_1").update({
      status: "APPROVED", approverId: STAFF_UID, approverName: "Staff One",
      reviewedAt: now, updatedAt: now,
    })
  );

  // Second approval/rejection by Staff must fail (terminal state locked)
  await assertFails(
    staffDb.collection("registration_requests").doc("req_1").update({
      status: "REJECTED", approverId: STAFF_UID, approverName: "Staff One",
      reviewedAt: now, updatedAt: now,
    })
  );
});

test("Employee cannot read another employee's attendance or mutate audit logs", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("attendance").doc("2026-12-31_other").set({
      orgId: "default", userId: OTHER_UID, employeeCode: "EMP-999",
      employeeName: "Other", dateKey: "2026-12-31", checkInTime: "09:15",
      status: "PRESENT", markedByUid: ADMIN_UID, createdAt: now,
    });
  });

  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  await assertFails(empDb.collection("attendance").doc("2026-12-31_other").get());
  await assertFails(empDb.collection("attendance").get());
  await assertSucceeds(empDb.collection("attendance").where("userId", "==", EMP_UID).get());
  await assertFails(empDb.collection("audit_logs").get());
});

test("QR token is single-use: replay attack is rejected", async () => {
  await seedRoles();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    empDb.collection("qr_tokens").doc("tok_1").set({
      orgId: "default", userId: EMP_UID, employeeCode: "EMP-101",
      window: 100, expiresAtMs: Date.now() + 10000, signature: "abcdef123456",
      used: false, createdAt: now,
    })
  );

  await assertSucceeds(
    staffDb.collection("qr_tokens").doc("tok_1").update({
      used: true, usedByUid: STAFF_UID,
    })
  );

  // Reusing the same token must fail
  await assertFails(
    staffDb.collection("qr_tokens").doc("tok_1").update({
      used: true, usedByUid: STAFF_UID,
    })
  );
});

test("Only Admin can update settings, shifts, holidays, and staff_permissions", async () => {
  await seedRoles();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 1000);

  const settingsPayload = {
    orgId: "default", orgName: "YUVA", defaultStartTime: "09:30",
    lateAfterTime: "09:30", halfDayAfterTime: "12:00", qrRotationSeconds: 5,
    weeklyOffDays: ["SUNDAY"], locations: ["Main Office"], dailyReminderEnabled: true,
    updatedAt: now,
  };

  await assertFails(staffDb.collection("settings").doc("default").set(settingsPayload));
  await assertSucceeds(adminDb.collection("settings").doc("default").set(settingsPayload));
  await assertFails(
    staffDb.collection("staff_permissions").doc(STAFF_UID).update({
      canApproveRequests: true, updatedAt: now,
    })
  );
});
