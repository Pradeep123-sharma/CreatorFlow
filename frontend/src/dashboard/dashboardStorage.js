const STORAGE_VERSION = 2

function getStorageKey(email) {
  return `influexa.dashboard.${encodeURIComponent(email)}`
}

function createEmptyWorkspace() {
  return {
    version: STORAGE_VERSION,
    templates: [],
    onboarding: { dmSentObserved: false, dismissed: false },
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
      templates: Array.isArray(workspace.templates) ? workspace.templates : [],
      onboarding: {
        dmSentObserved: workspace.onboarding?.dmSentObserved === true,
        dismissed: workspace.onboarding?.dismissed === true,
      },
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
    JSON.stringify({
      version: STORAGE_VERSION,
      templates: Array.isArray(workspace.templates) ? workspace.templates : [],
      onboarding: {
        dmSentObserved: workspace.onboarding?.dmSentObserved === true,
        dismissed: workspace.onboarding?.dismissed === true,
      },
    }),
  )
}
