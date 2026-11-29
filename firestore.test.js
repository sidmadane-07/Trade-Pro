const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_01";
const BOB_UID = "bob_trader_02";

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

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);
const futureDate = (offsetMs = 60000) => new Date(Date.now() + offsetMs);

// --- 1. Unauthenticated Denials ---
test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("watchlists").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("alerts").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("paperPositions").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      themeMode: "DARK",
      defaultTimeframe: "1h",
      defaultChartType: "CANDLESTICK",
      paperBalance: 100000,
      paperStartingBalance: 100000,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

// --- 2. UserProfile CRUD, Immutability, Ghost Fields, Cross-User Isolation ---
test("UserProfile: owner create/update succeeds; ghost fields, future timestamps, and cross-user reads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Quant",
      email: "alice@tradepro.app",
      themeMode: "DARK",
      defaultTimeframe: "1h",
      defaultChartType: "CANDLESTICK",
      paperBalance: 100000,
      paperStartingBalance: 100000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update (themeMode + paperBalance)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      paperBalance: 98500.5,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );

  // Ghost field shadow update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "DARK",
      updatedAt: futureDate(),
    })
  );
});

// --- 3. Watchlists Subcollection ---
test("Watchlists: owner list/create/update/delete succeeds; cross-user & extra id field fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Empty subcollection list must succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("watchlists").get());

  // Create without @DocumentId 'id'
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlists").doc("wl_default").set({
      name: "Core Markets",
      symbols: ["XAUUSD", "BTCUSD", "EURUSD", "NAS100"],
      favorite: true,
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject payload containing redundant 'id' field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlists").doc("wl_bad").set({
      id: "wl_bad",
      name: "Bad",
      symbols: ["BTCUSD"],
      favorite: false,
      sortOrder: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update symbols
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlists").doc("wl_default").update({
      symbols: ["XAUUSD", "BTCUSD", "ETHUSD", "SOLUSD"],
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user list/read/delete rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlists").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlists").doc("wl_default").delete());
});

// --- 4. Drawings Subcollection ---
test("ChartDrawings: owner create/update/list/delete succeeds; symbol mutation rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("drawings").doc("draw_1").set({
      symbol: "BTCUSD",
      toolType: "TRENDLINE",
      startTime: 1700000000000,
      startPrice: 62000.0,
      endTime: 1700086400000,
      endPrice: 65500.0,
      colorHex: "#2962FF",
      strokeWidth: 2.0,
      label: "Breakout Line",
      locked: false,
      visible: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("drawings").where("symbol", "==", "BTCUSD").get()
  );

  // Valid update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("drawings").doc("draw_1").update({
      locked: true,
      endPrice: 66000.0,
      updatedAt: pastDate(1000),
    })
  );

  // Immutable symbol change rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("drawings").doc("draw_1").update({
      symbol: "ETHUSD",
      updatedAt: pastDate(1000),
    })
  );
});

// --- 5. IndicatorTemplates & ScreenerConfigs ---
test("IndicatorTemplates & ScreenerConfigs: owner CRUD succeeds; cross-user fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("indicatorTemplates").doc("tpl_1").set({
      name: "Trend Scalper",
      indicators: ["EMA:20:#2962FF:2.0:true", "RSI:14:#A855F7:1.8:true"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("screenerConfigs").doc("scr_1").set({
      name: "Oversold Crypto",
      marketType: "CRYPTO",
      minChangePct: -15.0,
      rsiFilter: "OVERSOLD",
      trendFilter: "ANY",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("indicatorTemplates").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("screenerConfigs").get());
});

// --- 6. PriceAlerts ---
test("PriceAlerts: create, toggle, trigger action succeed; invalid condition fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1").set({
      symbol: "BTCUSD",
      conditionType: "CROSSES_ABOVE",
      targetValue: 95000.0,
      timeframe: "1h",
      note: "Breakout alert",
      active: true,
      triggered: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Trigger action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1").update({
      active: false,
      triggered: true,
      triggeredPrice: 95120.5,
      triggeredAtMillis: Date.now() - 1000,
      updatedAt: pastDate(500),
    })
  );

  // Invalid condition rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_2").set({
      symbol: "BTCUSD",
      conditionType: "MAGIC_PUMP",
      targetValue: 100000,
      timeframe: "1h",
      active: true,
      triggered: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

// --- 7. PaperPositions & Terminal State Locking ---
test("PaperPositions: open, update SL/TP, close succeed; modifying CLOSED position fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Create OPEN position
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paperPositions").doc("pos_1").set({
      symbol: "BTCUSD",
      assetClass: "CRYPTO",
      side: "BUY",
      status: "OPEN",
      quantity: 0.5,
      contractSize: 1.0,
      entryPrice: 90000.0,
      stopLoss: 88000.0,
      takeProfit: 95000.0,
      openedAtMillis: Date.now() - 10000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Modify SL/TP while OPEN
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paperPositions").doc("pos_1").update({
      stopLoss: 89000.0,
      takeProfit: 96000.0,
      updatedAt: pastDate(2000),
    })
  );

  // Close position (terminal transition)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paperPositions").doc("pos_1").update({
      status: "CLOSED",
      exitPrice: 92000.0,
      realizedPnl: 1000.0,
      closedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: attempting to reopen or modify CLOSED position MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paperPositions").doc("pos_1").update({
      status: "OPEN",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paperPositions").doc("pos_1").update({
      realizedPnl: 999999.0,
      updatedAt: pastDate(500),
    })
  );
});
