const { test, after, before } = require('node:test')
const { randomUUID: uuid } = require('node:crypto')
const { initializeTestEnvironment, assertFails: deny, assertSucceeds: ok } = require('@firebase/rules-unit-testing')
const { doc, collection, getDocs, getDoc, setDoc, updateDoc, deleteDoc, writeBatch,
  serverTimestamp, Timestamp, setLogLevel } = require('firebase/firestore')
const owner = 'owner', member = 'member'
const path = 'financeSpaces/' + uuid()
const invite = 'financeInvitations/' + uuid()
const record = path + '/records/' + uuid()
const space = { owner, title: 'Family', ownerName:'A', member:null, memberName:null, ready:false, invite:null }
const issued = {owner,space:path.split('/')[1],issued:serverTimestamp(),state:'open',applicant:null,name:null}
const body = {type:'expense',amountMinor:50000,categoryId:null,incomeSourceId:null,walletSourceId:null,
  date:1000,comment:'Test',origin:'manual',currency:'RUB',createdAt:1000,updatedAt:1000}
const expense = {kind:'transactions',body,expense:{},expenseId:null,deleted:false,version:1,
  author:owner,authorName:'A',device:uuid(),editor:owner,edited:1000,token:uuid(),server:serverTimestamp()}
const update = {editor:member,version:2,token:uuid(),server:serverTimestamp()}
let env, a, b, x, guest
before(async () => {
  setLogLevel('silent')
  env = await initializeTestEnvironment({ projectId:'demo-sk-sync', firestore:{ host:'127.0.0.1',port:8185 } })
  const client = uid => env.authenticatedContext(uid,{firebase:{sign_in_provider:'google.com'}}).firestore()
  a=client(owner); b=client(member); x=client('stranger'); guest=env.unauthenticatedContext().firestore()
})
after(async () => { if(env) await env.cleanup() })

test('owner, consent and Google identity',async () => {
  await deny(setDoc(doc(guest,path),space))
  await deny(setDoc(doc(b,path),space))
  await ok(setDoc(doc(a,path),space))
  await deny(getDoc(doc(x,path)))
  await ok(setDoc(doc(a,record),expense))
  await deny(getDoc(doc(b,record)))
  await deny(getDoc(doc(guest,record)))
  await deny(updateDoc(doc(a,path),{member,memberName:'B'}))
  await ok(updateDoc(doc(a,path),{ready:true}))
})
test('one-time request without data access',async () => {
  const batch=writeBatch(a)
  batch.set(doc(a,invite),issued)
  batch.update(doc(a,path),{invite:invite.split('/')[1]})
  await ok(batch.commit())
  await deny(getDocs(collection(x,'financeInvitations')))
  await ok(getDoc(doc(b,invite)))
  await deny(updateDoc(doc(b,invite),{state:'requested',applicant:'stranger',name:'B'}))
  await ok(updateDoc(doc(b,invite),{state:'requested',applicant:member,name:'B'}))
  await deny(updateDoc(doc(x,invite),{state:'requested',applicant:'stranger',name:'X'}))
  await deny(getDoc(doc(b,record)))
  await deny(updateDoc(doc(b,path),{member,memberName:'B'}))
  await deny(updateDoc(doc(a,path),{member,memberName:'B',invite:null}))
})
test('atomic approval and membership',async () => {
  const batch=writeBatch(a)
  batch.update(doc(a,invite),{state:'approved'})
  batch.update(doc(a,path),{member,memberName:'B',invite:null})
  await ok(batch.commit())
  await ok(getDoc(doc(b,record)))
  await deny(updateDoc(doc(b,path),{owner:member}))
  await deny(updateDoc(doc(b,path),{title:'Other'}))
  await deny(updateDoc(doc(a,path),{member:'third'}))
  await deny(setDoc(doc(b,'financeInvitations/'+uuid()),{...issued,owner:member}))
  await deny(getDoc(doc(x,record)))
})
test('strict types, versions, immutable origin and tombstones',async () => {
  const ref=doc(b,record)
  await deny(updateDoc(ref,{...update,version:3}))
  await deny(updateDoc(ref,{...update,author:member}))
  await deny(updateDoc(ref,{...update,'body.createdAt':12}))
  await deny(updateDoc(ref,{...update,'body.amountMinor':0.01}))
  await deny(updateDoc(ref,{...update,'body.unsafe':true}))
  await deny(updateDoc(ref,{...update,server:Timestamp.fromMillis(0)}))
  await ok(updateDoc(ref,{...update,'body.amountMinor':55000}))
  await deny(updateDoc(ref,{...update,token:uuid()}))
  await deny(deleteDoc(ref))
  await ok(updateDoc(ref,{...update,token:uuid(),version:3,deleted:true,body:{}}))
})
test('payment and debit must agree',async () => {
  const ref=doc(a,path+'/records/'+uuid())
  const bill={name:'Net',templateId:null,amountMinor:50000,categoryId:null,dueDate:12,status:'pending',paidAt:null,comment:'',createdAt:1,updatedAt:1}
  await ok(setDoc(ref,{...expense,kind:'payment_instances',body:bill,author:null,authorName:null,device:null}))
  const paid={...update,editor:owner,body:{...bill,status:'paid',paidAt:12}}
  await deny(updateDoc(ref,paid))
  await deny(updateDoc(ref,{...paid,expenseId:uuid(),expense:{...body,origin:'payment',amountMinor:1}}))
  await ok(updateDoc(ref,{...paid,author:owner,authorName:'A',device:uuid(),expenseId:uuid(),expense:{...body,origin:'payment'}}))
  await deny(updateDoc(ref,{...paid,version:3,token:uuid(),'expense.amountMinor':1}))
  await ok(setDoc(doc(b,ref.path),{...expense,...update,kind:"payment_instances",version:3,token:uuid(),body:bill,expense:{},expenseId:null,author:null,authorName:null,device:null}))
})
test('revocation preserves history, code cannot be replayed',async () => {
  await ok(updateDoc(doc(a,path),{member:null,memberName:null}))
  await deny(getDoc(doc(b,record)))
  await deny(setDoc(doc(b,path+'/records/'+uuid()),{...expense,author:member,editor:member}))
  await ok(getDoc(doc(a,record)))
  await deny(updateDoc(doc(a,path),{invite:invite.split('/')[1]}))
  await deny(updateDoc(doc(b,invite),{state:'requested'}))
})
test('expired invitation and cancellation',async () => {
  const key=uuid(), p='financeInvitations/'+key
  await env.withSecurityRulesDisabled(async context=>{
    const db=context.firestore()
    await setDoc(doc(db,p),{...issued,issued:Timestamp.fromMillis(Date.now()-86401000)})
    await updateDoc(doc(db,path),{invite:key})
  })
  await deny(getDoc(doc(b,p)))
  await deny(updateDoc(doc(b,p),{state:'requested',applicant:member,name:'B'}))
  const batch=writeBatch(a)
  batch.update(doc(a,p),{state:'cancelled'})
  batch.update(doc(a,path),{invite:null})
  await ok(batch.commit())
})
