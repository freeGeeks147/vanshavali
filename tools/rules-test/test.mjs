import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, updateDoc, deleteDoc, writeBatch, serverTimestamp, Timestamp, collection, query, where, getDocs, increment, deleteField, Bytes } from 'firebase/firestore';
import fs from 'node:fs';

const env = await initializeTestEnvironment({
  projectId: 'demo-vanshavali',
  firestore: { rules: fs.readFileSync('firestore.rules', 'utf8'), host: '127.0.0.1', port: 8085 },
});
let failures = 0, passes = 0;
async function check(name, p) {
  try { await p; passes++; console.log('ok   ' + name); }
  catch (e) { failures++; console.log('FAIL ' + name + ': ' + e.message.split('\n')[0]); }
}
const F = 'fam1';
// Seed: owner Asha, editor Ravi, viewer Vinay; a person; an old 100-year invite; an invite made 20 minutes ago.
await env.withSecurityRulesDisabled(async (ctx) => {
  const db = ctx.firestore();
  await setDoc(doc(db, 'families', F), { name: 'Sharma Parivar', ownerUid: 'asha', createdAt: Timestamp.now() });
  await setDoc(doc(db, `families/${F}/members/asha`), { role: 'owner', name: 'Asha' });
  await setDoc(doc(db, `families/${F}/members/ravi`), { role: 'editor', name: 'Ravi' });
  await setDoc(doc(db, `families/${F}/members/vinay`), { role: 'viewer', name: 'Vinay' });
  await setDoc(doc(db, `families/${F}/persons/1`), { givenName: 'Suresh' });
  const old = new Date(Date.now() - 20 * 60000);
  await setDoc(doc(db, 'invites/OLDCODE1'), { familyId: F, role: 'editor', createdBy: 'asha', createdAt: Timestamp.fromDate(old), expiresAt: Timestamp.fromDate(new Date(Date.now() + 1e11)) });
  await setDoc(doc(db, `families/${F}/feed/p1`), { kind: 'NEWS', authorUid: 'ravi', authorName: 'Ravi', text: 'hi', personIds: [], relation: null, years: null, createdAt: Timestamp.now(), reactions: {}, commentCount: 0, hasPhoto: false });
});
const as = (uid) => env.authenticatedContext(uid).firestore();
const asha = as('asha'), ravi = as('ravi'), vinay = as('vinay'), stranger = as('stranger'), kiran = as('kiran'), mohan = as('mohan');

// --- Strangers see nothing.
await check('stranger cannot read the tree', assertFails(getDoc(doc(stranger, `families/${F}/persons/1`))));
await check('stranger cannot read the family', assertFails(getDoc(doc(stranger, `families/${F}`))));
await check('stranger cannot read members', assertFails(getDocs(collection(stranger, `families/${F}/members`))));
await check('stranger cannot read news', assertFails(getDoc(doc(stranger, `families/${F}/feed/p1`))));
await check('stranger can check own membership', assertSucceeds(getDoc(doc(stranger, `families/${F}/members/stranger`))));
await check("stranger cannot check someone else's membership", assertFails(getDoc(doc(stranger, `families/${F}/members/ravi`))));

// --- QR codes.
const invite = (db, code, by, extra = {}) => setDoc(doc(db, 'invites/' + code), { familyId: F, role: 'editor', createdBy: by, createdAt: serverTimestamp(), expiresAt: Timestamp.fromDate(new Date(Date.now() + 600000)), ...extra });
await check('editor can make a QR code', assertSucceeds(invite(ravi, 'RAVICODE', 'ravi')));
await check('viewer cannot make a QR code', assertFails(invite(vinay, 'VINAYCOD', 'vinay')));
await check('stranger cannot make a QR code', assertFails(invite(stranger, 'STRANGER', 'stranger')));
await check('QR code must use server time', assertFails(setDoc(doc(ravi, 'invites/FAKETIME'), { familyId: F, role: 'editor', createdBy: 'ravi', createdAt: Timestamp.fromDate(new Date(Date.now() + 3600e3)), expiresAt: Timestamp.now() })));
await check('QR code cannot make owners', assertFails(invite(ravi, 'OWNERCOD', 'ravi', { role: 'owner' })));
const joinWith = (db, uid, code) => setDoc(doc(db, `families/${F}/members/${uid}`), { role: 'editor', name: 'X', invite: code, joinedAt: serverTimestamp(), how: 'qr', addedBy: 'ravi' });
await check('fresh QR code lets a relative in', assertSucceeds(joinWith(kiran, 'kiran', 'RAVICODE')));
await check('...and then they can read the tree', assertSucceeds(getDoc(doc(kiran, `families/${F}/persons/1`))));
await check('old (20 min / 100-year) code lets nobody in', assertFails(joinWith(stranger, 'stranger', 'OLDCODE1')));
await check('code for the wrong role fails', assertFails(setDoc(doc(mohan, `families/${F}/members/mohan`), { role: 'viewer', name: 'M', invite: 'RAVICODE' })));

