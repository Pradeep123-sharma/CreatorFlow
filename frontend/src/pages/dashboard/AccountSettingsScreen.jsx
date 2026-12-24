import { useCallback, useEffect, useState } from 'react'
import { CheckCircle2, KeyRound, Mail, Shield, Trash2, UserRound } from 'lucide-react'
import {
  changeAccountPassword,
  deleteAccount,
  getAccountProfile,
  getAccountSessions,
  logoutAllAccountSessions,
  requestEmailChange,
  revokeAccountSession,
  updateAccountProfile,
  ACCOUNT_PROFILE_UPDATED_EVENT,
} from '../../services/accountSettingsService'

const fieldClass = 'mt-1 w-full rounded-xl border border-zinc-300 bg-white px-3 py-2.5 text-sm text-zinc-950 outline-none focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/15'
const buttonClass = 'rounded-xl bg-zinc-950 px-4 py-2.5 text-sm font-bold text-white disabled:cursor-wait disabled:opacity-60'

function Notice({ message, error = false }) {
  if (!message) return null
  return (
    <p role={error ? 'alert' : 'status'} className={`mt-3 rounded-xl border px-3 py-2.5 text-sm ${error ? 'border-red-200 bg-red-50 text-red-800' : 'border-emerald-200 bg-emerald-50 text-emerald-900'}`}>
      {message}
    </p>
  )
}

function formatDate(value) {
  if (!value) return 'Not provided'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Not provided' : date.toLocaleString()
}

