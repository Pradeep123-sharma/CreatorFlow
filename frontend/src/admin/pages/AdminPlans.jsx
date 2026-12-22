import { useEffect, useState } from 'react'
import { Plus, Settings2, Trash2 } from 'lucide-react'
import {
  activateAdminPlan,
  clearDefaultAdminPlan,
  createAdminPlan,
  deactivateAdminPlan,
  deleteAdminPlan,
  getAdminPlans,
  publishAdminPlan,
  setDefaultAdminPlan,
  unpublishAdminPlan,
  updateAdminPlan,
  updateAdminPlanEntitlements,
} from '../../services/planService'
import { EmptyState, ErrorState, LoadingState, Modal, PageHeader, StatusBadge, Toast } from '../components/AdminPrimitives'

const entitlementKeys = [
  ['monthly_dm', 'INTEGER'], ['instagram_accounts', 'INTEGER'], ['automation_rules', 'INTEGER'],
  ['keyword_matching', 'BOOLEAN'], ['media_targeting', 'BOOLEAN'], ['follow_gate', 'BOOLEAN'],
  ['reply_variants', 'BOOLEAN'], ['public_replies', 'BOOLEAN'], ['dm_cards', 'BOOLEAN'],
]

function formatMoney(plan) {
  return new Intl.NumberFormat('en-IN', { style: 'currency', currency: plan.currency || 'INR' }).format(Number(plan.priceMinor || 0) / 100)
}

function canSetAsDefault(plan) {
  return plan.published
    && plan.active
    && !plan.enterprise
    && Number(plan.priceMinor) === 0
}

