export const PENDING_PLAYBOOK_STORAGE_KEY = 'creatorflow.pendingPlaybookTemplate'

export function getPendingPlaybookId() {
  return window.localStorage.getItem(PENDING_PLAYBOOK_STORAGE_KEY)
}

export function setPendingPlaybookId(id) {
  window.localStorage.setItem(PENDING_PLAYBOOK_STORAGE_KEY, id)
}

export function clearPendingPlaybook() {
  window.localStorage.removeItem(PENDING_PLAYBOOK_STORAGE_KEY)
}
