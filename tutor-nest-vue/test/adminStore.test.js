import assert from 'node:assert/strict'
import test from 'node:test'
import { createPinia, setActivePinia } from 'pinia'

import { useAdminStore } from '../src/stores/adminStore.js'
import { learnerGateway } from '../src/gateways/learnerGateway.js'

function learner(id, username, extra = {}) {
  return {
    id,
    username,
    permissions: [],
    subjects: [],
    removedArticleIds: [],
    removedSubjects: [],
    claimedByAccountId: null,
    claimedByUsername: null,
    claimedAt: null,
    lastActivityAt: null,
    isTest: false,
    isSpecialTest: false,
    ...extra
  }
}

function freshStore() {
  setActivePinia(createPinia())
  const store = useAdminStore()
  store.students = [
    learner(1, 'alice'),
    learner(2, 'bob', { claimedByAccountId: 9, claimedByUsername: 'other' })
  ]
  store.currentStudentId = 1
  return store
}

test('adminStore keeps dirty state when switching learners', () => {
  const store = freshStore()

  store.updatePermissions(101, true)
  assert.equal(store.permissionDirty, true)
  assert.equal(store.hasUnsavedChanges(1), true)
  assert.deepEqual(store.dirtyStudentIds, [1])

  store.selectStudent(2)
  assert.equal(store.currentStudentId, 2)
  assert.equal(store.permissionDirty, false)
  assert.equal(store.hasAnyUnsavedChanges, true)
  assert.deepEqual(store.dirtyStudentIds, [1])
})

test('adminStore restores the current learner dirty state when switching back', () => {
  const store = freshStore()

  store.updatePermissions(101, true)
  store.selectStudent(2)
  store.selectStudent(1)

  assert.equal(store.permissionDirty, true)
  assert.deepEqual(store.currentPermissions, [101])
})

test('adminStore refuses to release a learner with unsaved permission changes', async () => {
  const store = freshStore()
  store.updatePermissions(101, true)

  await assert.rejects(
    () => store.releaseStudent(1),
    error => error?.code === 'learner_unsaved_changes' && /未保存/.test(error.message)
  )
  assert.deepEqual(store.dirtyStudentIds, [1])
})

test('adminStore tracks explicit article removals for incremental grants', () => {
  const store = freshStore()

  store.updatePermissions(101, true)
  store.updatePermissions(101, false)

  assert.deepEqual(store.currentPermissions, [])
  assert.deepEqual(store.currentStudent.removedArticleIds, [101])
  assert.equal(store.hasAnyUnsavedChanges, true)
})

test('adminStore removes only supplied articles when a subject is cancelled', () => {
  const store = freshStore()
  store.currentStudent.subjects = ['数学']
  store.currentStudent.permissions = [101, 202]

  store.toggleSubject('数学', false, [101])

  assert.deepEqual(store.currentStudent.subjects, [])
  assert.deepEqual(store.currentPermissions, [202])
  assert.deepEqual(store.currentStudent.removedSubjects, ['数学'])
  assert.deepEqual(store.currentStudent.removedArticleIds, [101])
})

test('adminStore ignores invalid article ids without marking a learner dirty', () => {
  const store = freshStore()

  store.updatePermissions('not-an-id', true)

  assert.deepEqual(store.currentPermissions, [])
  assert.equal(store.hasAnyUnsavedChanges, false)
})

test('adminStore saveAllPermissions returns zero when nothing is dirty', async () => {
  const store = freshStore()
  assert.equal(await store.saveAllPermissions(), 0)
})

test('adminStore saves every dirty learner and clears all dirty flags', async () => {
  const store = freshStore()
  store.students[1].claimedByAccountId = 1
  store.students[1].claimedByUsername = 'alice'
  store.updatePermissions(101, true)
  store.selectStudent(2)
  store.updatePermissions(202, true)

  const calls = []
  const original = learnerGateway.replaceContentGrants
  learnerGateway.replaceContentGrants = async (learnerId, articleIds, subjects, removedArticles, removedSubjects) => {
    calls.push({ learnerId, articleIds: [...articleIds], subjects: [...subjects], removedArticles: [...removedArticles], removedSubjects: [...removedSubjects] })
    return {
      contentGrantArticleIds: [...articleIds],
      enrolledSubjects: [...subjects]
    }
  }
  try {
    const count = await store.saveAllPermissions()
    assert.equal(count, 2)
    assert.deepEqual(calls.map(call => call.learnerId), [1, 2])
    assert.deepEqual(store.dirtyStudentIds, [])
    assert.equal(store.hasAnyUnsavedChanges, false)
  } finally {
    learnerGateway.replaceContentGrants = original
  }
})

test('adminStore stops at the first failed learner and keeps remaining dirty flags', async () => {
  const store = freshStore()
  store.updatePermissions(101, true)
  store.selectStudent(2)
  store.updatePermissions(202, true)

  const original = learnerGateway.replaceContentGrants
  learnerGateway.replaceContentGrants = async learnerId => {
    if (learnerId === 2) throw new Error('simulated save failure')
    return { contentGrantArticleIds: [101], enrolledSubjects: [] }
  }
  try {
    await assert.rejects(() => store.saveAllPermissions(), /simulated save failure/)
    assert.deepEqual(store.dirtyStudentIds, [2])
    assert.equal(store.hasUnsavedChanges(1), false)
    assert.equal(store.hasUnsavedChanges(2), true)
  } finally {
    learnerGateway.replaceContentGrants = original
  }
})

test('bulk grants undo together, preserve pending removals and stay isolated by learner', () => {
  const store = freshStore()
  store.currentStudent.permissions = [1, 2, 9]
  store.updateManyPermissions([1, 2, '2'], false, '英语')
  store.updateManyPermissions([2, 3], true, '英语')
  assert.deepEqual(store.currentStudent.removedArticleIds, [1])
  store.selectStudent(2)
  assert.equal(store.canUndoGrant, false)
  store.updateManyPermissions([8], true, '数学')
  store.selectStudent(1)
  assert.equal(store.undoGrant(), '英语')
  assert.deepEqual(store.currentPermissions, [9])
  assert.deepEqual(store.currentStudent.removedArticleIds, [1, 2])
  assert.equal(store.permissionDirty, true)
  store.undoGrant()
  assert.deepEqual(store.currentPermissions, [1, 2, 9])
  assert.deepEqual(store.currentStudent.removedArticleIds, [])
  assert.deepEqual(store.dirtyStudentIds, [2])
  assert.equal(store.canUndoGrant, false)
  store.selectStudent(2)
  assert.equal(store.undoGrant(), '数学')
  assert.equal(store.hasAnyUnsavedChanges, false)
})

test('undo cannot restore revoked subjects, no-op grants do not add a step', () => {
  const store = freshStore()
  store.currentStudent.subjects = ['数学', '英语']
  store.updateManyPermissions([3, 4], true, '数学')
  store.toggleSubject('数学', false, [3, 4])
  assert.equal(store.canUndoGrant, false)
  store.updateManyPermissions([6], true, '英语')
  store.updateManyPermissions([6], true, '英语')
  store.undoGrant()
  assert.deepEqual(store.currentPermissions, [])
  assert.deepEqual(store.currentStudent.removedArticleIds, [3, 4])
  assert.deepEqual(store.currentStudent.removedSubjects, ['数学'])
  assert.equal(store.canUndoGrant, false)
  assert.equal(store.permissionDirty, true)
})