export function AdminPlans() {
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [modal, setModal] = useState({})
  const [submitting, setSubmitting] = useState(false)
  const [toast, setToast] = useState(null)
  const [form, setForm] = useState({
    code: '', name: '', description: '', priceMinor: 0, referencePriceMinor: '',
    currency: 'INR', billingInterval: 'MONTH', billingIntervalCount: 1,
    active: true, enterprise: false, badgeText: '', enterpriseLimits: '',
  })

  useEffect(() => {
    let active = true
    getAdminPlans()
      .then((result) => { if (active) setPlans(result) })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [revision])

  const openCreate = () => {
    setForm({
      code: '', name: '', description: '', priceMinor: 0, referencePriceMinor: '',
      currency: 'INR', billingInterval: 'MONTH', billingIntervalCount: 1,
      active: true, enterprise: false, badgeText: '', enterpriseLimits: '',
    })
    setModal({ type: 'create' })
  }
  const openEdit = (plan) => {
    setForm({
      code: plan.code || '', name: plan.name, description: plan.description || '',
      priceMinor: plan.priceMinor, referencePriceMinor: plan.referencePriceMinor ?? '',
      currency: plan.currency, billingInterval: plan.billingInterval,
      billingIntervalCount: plan.billingIntervalCount, active: plan.active,
      enterprise: plan.enterprise, badgeText: plan.badgeText || '',
      enterpriseLimits: plan.enterpriseLimits || '',
    })
    setModal({ type: 'edit', plan })
  }
  const openEntitlements = (plan) => {
    const definitions = new Map(entitlementKeys.map(([key, type]) => [key, { key, type }]))
    plan.entitlements?.forEach((entry) => definitions.set(entry.key, { key: entry.key, type: entry.type }))
    const values = Object.fromEntries([...definitions.values()].map(({ key, type }) => {
      const existing = plan.entitlements?.find((entry) => entry.key === key)
      return [key, type === 'BOOLEAN' ? Boolean(existing?.booleanValue) : existing?.numericValue ?? 0]
    }))
    setModal({ type: 'entitlements', plan, values, definitions: [...definitions.values()] })
  }

  const submit = async () => {
    if (modal.type === 'create' || modal.type === 'edit') {
      const codeIsValid = !form.code || /^[A-Z0-9_]{1,50}$/.test(form.code)
      if (!form.name.trim() || form.name.length > 100 || !codeIsValid
        || form.description.length > 2000 || form.badgeText.length > 50 || form.enterpriseLimits.length > 2000
        || !/^[A-Z]{3}$/.test(form.currency) || form.priceMinor === '' || form.billingIntervalCount === ''
        || !Number.isInteger(Number(form.priceMinor)) || Number(form.priceMinor) < 0
        || !Number.isInteger(Number(form.billingIntervalCount)) || Number(form.billingIntervalCount) < 1
        || (form.referencePriceMinor !== '' && (!Number.isInteger(Number(form.referencePriceMinor)) || Number(form.referencePriceMinor) < 0))) {
        setToast({ type: 'error', message: 'Check the plan name, code, price, currency, interval, and reference price.' })
        return
      }
    }
    setSubmitting(true)
    try {
      const payload = {
        ...form,
        code: form.code || null,
        priceMinor: Number(form.priceMinor),
        referencePriceMinor: form.referencePriceMinor === '' ? null : Number(form.referencePriceMinor),
        billingIntervalCount: Number(form.billingIntervalCount),
      }
      if (modal.type === 'create') await createAdminPlan(payload)
      if (modal.type === 'edit') await updateAdminPlan(modal.plan.id, payload)
      if (modal.type === 'entitlements') {
        await updateAdminPlanEntitlements(modal.plan.id, modal.definitions.map(({ key, type }) => type === 'BOOLEAN'
          ? { key, type, booleanValue: Boolean(modal.values[key]) }
          : { key, type, numericValue: Number(modal.values[key]) }))
      }
      setModal(null)
      setError('')
      setToast({ type: 'success', message: modal.type === 'create' ? 'Draft plan created.' : 'Plan updated.' })
      setRevision((value) => value + 1)
    } catch (requestError) {
      setToast({ type: 'error', message: requestError.message })
    } finally { setSubmitting(false) }
  }

  const runAction = async (action, plan) => {
    setSubmitting(true)
    try {
      if (action === 'publish') await publishAdminPlan(plan.id)
      if (action === 'unpublish') await unpublishAdminPlan(plan.id)
      if (action === 'activate') await activateAdminPlan(plan.id)
      if (action === 'deactivate') await deactivateAdminPlan(plan.id)
      if (action === 'default') await setDefaultAdminPlan(plan.id)
      if (action === 'clearDefault') await clearDefaultAdminPlan(plan.id)
      if (action === 'delete') await deleteAdminPlan(plan.id)
      setModal(null)
      setError('')
      setToast({ type: 'success', message: action === 'delete' ? 'Draft deleted.' : 'Plan updated.' })
      setRevision((value) => value + 1)
    } catch (requestError) {
      setToast({ type: 'error', message: requestError.message })
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="space-y-5">
      <PageHeader title="Plans & Pricing" description="Manage published plans, drafts, billing terms, and entitlements." action={<button type="button" onClick={openCreate} className="inline-flex items-center gap-2 rounded-xl bg-zinc-950 px-4 py-2.5 text-sm font-bold text-white"><Plus className="h-4 w-4" />Create draft</button>} />
      {loading ? <LoadingState /> : error ? <ErrorState message={error} onRetry={() => { setError(''); setLoading(true); setRevision((value) => value + 1) }} /> : (
        <section className="overflow-hidden rounded-2xl border border-zinc-200 bg-white">
          {plans.length === 0 ? <EmptyState title="No plans found" /> : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[1250px] text-left">
                <thead className="border-b border-zinc-200 bg-zinc-50 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Plan','Price','Billing','Visibility','Availability','Default','Actions'].map((label) => <th key={label} className="px-4 py-3">{label}</th>)}</tr></thead>
                <tbody className="divide-y divide-zinc-100">
                  {plans.map((plan) => (
                    <tr key={plan.id} className="text-sm text-zinc-700">
                      <td className="px-4 py-4"><p className="font-semibold text-zinc-950">{plan.name}</p><p className="mt-1 max-w-xs truncate text-xs text-zinc-500">{plan.description || 'No description'}</p></td>
                      <td className="px-4 py-4 font-semibold">{formatMoney(plan)}</td>
                      <td className="px-4 py-4">{plan.billingIntervalCount} {plan.billingInterval}</td>
                      <td className="px-4 py-4"><StatusBadge tone={plan.published ? 'success' : 'neutral'}>{plan.published ? 'Published' : 'Draft'}</StatusBadge></td>
                      <td className="px-4 py-4"><StatusBadge tone={plan.active ? 'success' : 'warning'}>{plan.active ? 'Active' : 'Inactive'}</StatusBadge></td>
                      <td className="px-4 py-4">{plan.defaultPlan
                        ? <button type="button" onClick={() => setModal({ type: 'confirm', action: 'clearDefault', plan })}><StatusBadge tone="info">Default · clear</StatusBadge></button>
                        : canSetAsDefault(plan)
                          ? <button type="button" onClick={() => setModal({ type: 'confirm', action: 'default', plan })} className="text-xs font-bold text-emerald-800 underline">Set default</button>
                          : <span
                              className="text-xs text-zinc-400"
                              title="Only published, active, non-enterprise, zero-price plans can be assigned as the default."
                            >
                              Free plan only
                            </span>}</td>
                      <td className="px-4 py-4">
                        <div className="flex flex-wrap gap-1.5">
                          {!plan.published && <button type="button" onClick={() => openEdit(plan)} className="rounded-lg border border-zinc-200 p-2" title="Edit metadata"><Settings2 className="h-4 w-4" /></button>}
                          {!plan.published && <button type="button" onClick={() => openEntitlements(plan)} className="rounded-lg border border-zinc-200 px-2 py-1 text-xs font-bold">Entitlements</button>}
                          {plan.published
                            ? <button type="button" onClick={() => setModal({ type: 'confirm', action: 'unpublish', plan })} className="rounded-lg border border-amber-200 px-2 py-1 text-xs font-bold text-amber-800">Unpublish</button>
                            : <button type="button" onClick={() => setModal({ type: 'confirm', action: 'publish', plan })} className="rounded-lg border border-emerald-200 px-2 py-1 text-xs font-bold text-emerald-800">Publish</button>}
                          {plan.active
                            ? <button type="button" onClick={() => setModal({ type: 'confirm', action: 'deactivate', plan })} className="rounded-lg border border-amber-200 px-2 py-1 text-xs font-bold text-amber-800">Deactivate</button>
                            : <button type="button" onClick={() => setModal({ type: 'confirm', action: 'activate', plan })} className="rounded-lg border border-emerald-200 px-2 py-1 text-xs font-bold text-emerald-800">Activate</button>}
                          {!plan.published && <button type="button" onClick={() => setModal({ type: 'confirm', action: 'delete', plan })} className="rounded-lg border border-red-200 p-2 text-red-700" title="Delete draft"><Trash2 className="h-4 w-4" /></button>}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      <Modal open={modal?.type === 'create' || modal?.type === 'edit'} title={modal?.type === 'create' ? 'Create draft plan' : `Edit ${modal?.plan?.name}`} onClose={() => !submitting && setModal(null)} footer={<><button type="button" disabled={submitting} onClick={() => setModal(null)} className="rounded-lg border border-zinc-200 px-4 py-2 text-sm font-semibold">Cancel</button><button type="button" disabled={submitting} onClick={submit} className="rounded-lg bg-zinc-950 px-4 py-2 text-sm font-bold text-white">{submitting ? 'Saving…' : 'Save draft'}</button></>}>
        <div className="space-y-3">
          <label className="block text-sm font-semibold">Plan code<input value={form.code} maxLength={50} onChange={(event) => setForm({ ...form, code: event.target.value.toUpperCase() })} placeholder="Optional, e.g. CREATOR_MONTHLY" className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2 font-normal" /></label>
          <label className="block text-sm font-semibold">Name<input required maxLength={100} value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2 font-normal" /></label>
          <label className="block text-sm font-semibold">Description<textarea maxLength={2000} value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} rows="3" className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2 font-normal" /></label>
          <div className="grid grid-cols-2 gap-3">
            <label className="text-sm font-semibold">Price in minor units<input type="number" min="0" step="1" value={form.priceMinor} onChange={(event) => setForm({ ...form, priceMinor: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2" /></label>
            <label className="text-sm font-semibold">Reference price<input type="number" min="0" step="1" value={form.referencePriceMinor} onChange={(event) => setForm({ ...form, referencePriceMinor: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2" /></label>
            <label className="text-sm font-semibold">Currency<input value={form.currency} maxLength="3" onChange={(event) => setForm({ ...form, currency: event.target.value.toUpperCase() })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2" /></label>
            <label className="text-sm font-semibold">Billing interval<select value={form.billingInterval} onChange={(event) => setForm({ ...form, billingInterval: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2"><option>DAY</option><option>WEEK</option><option>MONTH</option><option>QUARTERLY</option><option>YEAR</option></select><span className="mt-1 block text-xs font-normal text-zinc-500">The interval and count control the actual subscription term (for example, quarterly = 3 MONTH).</span></label>
            <label className="text-sm font-semibold">Interval count<input type="number" min="1" step="1" value={form.billingIntervalCount} onChange={(event) => setForm({ ...form, billingIntervalCount: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2" /></label>
            <label className="text-sm font-semibold">Badge text<input maxLength={50} value={form.badgeText} onChange={(event) => setForm({ ...form, badgeText: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2" /></label>
          </div>
          <label className="flex items-center gap-2 text-sm font-semibold"><input type="checkbox" checked={form.active} onChange={(event) => setForm({ ...form, active: event.target.checked })} />Active / available for use</label>
          <label className="flex items-center gap-2 text-sm font-semibold"><input type="checkbox" checked={form.enterprise} onChange={(event) => setForm({ ...form, enterprise: event.target.checked })} />Enterprise plan</label>
          <label className="block text-sm font-semibold">Enterprise limits<textarea maxLength={2000} value={form.enterpriseLimits} onChange={(event) => setForm({ ...form, enterpriseLimits: event.target.value })} rows="2" className="mt-1 w-full rounded-lg border border-zinc-200 px-3 py-2 font-normal" /></label>
        </div>
      </Modal>

      <Modal open={modal?.type === 'entitlements'} title={`Entitlements: ${modal?.plan?.name}`} onClose={() => !submitting && setModal(null)} footer={<><button type="button" disabled={submitting} onClick={() => setModal(null)} className="rounded-lg border border-zinc-200 px-4 py-2 text-sm font-semibold">Cancel</button><button type="button" disabled={submitting} onClick={submit} className="rounded-lg bg-zinc-950 px-4 py-2 text-sm font-bold text-white">{submitting ? 'Saving…' : 'Replace entitlements'}</button></>}>
        <div className="grid gap-3 sm:grid-cols-2">
          {modal?.definitions?.map(({ key, type }) => (
            <label key={key} className="block rounded-lg border border-zinc-200 p-3 text-sm font-semibold">
              {key}
              {type === 'BOOLEAN'
                ? <select value={String(modal?.values?.[key] ?? '')} onChange={(event) => setModal({ ...modal, values: { ...modal?.values, [key]: event.target?.value === 'true' } })} className="mt-2 w-full rounded-lg border border-zinc-200 px-2 py-2"><option value="true">true</option><option value="false">false</option></select>
                : <input type="number" min="0" value={modal?.values?.[key] ?? 0} onChange={(event) => setModal({ ...modal, values: { ...modal?.values, [key]: Number(event.target?.value) } })} className="mt-2 w-full rounded-lg border border-zinc-200 px-2 py-2" />}
            </label>
          ))}
        </div>
      </Modal>

      <Modal open={modal?.type === 'confirm'} title={`${({ publish: 'Publish', unpublish: 'Unpublish', activate: 'Activate', deactivate: 'Deactivate', default: 'Set as default', clearDefault: 'Clear default status for', delete: 'Delete' })[modal?.action] || 'Update'} ${modal?.plan?.name}?`} onClose={() => !submitting && setModal(null)} footer={<><button type="button" disabled={submitting} onClick={() => setModal(null)} className="rounded-lg border border-zinc-200 px-4 py-2 text-sm font-semibold">Cancel</button><button type="button" disabled={submitting} onClick={() => runAction(modal.action, modal.plan)} className="rounded-lg bg-zinc-950 px-4 py-2 text-sm font-bold text-white">{submitting ? 'Updating…' : 'Confirm'}</button></>}>
        <p className="text-sm text-zinc-600">{modal?.action === 'delete'
          ? 'Only an eligible unpublished draft can be deleted. This cannot be undone.'
          : modal?.action === 'publish' || modal?.action === 'unpublish'
            ? 'This changes public visibility. It does not change whether the plan is active for use.'
            : modal?.action === 'activate' || modal?.action === 'deactivate'
              ? 'This changes whether the plan is available for use. It does not change public visibility.'
              : modal?.action === 'default' || modal?.action === 'clearDefault'
                ? 'This changes which plan is marked as the default. The backend will validate whether this plan is eligible.'
                : 'Confirm this plan change.'}</p>
      </Modal>
      <Toast toast={toast} onClose={() => setToast(null)} />
    </div>
  )
}
