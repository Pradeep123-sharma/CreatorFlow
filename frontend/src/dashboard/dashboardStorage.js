const STORAGE_VERSION = 1

function getStorageKey(email) {
  return `influexa.dashboard.${encodeURIComponent(email)}`
}

function createEmptyWorkspace() {
  return {
    version: STORAGE_VERSION,
    automations: [],
    templates: [],
    activity: [],
  }
}

export function loadWorkspace(email) {
  const saved = window.localStorage.getItem(getStorageKey(email))
  if (!saved) {
    return createEmptyWorkspace()
  }

  try {
    const workspace = JSON.parse(saved)
    if (workspace.version !== STORAGE_VERSION) {
      return createEmptyWorkspace()
    }

    return {
      version: STORAGE_VERSION,
      automations: Array.isArray(workspace.automations)
        ? workspace.automations
        : [],
      templates: Array.isArray(workspace.templates) ? workspace.templates : [],
      activity: Array.isArray(workspace.activity) ? workspace.activity : [],
    }
  } catch {
    throw new Error(
      'Saved dashboard data could not be read. Clear this site’s local storage and reload.',
    )
  }
}

export function saveWorkspace(email, workspace) {
  window.localStorage.setItem(
    getStorageKey(email),
    JSON.stringify({ ...workspace, version: STORAGE_VERSION }),
  )
}