export function AccountSettingsScreen() {
  const [profile, setProfile] = useState(null)
  const [sessions, setSessions] = useState([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [profileName, setProfileName] = useState('')
  const [profileBusy, setProfileBusy] = useState(false)
  const [profileNotice, setProfileNotice] = useState('')
  const [profileError, setProfileError] = useState('')
  const [emailForm, setEmailForm] = useState({ newEmail: '', currentPassword: '' })
  const [emailBusy, setEmailBusy] = useState(false)
  const [emailNotice, setEmailNotice] = useState('')
  const [emailError, setEmailError] = useState('')
  const [passwordForm, setPasswordForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' })
  const [passwordBusy, setPasswordBusy] = useState(false)
  const [passwordError, setPasswordError] = useState('')
  const [sessionsBusy, setSessionsBusy] = useState(false)
  const [sessionError, setSessionError] = useState('')
  const [deleteForm, setDeleteForm] = useState({ currentPassword: '', confirmation: '' })
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState('')

  const loadAccountData = useCallback(async () => {
    setLoadError('')
    setLoading(true)
    try {
      const [profileResult, sessionResult] = await Promise.all([
        getAccountProfile(),
        getAccountSessions(),
      ])
      setProfile(profileResult)
      setProfileName(profileResult.fullName || '')
      setSessions(sessionResult)
    } catch (requestError) {
      setLoadError(requestError.message)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    let active = true
    Promise.resolve().then(() => {
      if (active) loadAccountData()
    })
    return () => { active = false }
  }, [loadAccountData])

  const saveProfile = async (event) => {
    event.preventDefault()
    setProfileBusy(true)
    setProfileError('')
    setProfileNotice('')
    try {
      const updatedProfile = await updateAccountProfile(profileName.trim())
      setProfile(updatedProfile)
      setProfileName(updatedProfile.fullName || '')
      window.dispatchEvent(new CustomEvent(ACCOUNT_PROFILE_UPDATED_EVENT, {
        detail: updatedProfile,
      }))
      setProfileNotice('Your profile has been updated.')
    } catch (requestError) {
      setProfileError(requestError.message)
    } finally {
      setProfileBusy(false)
    }
  }

  const submitEmailChange = async (event) => {
    event.preventDefault()
    setEmailBusy(true)
    setEmailError('')
    setEmailNotice('')
    try {
      const result = await requestEmailChange(emailForm.newEmail.trim(), emailForm.currentPassword)
      setEmailNotice(result.message || 'Check your new email address to verify the change.')
      setEmailForm({ newEmail: '', currentPassword: '' })
    } catch (requestError) {
      setEmailError(requestError.message)
    } finally {
      setEmailBusy(false)
    }
  }

  const submitPasswordChange = async (event) => {
    event.preventDefault()
    setPasswordError('')
    if (passwordForm.newPassword !== passwordForm.confirmPassword) {
      setPasswordError('New passwords do not match.')
      return
    }
    if (passwordForm.newPassword.length < 8) {
      setPasswordError('Use at least 8 characters for the new password.')
      return
    }
    if (new TextEncoder().encode(passwordForm.newPassword).length > 72) {
      setPasswordError('The new password must be 72 bytes or fewer.')
      return
    }
    setPasswordBusy(true)
    try {
      await changeAccountPassword(passwordForm.currentPassword, passwordForm.newPassword)
      setPasswordForm({ currentPassword: '', newPassword: '', confirmPassword: '' })
      window.location.replace('/login?notice=password-changed')
    } catch (requestError) {
      setPasswordError(requestError.message)
      setPasswordBusy(false)
    }
  }

  const refreshSessions = async () => {
    setSessionsBusy(true)
    setSessionError('')
    try {
      setSessions(await getAccountSessions())
    } catch (requestError) {
      setSessionError(requestError.message)
    } finally {
      setSessionsBusy(false)
    }
  }

  const revokeSession = async (session) => {
    const message = session.current
      ? 'This is your current session. Revoking it will sign you out. Continue?'
      : 'Revoke this session? The device will need to log in again.'
    if (!window.confirm(message)) return

    setSessionError('')
    try {
      await revokeAccountSession(session.id)
      if (session.current) {
        window.location.replace('/login')
        return
      }
      await refreshSessions()
    } catch (requestError) {
      setSessionError(requestError.message)
    }
  }

  const logoutAll = async () => {
    if (!window.confirm('Sign out all devices, including this one? You will need to log in again.')) return
    setSessionsBusy(true)
    setSessionError('')
    try {
      await logoutAllAccountSessions()
      window.location.replace('/login')
    } catch (requestError) {
      setSessionError(requestError.message)
      setSessionsBusy(false)
    }
  }

  const submitDeleteAccount = async (event) => {
    event.preventDefault()
    setDeleteError('')
    if (deleteForm.confirmation.trim() !== 'DELETE') {
      setDeleteError('Type DELETE exactly to confirm permanent account deletion.')
      return
    }
    if (!window.confirm('Permanently delete your account and disconnect its Instagram accounts? This cannot be undone.')) return

    setDeleteBusy(true)
    try {
      await deleteAccount(deleteForm.currentPassword, deleteForm.confirmation.trim())
      window.location.replace('/')
    } catch (requestError) {
      setDeleteError(requestError.message)
      setDeleteBusy(false)
    }
  }

  if (loading) {
    return <div role="status" className="rounded-2xl border border-zinc-200 bg-white p-12 text-center text-sm text-zinc-500">Loading account settings…</div>
  }
  if (loadError) {
    return <div role="alert" className="rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-800">{loadError}<button type="button" onClick={loadAccountData} className="ml-3 font-bold underline">Retry</button></div>
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header>
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">Account</p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">Account settings</h1>
        <p className="mt-3 text-sm text-zinc-600">Manage your profile, sign-in details, active sessions, and account access.</p>
      </header>

      <section className="rounded-2xl border border-zinc-200 bg-white p-5 sm:p-7">
        <div className="flex items-center gap-2"><UserRound className="h-5 w-5 text-emerald-800" /><h2 className="text-lg font-bold text-zinc-950">Profile</h2></div>
        <form onSubmit={saveProfile} className="mt-5 grid gap-4 sm:grid-cols-2">
          <label className="text-sm font-semibold text-zinc-800">Full name
            <input maxLength={120} value={profileName} onChange={(event) => setProfileName(event.target.value)} className={fieldClass} />
          </label>
          <div className="text-sm font-semibold text-zinc-800">Email
            <div className={`${fieldClass} flex items-center justify-between gap-2 font-normal`}>
              <span className="truncate">{profile.email}</span>
              <span className={`shrink-0 rounded-full px-2 py-1 text-[10px] font-bold ${profile.emailVerified ? 'bg-emerald-50 text-emerald-800' : 'bg-amber-50 text-amber-800'}`}>
                {profile.emailVerified ? 'Verified' : 'Not verified'}
              </span>
            </div>
            {profile.pendingEmail && <p className="mt-1 text-xs font-normal text-amber-800">Pending verification: {profile.pendingEmail}</p>}
          </div>
          <div className="text-sm font-semibold text-zinc-800">Account role<div className={`${fieldClass} font-normal`}>{profile.role || 'Not provided'}</div></div>
          <div className="text-sm font-semibold text-zinc-800">Member since<div className={`${fieldClass} font-normal`}>{formatDate(profile.createdAt)}</div></div>
          <div className="sm:col-span-2">
            <Notice message={profileError} error />
            <Notice message={profileNotice} />
            <button type="submit" disabled={profileBusy} className={`${buttonClass} mt-4`}>{profileBusy ? 'Saving…' : 'Save profile'}</button>
          </div>
        </form>
      </section>

      <section className="rounded-2xl border border-zinc-200 bg-white p-5 sm:p-7">
        <div className="flex items-center gap-2"><Mail className="h-5 w-5 text-emerald-800" /><h2 className="text-lg font-bold text-zinc-950">Change email</h2></div>
        <p className="mt-2 text-sm text-zinc-600">We’ll send a verification link to the new address. Your email changes only after you confirm it.</p>
        <form onSubmit={submitEmailChange} className="mt-5 grid gap-4 sm:grid-cols-2">
          <label className="text-sm font-semibold text-zinc-800">New email
            <input type="email" required maxLength={255} autoComplete="email" value={emailForm.newEmail} onChange={(event) => setEmailForm({ ...emailForm, newEmail: event.target.value })} className={fieldClass} />
          </label>
          <label className="text-sm font-semibold text-zinc-800">Current password
            <input type="password" required maxLength={72} autoComplete="current-password" value={emailForm.currentPassword} onChange={(event) => setEmailForm({ ...emailForm, currentPassword: event.target.value })} className={fieldClass} />
          </label>
          <div className="sm:col-span-2">
            <Notice message={emailError} error />
            <Notice message={emailNotice} />
            <button type="submit" disabled={emailBusy} className={`${buttonClass} mt-4`}>{emailBusy ? 'Requesting…' : 'Send verification link'}</button>
          </div>
        </form>
      </section>

      <section className="rounded-2xl border border-zinc-200 bg-white p-5 sm:p-7">
        <div className="flex items-center gap-2"><KeyRound className="h-5 w-5 text-emerald-800" /><h2 className="text-lg font-bold text-zinc-950">Change password</h2></div>
        <p className="mt-2 text-sm text-zinc-600">For your security, changing your password signs out all active sessions.</p>
        <form onSubmit={submitPasswordChange} className="mt-5 grid gap-4 sm:grid-cols-2">
          <label className="text-sm font-semibold text-zinc-800">Current password
            <input type="password" required maxLength={72} autoComplete="current-password" value={passwordForm.currentPassword} onChange={(event) => setPasswordForm({ ...passwordForm, currentPassword: event.target.value })} className={fieldClass} />
          </label>
          <span />
          <label className="text-sm font-semibold text-zinc-800">New password
            <input type="password" required minLength={8} maxLength={72} autoComplete="new-password" value={passwordForm.newPassword} onChange={(event) => setPasswordForm({ ...passwordForm, newPassword: event.target.value })} className={fieldClass} />
          </label>
          <label className="text-sm font-semibold text-zinc-800">Confirm new password
            <input type="password" required minLength={8} maxLength={72} autoComplete="new-password" value={passwordForm.confirmPassword} onChange={(event) => setPasswordForm({ ...passwordForm, confirmPassword: event.target.value })} className={fieldClass} />
          </label>
          <div className="sm:col-span-2">
            <Notice message={passwordError} error />
            <button type="submit" disabled={passwordBusy} className={`${buttonClass} mt-4`}>{passwordBusy ? 'Updating…' : 'Update password and sign out'}</button>
          </div>
        </form>
      </section>

      <section className="rounded-2xl border border-zinc-200 bg-white p-5 sm:p-7">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2"><Shield className="h-5 w-5 text-emerald-800" /><h2 className="text-lg font-bold text-zinc-950">Active sessions</h2></div>
          <div className="flex gap-2">
            <button type="button" disabled={sessionsBusy} onClick={refreshSessions} className="rounded-xl border border-zinc-300 px-3 py-2 text-xs font-bold text-zinc-700 disabled:opacity-50">{sessionsBusy ? 'Refreshing…' : 'Refresh'}</button>
            <button type="button" disabled={sessionsBusy} onClick={logoutAll} className="rounded-xl border border-red-200 px-3 py-2 text-xs font-bold text-red-700 disabled:opacity-50">Log out all devices</button>
          </div>
        </div>
        <Notice message={sessionError} error />
        {sessions.length === 0 ? <p className="mt-5 text-sm text-zinc-500">No active sessions were returned.</p> : (
          <ul className="mt-5 divide-y divide-zinc-100">
            {sessions.map((session) => (
              <li key={session.id} className="flex flex-col justify-between gap-3 py-4 sm:flex-row sm:items-center">
                <div>
                  <p className="flex flex-wrap items-center gap-2 text-sm font-semibold text-zinc-900">
                    {session.userAgent || 'Device details not provided'}
                    {session.current && <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-1 text-[10px] font-bold text-emerald-800"><CheckCircle2 className="h-3 w-3" />This device</span>}
                  </p>
                  <p className="mt-1 text-xs text-zinc-500">IP: {session.ipAddress || 'Not provided'} · Created: {formatDate(session.createdAt)} · Last active: {formatDate(session.lastActiveAt)}</p>
                </div>
                <button type="button" onClick={() => revokeSession(session)} className="self-start rounded-lg border border-red-200 px-3 py-2 text-xs font-bold text-red-700 sm:self-auto">Revoke</button>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="rounded-2xl border border-red-200 bg-red-50/60 p-5 sm:p-7">
        <div className="flex items-center gap-2"><Trash2 className="h-5 w-5 text-red-700" /><h2 className="text-lg font-bold text-red-950">Delete account</h2></div>
        <p className="mt-2 text-sm leading-6 text-red-900">This permanently deletes your account, disconnects Instagram accounts, ends active subscription access, and signs you out. Payment records are retained for billing compliance. This cannot be undone.</p>
        <form onSubmit={submitDeleteAccount} className="mt-5 grid gap-4 sm:grid-cols-2">
          <label className="text-sm font-semibold text-zinc-800">Current password
            <input type="password" required maxLength={72} autoComplete="current-password" value={deleteForm.currentPassword} onChange={(event) => setDeleteForm({ ...deleteForm, currentPassword: event.target.value })} className={fieldClass} />
          </label>
          <label className="text-sm font-semibold text-zinc-800">Type DELETE to confirm
            <input required maxLength={32} autoComplete="off" value={deleteForm.confirmation} onChange={(event) => setDeleteForm({ ...deleteForm, confirmation: event.target.value })} className={fieldClass} />
          </label>
          <div className="sm:col-span-2">
            <Notice message={deleteError} error />
            <button type="submit" disabled={deleteBusy || deleteForm.confirmation.trim() !== 'DELETE'} className="mt-4 rounded-xl bg-red-700 px-4 py-2.5 text-sm font-bold text-white disabled:cursor-not-allowed disabled:opacity-50">{deleteBusy ? 'Deleting…' : 'Permanently delete account'}</button>
          </div>
        </form>
      </section>
    </div>
  )
}