// --- Asking to join.
const req = (db, uid, extra = {}) => setDoc(doc(db, `families/${F}/requests/${uid}`), { name: 'Rohan', surname: 'Gupta', gender: 'MALE', relation: 'SISTER', personId: 1, personName: 'Suresh', status: 'pending', createdAt: serverTimestamp(), ...extra });
await check('stranger can ask to join', assertSucceeds(req(stranger, 'stranger')));
await check('cannot ask in someone else\'s name', assertFails(req(stranger, 'mohan')));
await check('cannot send an already-accepted request', assertFails(req(mohan, 'mohan', { status: 'accepted' })));
await check('member cannot ask (already in)', assertFails(req(ravi, 'ravi')));
await check('asker can read own request', assertSucceeds(getDoc(doc(stranger, `families/${F}/requests/stranger`))));
await check('asker still cannot read the tree', assertFails(getDoc(doc(stranger, `families/${F}/persons/1`))));
await check('stranger cannot list requests', assertFails(getDocs(collection(stranger, `families/${F}/requests`))));
await check('viewer cannot list requests', assertFails(getDocs(query(collection(vinay, `families/${F}/requests`), where('status', '==', 'pending')))));
await check('editor lists pending requests', assertSucceeds(getDocs(query(collection(ravi, `families/${F}/requests`), where('status', '==', 'pending')))));
await check('asker cannot accept themselves', assertFails(updateDoc(doc(stranger, `families/${F}/requests/stranger`), { status: 'accepted', decidedBy: 'stranger' })));
await check('asker cannot add themselves as member', assertFails(setDoc(doc(stranger, `families/${F}/members/stranger`), { role: 'editor', name: 'R', how: 'request', addedBy: 'stranger', joinedAt: serverTimestamp() })));
const accept = (db, me, uid) => {
  const b = writeBatch(db);
  b.set(doc(db, `families/${F}/members/${uid}`), { role: 'editor', name: 'Rohan Gupta', joinedAt: serverTimestamp(), how: 'request', addedBy: me, addedByName: 'Ravi' });
  b.update(doc(db, `families/${F}/requests/${uid}`), { status: 'accepted', decidedBy: me, decidedByName: 'Ravi', decidedAt: serverTimestamp() });
  return b.commit();
};
await check('viewer cannot accept', assertFails(accept(vinay, 'vinay', 'stranger')));
await check('editor cannot add a member without a request', assertFails(accept(ravi, 'ravi', 'nobody')));
await check('editor accepts a request', assertSucceeds(accept(ravi, 'ravi', 'stranger')));
await check('accepted asker now reads the tree', assertSucceeds(getDoc(doc(stranger, `families/${F}/persons/1`))));
await check('accepted asker lists themselves among families', assertSucceeds(setDoc(doc(stranger, 'users/stranger'), { familyIds: [F] }, { merge: true })));
await check('asker clears own answered request', assertSucceeds(deleteDoc(doc(stranger, `families/${F}/requests/stranger`))));
await check('mohan asks', assertSucceeds(req(mohan, 'mohan')));
await check('editor declines', assertSucceeds(updateDoc(doc(ravi, `families/${F}/requests/mohan`), { status: 'declined', decidedBy: 'ravi', decidedByName: 'Ravi', decidedAt: serverTimestamp() })));
await check('declined: still cannot read', assertFails(getDoc(doc(mohan, `families/${F}/persons/1`))));
await check('declined request cannot be turned into a membership', assertFails(accept(ravi, 'ravi', 'mohan')));

