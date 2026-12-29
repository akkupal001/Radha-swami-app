const test = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = process.env.GCP_PROJECT || 'demo-no-project';
const [EMULATOR_HOST, EMULATOR_PORT_STR] = (process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8085').split(':');
const EMULATOR_PORT = parseInt(EMULATOR_PORT_STR, 10);

const STORE_ID = 'radha-swami-store';
const OWNER_UID = 'owner-uid-1';
const STAFF_UID = 'staff-uid-2';
const STAFF_EMAIL = 'staff1@gmail.com';
const CUSTOMER_UID = 'customer-uid-3';
const OTHER_UID = 'other-uid-4';
const CUSTOMER_PHONE = '9837412560';

function pastTs(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function storeDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    storeName: 'Radha Swami General and Kirana Store',
    ownerUid: OWNER_UID,
    ownerEmail: 'eng.akashpal@gmail.com',
    staffEmails: [STAFF_EMAIL],
    memberUids: [OWNER_UID],
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function partyDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    name: 'Ramesh Sharma',
    phone: CUSTOMER_PHONE,
    phone10: CUSTOMER_PHONE,
    address: 'Rati ka Nagla',
    partyType: 'CUSTOMER',
    customerUid: '',
    lastAppLoginAt: 0,
    clientCreatedAt: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function productDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    name: 'Aashirvaad Atta 5kg',
    category: 'Atta & Grains',
    unit: 'bag',
    purchasePrice: 210,
    sellingPrice: 245,
    stockQty: 20,
    lowStockThreshold: 5,
    barcode: '8901725121111',
    updatedAtMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function catalogDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    name: 'Aashirvaad Atta 5kg',
    category: 'Atta & Grains',
    unit: 'bag',
    inStock: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function txDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    partyCloudId: 'party-1',
    partyPhone10: CUSTOMER_PHONE,
    customerUid: CUSTOMER_UID,
    type: 'UDHAR',
    amount: 450,
    note: 'Atta + Oil',
    billNumber: 'RSK-1001',
    attachmentNote: '',
    timestampMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function billDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    billNumber: 'RSK-1001',
    billType: 'KACHA',
    customerCloudId: 'party-1',
    customerName: 'Ramesh Sharma',
    customerPhone: CUSTOMER_PHONE,
    customerPhone10: CUSTOMER_PHONE,
    customerUid: CUSTOMER_UID,
    itemsJson: '[]',
    subtotal: 245,
    discountAmount: 0,
    gstAmount: 0,
    grandTotal: 245,
    paymentMode: 'UDHAR',
    timestampMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function stickyDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    title: 'Customer App Order',
    customerCloudId: 'party-1',
    customerName: 'Ramesh Sharma',
    customerPhone: CUSTOMER_PHONE,
    customerPhone10: CUSTOMER_PHONE,
    customerUid: CUSTOMER_UID,
    itemsText: '1 bag Aashirvaad Atta 5kg',
    expectedTime: '6 PM',
    priorityColor: 'SKY',
    status: 'PENDING',
    pinned: true,
    updatedBy: 'Customer (Ramesh Sharma)',
    updatedAtMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function inviteDoc(overrides = {}) {
  const ts = pastTs();
  return {
    storeId: STORE_ID,
    phone10: CUSTOMER_PHONE,
    partyCloudId: 'party-1',
    customerName: 'Ramesh Sharma',
    customerUid: '',
    pinPrefix: '9837',
    netBalance: 450,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

let testEnv;

test.before(async () => {
  const rules = fs.readFileSync('firestore.rules', 'utf8');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: EMULATOR_HOST,
      port: EMULATOR_PORT,
    },
  });
});

test.after(async () => {
  await testEnv?.cleanup();
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test('unauthenticated users cannot read or write store data', async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.doc(`stores/${STORE_ID}`).get());
  await assertFails(unauth.doc(`stores/${STORE_ID}/parties/party-1`).set(partyDoc()));
  await assertFails(unauth.collection(`stores/${STORE_ID}/catalog`).get());
});

test('owner can create store, manage inventory, khata, bills, and catalog', async () => {
  const owner = testEnv.authenticatedContext(OWNER_UID, {
    email: 'eng.akashpal@gmail.com',
    email_verified: true,
  }).firestore();

  await assertSucceeds(owner.doc(`stores/${STORE_ID}`).set(storeDoc()));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/parties/party-1`).set(partyDoc({ customerUid: CUSTOMER_UID })));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/products/prod-1`).set(productDoc()));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/catalog/prod-1`).set(catalogDoc()));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/transactions/tx-1`).set(txDoc()));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/bills/bill-1`).set(billDoc()));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/customer_invites/${CUSTOMER_PHONE}`).set(inviteDoc()));

  await assertSucceeds(owner.collection(`stores/${STORE_ID}/parties`).get());
  await assertSucceeds(owner.collection(`stores/${STORE_ID}/products`).get());
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/products/prod-1`).update({
    stockQty: 15,
    updatedAt: pastTs(500),
  }));
});

test('authorized staff email can join memberUids and edit shared store records', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`stores/${STORE_ID}`).set(storeDoc());
    await db.doc(`stores/${STORE_ID}/parties/party-1`).set(partyDoc());
  });

  const staff = testEnv.authenticatedContext(STAFF_UID, {
    email: STAFF_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(staff.doc(`stores/${STORE_ID}`).get());
  await assertSucceeds(staff.doc(`stores/${STORE_ID}`).update({
    memberUids: [OWNER_UID, STAFF_UID],
    updatedAt: pastTs(500),
  }));

  await assertSucceeds(staff.collection(`stores/${STORE_ID}/parties`).get());
  await assertSucceeds(staff.doc(`stores/${STORE_ID}/parties/party-1`).update({
    address: 'Updated Address',
    updatedAt: pastTs(500),
  }));

  // Unauthorized user cannot join staff memberUids
  const stranger = testEnv.authenticatedContext(OTHER_UID, {
    email: 'stranger@gmail.com',
    email_verified: true,
  }).firestore();
  await assertFails(stranger.doc(`stores/${STORE_ID}`).update({
    memberUids: [OWNER_UID, STAFF_UID, OTHER_UID],
    updatedAt: pastTs(500),
  }));
  await assertFails(stranger.collection(`stores/${STORE_ID}/products`).get());
});

test('customer can only view own records, price-free catalog, and submit pending orders', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`stores/${STORE_ID}`).set(storeDoc());
    await db.doc(`stores/${STORE_ID}/parties/party-1`).set(partyDoc({ customerUid: CUSTOMER_UID }));
    await db.doc(`stores/${STORE_ID}/parties/party-2`).set(partyDoc({ name: 'Other Customer', phone: '9111111111', phone10: '9111111111', customerUid: OTHER_UID }));
    await db.doc(`stores/${STORE_ID}/products/prod-1`).set(productDoc());
    await db.doc(`stores/${STORE_ID}/catalog/prod-1`).set(catalogDoc());
    await db.doc(`stores/${STORE_ID}/bills/bill-1`).set(billDoc({ customerUid: CUSTOMER_UID }));
    await db.doc(`stores/${STORE_ID}/bills/bill-2`).set(billDoc({ customerUid: OTHER_UID, billNumber: 'RSK-1002' }));
    await db.doc(`stores/${STORE_ID}/transactions/tx-1`).set(txDoc({ customerUid: CUSTOMER_UID }));
    await db.doc(`stores/${STORE_ID}/customer_invites/${CUSTOMER_PHONE}`).set(inviteDoc());
  });

  const customer = testEnv.authenticatedContext(CUSTOMER_UID, {
    email: 'ramesh@gmail.com',
    email_verified: true,
  }).firestore();

  // Allowed: single invite get + claim
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/customer_invites/${CUSTOMER_PHONE}`).get());
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/customer_invites/${CUSTOMER_PHONE}`).update({
    customerUid: CUSTOMER_UID,
    updatedAt: pastTs(500),
  }));
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/customer_links/${CUSTOMER_UID}`).set({
    storeId: STORE_ID,
    uid: CUSTOMER_UID,
    phone10: CUSTOMER_PHONE,
    partyCloudId: 'party-1',
    customerName: 'Ramesh Sharma',
    createdAt: pastTs(500),
    updatedAt: pastTs(500),
  }));

  // Allowed: price-free catalog, own party, own filtered bills/txs, pending order
  await assertSucceeds(customer.collection(`stores/${STORE_ID}/catalog`).get());
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/parties/party-1`).get());
  await assertSucceeds(customer.collection(`stores/${STORE_ID}/bills`).where('customerUid', '==', CUSTOMER_UID).get());
  await assertSucceeds(customer.collection(`stores/${STORE_ID}/transactions`).where('customerUid', '==', CUSTOMER_UID).get());
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/sticky_notes/order-1`).set(stickyDoc()));

  // Allowed: own customer JAMA UPI payment
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/transactions/pay-1`).set(txDoc({
    type: 'JAMA',
    amount: 250,
    customerUid: CUSTOMER_UID,
    attachmentNote: 'CUSTOMER_UPI_PENDING',
    note: 'UPI Online Payment (Customer App)',
  })));

  // Allowed: own customer JAMA offline cash payment
  await assertSucceeds(customer.doc(`stores/${STORE_ID}/transactions/pay-cash-1`).set(txDoc({
    type: 'JAMA',
    amount: 500,
    customerUid: CUSTOMER_UID,
    attachmentNote: 'CUSTOMER_CASH_PENDING',
    note: 'Cash Offline Payment (Customer App)',
  })));

  // Denied: owner khata, all parties, prices/products, invite listing, other customer records
  await assertFails(customer.collection(`stores/${STORE_ID}/parties`).get());
  await assertFails(customer.doc(`stores/${STORE_ID}/parties/party-2`).get());
  await assertFails(customer.collection(`stores/${STORE_ID}/products`).get());
  await assertFails(customer.doc(`stores/${STORE_ID}/products/prod-1`).get());
  await assertFails(customer.collection(`stores/${STORE_ID}/customer_invites`).get());
  await assertFails(customer.doc(`stores/${STORE_ID}/bills/bill-2`).get());
  await assertFails(customer.collection(`stores/${STORE_ID}/bills`).get());
  await assertFails(customer.doc(`stores/${STORE_ID}/sticky_notes/order-2`).set(stickyDoc({ status: 'SENT' })));
  await assertFails(customer.doc(`stores/${STORE_ID}/sticky_notes/order-3`).set(stickyDoc({ customerUid: OTHER_UID })));
  await assertFails(customer.doc(`stores/${STORE_ID}/transactions/pay-bad-1`).set(txDoc({ type: 'UDHAR', amount: 100, customerUid: CUSTOMER_UID, attachmentNote: 'CUSTOMER_UPI_PENDING' })));
  await assertFails(customer.doc(`stores/${STORE_ID}/transactions/pay-bad-2`).set(txDoc({ type: 'JAMA', amount: 100, customerUid: OTHER_UID, attachmentNote: 'CUSTOMER_UPI_PENDING' })));
  await assertFails(customer.doc(`stores/${STORE_ID}/transactions/pay-bad-3`).set(txDoc({ type: 'JAMA', amount: 100, customerUid: CUSTOMER_UID, attachmentNote: '' })));
});

test('schema rejects invalid prices, future timestamps, mismatched storeId, and immutable createdAt changes', async () => {
  const owner = testEnv.authenticatedContext(OWNER_UID, {
    email: 'eng.akashpal@gmail.com',
    email_verified: true,
  }).firestore();
  await assertSucceeds(owner.doc(`stores/${STORE_ID}`).set(storeDoc()));
  await assertFails(owner.doc(`stores/${STORE_ID}/products/bad-1`).set(productDoc({ sellingPrice: -10 })));
  await assertFails(owner.doc(`stores/${STORE_ID}/products/bad-2`).set(productDoc({ storeId: 'wrong-store' })));
  await assertFails(owner.doc(`stores/${STORE_ID}/products/bad-3`).set(productDoc({ createdAt: new Date(Date.now() + 60000) })));
  await assertSucceeds(owner.doc(`stores/${STORE_ID}/products/good-1`).set(productDoc()));
  await assertFails(owner.doc(`stores/${STORE_ID}/products/good-1`).update({
    createdAt: new Date(Date.now() - 100000),
    updatedAt: pastTs(500),
  }));
});
