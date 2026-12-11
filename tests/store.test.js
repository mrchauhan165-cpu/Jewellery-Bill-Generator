const test = require('node:test');
const assert = require('node:assert/strict');

function createStore() {
  const values = new Map();
  const localStorage = {
    getItem(key) { return values.has(key) ? values.get(key) : null; },
    setItem(key, value) { values.set(key, String(value)); },
    removeItem(key) { values.delete(key); }
  };
  global.localStorage = localStorage;
  global.window = { JBUtils: require('../js/utils'), localStorage: localStorage };
  delete require.cache[require.resolve('../js/store')];
  require('../js/store');
  return window.JBStore;
}

test('backup includes current draft and restore reinstates it', () => {
  const store = createStore();
  const draft = { id: 'draft-1', customer: { name: 'Test' } };
  store.saveDraft(draft);
  const backup = store.exportAll();
  assert.deepEqual(backup.draft, draft);
  assert.ok(backup.draftUpdatedAt);

  store.clearDraft();
  store.importAll(backup, 'replace');
  assert.deepEqual(store.getDraft(), draft);
});

test('backup carries the selected invoice template, paper, and copy count', () => {
  const source = createStore();
  source.saveSettings(Object.assign(source.getSettings(), {
    invoiceTemplate: 'modern', invoicePaper: 'thermal', invoiceCopies: 2
  }));
  const backup = source.exportAll();

  const destination = createStore();
  destination.importAll(backup, 'replace');
  const settings = destination.getSettings();
  assert.equal(settings.invoiceTemplate, 'modern');
  assert.equal(settings.invoicePaper, 'thermal');
  assert.equal(settings.invoiceCopies, 2);
});

test('merge sync keeps the newest saved revision for a matching bill id', () => {
  const store = createStore();
  store.importAll({
    app: 'jewellery-bill-generator', version: 1, bills: [
      { id: 'same-bill', invoiceNo: 'INV-1', updatedAt: '2026-01-01T00:00:00.000Z' }
    ]
  }, 'replace');
  store.importAll({
    app: 'jewellery-bill-generator', version: 1, settings: {},
    bills: [{ id: 'same-bill', invoiceNo: 'INV-1', notes: 'latest', updatedAt: '2026-02-01T00:00:00.000Z' }]
  }, 'merge');
  assert.equal(store.getBill('same-bill').notes, 'latest');
});

test('sync carries bill deletions so stale Drive copies do not restore them', () => {
  const source = createStore();
  source.importAll({
    app: 'jewellery-bill-generator', version: 1,
    bills: [{ id: 'to-delete', invoiceNo: 'INV-4', updatedAt: '2026-01-01T00:00:00.000Z' }]
  }, 'replace');
  source.deleteBill('to-delete');
  const backup = source.exportAll();

  const destination = createStore();
  destination.importAll({
    app: 'jewellery-bill-generator', version: 1,
    bills: [{ id: 'to-delete', invoiceNo: 'INV-4', updatedAt: '2026-01-01T00:00:00.000Z' }]
  }, 'replace');
  destination.importAll(backup, 'sync');
  assert.equal(destination.getBill('to-delete'), null);
});

test('sync imports newer settings and draft but preserves newer local edits', () => {
  const store = createStore();
  const localSettings = Object.assign(store.getSettings(), { shopName: 'Local shop' });
  store.saveSettings(localSettings);
  const localDraft = { id: 'local-draft', notes: 'local version' };
  store.saveDraft(localDraft);

  store.importAll({
    app: 'jewellery-bill-generator', version: 1,
    settings: { shopName: 'Old remote shop', updatedAt: '2000-01-01T00:00:00.000Z' },
    bills: [], draft: { id: 'remote-old' }, draftUpdatedAt: '2000-01-01T00:00:00.000Z'
  }, 'sync');
  assert.equal(store.getSettings().shopName, 'Local shop');
  assert.deepEqual(store.getDraft(), localDraft);

  store.importAll({
    app: 'jewellery-bill-generator', version: 1,
    settings: { shopName: 'New remote shop', updatedAt: '2099-01-01T00:00:00.000Z' },
    bills: [], draft: { id: 'remote-new' }, draftUpdatedAt: '2099-01-01T00:00:00.000Z'
  }, 'sync');
  assert.equal(store.getSettings().shopName, 'New remote shop');
  assert.deepEqual(store.getDraft(), { id: 'remote-new' });
});

test('restoring an older backup that omits draft leaves existing draft alone', () => {
  const store = createStore();
  const draft = { id: 'local-draft' };
  store.saveDraft(draft);
  store.importAll({ app: 'jewellery-bill-generator', version: 1, bills: [] }, 'merge');
  assert.deepEqual(store.getDraft(), draft);
});
