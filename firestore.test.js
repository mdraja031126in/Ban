import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import test, { after, before, beforeEach } from 'node:test';

const require = createRequire(
  process.env.FIREBASE_RUT_PKG || '/usr/local/lib/node_modules/@firebase/rules-unit-testing/package.json',
);
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  serverTimestamp,
} = require('firebase/firestore');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'gen-lang-client-0809981409',
    firestore: {
      rules: readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

function validProjectData(userId, projectId = 'scene_01', overrides = {}) {
  return {
    id: projectId,
    userId,
    projectName: 'Studio Scene 01',
    objectCount: 2,
    totalFaces: 12,
    sceneJson: '{"version":5,"projectName":"Studio Scene 01","objects":[]}',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

test('unauthenticated requests are denied read and write', async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ref = doc(db, 'users/alice/projects/scene_01');
  await assertFails(getDoc(ref));
  await assertFails(setDoc(ref, validProjectData('alice')));
});

test('owner can create, read, update (preserving createdAt), and delete own project', async () => {
  const db = testEnv.authenticatedContext('alice').firestore();
  const ref = doc(db, 'users/alice/projects/scene_01');

  await assertSucceeds(setDoc(ref, validProjectData('alice')));
  await assertSucceeds(getDoc(ref));

  await assertSucceeds(
    updateDoc(ref, {
      projectName: 'Studio Scene Updated',
      objectCount: 3,
      updatedAt: serverTimestamp(),
    }),
  );

  await assertSucceeds(deleteDoc(ref));
});

test('cross-user read, create, update, and delete are denied', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(
      doc(ctx.firestore(), 'users/alice/projects/scene_01'),
      validProjectData('alice'),
    );
  });

  const bobDb = testEnv.authenticatedContext('bob').firestore();
  const aliceRef = doc(bobDb, 'users/alice/projects/scene_01');
  await assertFails(getDoc(aliceRef));
  await assertFails(setDoc(doc(bobDb, 'users/alice/projects/scene_02'), validProjectData('alice', 'scene_02')));
  await assertFails(updateDoc(aliceRef, { projectName: 'Hijacked', updatedAt: serverTimestamp() }));
  await assertFails(deleteDoc(aliceRef));
});

test('malformed payloads, uid mismatch, and unexpected fields are rejected', async () => {
  const db = testEnv.authenticatedContext('alice').firestore();
  await assertFails(
    setDoc(
      doc(db, 'users/alice/projects/bad_uid'),
      validProjectData('bob', 'bad_uid'),
    ),
  );
  await assertFails(
    setDoc(
      doc(db, 'users/alice/projects/bad_extra'),
      validProjectData('alice', 'bad_extra', { adminOverride: true }),
    ),
  );
  await assertFails(
    setDoc(
      doc(db, 'users/alice/projects/empty_name'),
      validProjectData('alice', 'empty_name', { projectName: '' }),
    ),
  );
  await assertFails(
    setDoc(
      doc(db, 'users/alice/projects/neg_count'),
      validProjectData('alice', 'neg_count', { objectCount: -1 }),
    ),
  );
});