// --- News.
const post = (db, uid, extra = {}) => setDoc(doc(db, `families/${F}/feed/${uid}-post`), { kind: 'NEWS', authorUid: uid, authorName: 'N', text: 'Hello', personIds: [1], relation: null, years: null, createdAt: serverTimestamp(), reactions: {}, commentCount: 0, hasPhoto: false, ...extra });
await check('viewer can post news', assertSucceeds(post(vinay, 'vinay')));
await check('stranger cannot post', assertFails(post(mohan, 'mohan')));
await check('cannot post as someone else', assertFails(setDoc(doc(vinay, `families/${F}/feed/x`), { kind: 'NEWS', authorUid: 'ravi', authorName: 'N', text: 'x', personIds: [], relation: null, years: null, createdAt: serverTimestamp(), reactions: {}, commentCount: 0, hasPhoto: false })));
await check('cannot post with fake reactions', assertFails(post(vinay, 'vinay2', { reactions: { a: '🙏', b: '🙏' } })));
await check('react with own key', assertSucceeds(updateDoc(doc(vinay, `families/${F}/feed/p1`), { 'reactions.vinay': '🙏' })));
await check("cannot set someone else's reaction", assertFails(updateDoc(doc(vinay, `families/${F}/feed/p1`), { 'reactions.ravi': '❤️' })));
await check('take back own reaction', assertSucceeds(updateDoc(doc(vinay, `families/${F}/feed/p1`), { 'reactions.vinay': deleteField() })));
await check('cannot edit the text of a post', assertFails(updateDoc(doc(vinay, `families/${F}/feed/p1`), { text: 'changed' })));
const comment = (db, uid) => { const b = writeBatch(db); b.set(doc(collection(db, `families/${F}/feed/p1/comments`)), { authorUid: uid, authorName: 'V', text: 'Badhai!', createdAt: serverTimestamp() }); b.update(doc(db, `families/${F}/feed/p1`), { commentCount: increment(1) }); return b.commit(); };
await check('member comments', assertSucceeds(comment(vinay, 'vinay')));
await check('stranger cannot comment', assertFails(comment(mohan, 'mohan')));
await check('cannot jump the comment count', assertFails(updateDoc(doc(vinay, `families/${F}/feed/p1`), { commentCount: 10 })));
const photoPost = (db, uid, bytes) => { const b = writeBatch(db); const d = doc(db, `families/${F}/feed/${uid}-photo`); b.set(d, { kind: 'NEWS', authorUid: uid, authorName: 'N', text: '', personIds: [], relation: null, years: null, createdAt: serverTimestamp(), reactions: {}, commentCount: 0, hasPhoto: true }); b.set(doc(db, `families/${F}/feed/${uid}-photo/photo/main`), { data: Bytes.fromUint8Array(bytes), authorUid: uid }); return b.commit(); };
await check('post with a photo', assertSucceeds(photoPost(ravi, 'ravi', new Uint8Array(200000))));
await check('photo too big is refused', assertFails(photoPost(asha, 'asha', new Uint8Array(950000))));
await check('member sees the photo', assertSucceeds(getDoc(doc(vinay, `families/${F}/feed/ravi-photo/photo/main`))));
await check('stranger cannot see the photo', assertFails(getDoc(doc(mohan, `families/${F}/feed/ravi-photo/photo/main`))));
await check("cannot delete someone else's post", assertFails(deleteDoc(doc(vinay, `families/${F}/feed/p1`))));
await check('owner can delete any post', assertSucceeds(deleteDoc(doc(asha, `families/${F}/feed/p1`))));
const day = (db, uid) => setDoc(doc(db, `families/${F}/feed/birthday-1-2026-12-17`), { kind: 'BIRTHDAY', authorUid: uid, authorName: '', text: '', personIds: [1], relation: null, years: 56, createdAt: serverTimestamp(), reactions: {}, commentCount: 0, hasPhoto: false });
await check('first phone makes the birthday post', assertSucceeds(day(vinay, 'vinay')));
await check('second phone cannot overwrite it', assertFails(day(ravi, 'ravi')));

await env.cleanup();
console.log(`\n${passes} passed, ${failures} failed`);
process.exit(failures ? 1 : 0);
