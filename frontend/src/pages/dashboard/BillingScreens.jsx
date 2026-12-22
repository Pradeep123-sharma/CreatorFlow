import { useEffect, useMemo, useState } from 'react'
import {
  AlertTriangle,
  Check,
  Clock3,
  CreditCard,
  Download,
  ExternalLink,
  RefreshCw,
  X,
} from 'lucide-react'
import { getPublishedPlans } from '../../services/planService'
import { formatPlanBillingTerm, getPlanForOption, planMatchesBillingOption, planOptions } from '../../data/planCatalog'
import {
  cancelPendingCheckout,
  createCheckout,
  getPaymentHistory,
  getPaymentStatus,
  getPendingCheckout,
} from '../../services/paymentService'
import { getMySubscription, getMySubscriptionUsage } from '../../services/subscriptionService'
import {
  downloadPaymentReceipt,
} from '../../services/receiptService'

function formatMoney(amountMinor, currency = 'INR') {
  const amount = Number(amountMinor || 0) / 100
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency,
    maximumFractionDigits: 2,
  }).format(amount)
}

function formatDate(value) {
  if (!value) return 'Not available'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Not available' : date.toLocaleString('en-IN')
}

function remainingDays(expiresAt) {
  if (!expiresAt) return null
  return Math.max(0, Math.ceil((new Date(expiresAt).getTime() - Date.now()) / 86400000))
}

export function PlansPricingScreen({ user }) {
  const [plans, setPlans] = useState([])
  const [selected, setSelected] = useState('YEAR')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [checkoutError, setCheckoutError] = useState('')
  const [pendingError, setPendingError] = useState('')
  const [pendingRevision, setPendingRevision] = useState(0)
  const [checkout, setCheckout] = useState(null)
  const [isCheckingOut, setIsCheckingOut] = useState(false)
  const [isCancelling, setIsCancelling] = useState(false)
  const [verifiedSubscription, setVerifiedSubscription] = useState(null)
  const [checkoutDetails, setCheckoutDetails] = useState({
    firstName: user?.fullName?.trim().split(/\s+/)[0] || '',
    phone: '',
  })

  const loadPlans = async () => {
    setError('')
    setLoading(true)
    try {
      setPlans(await getPublishedPlans())
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    let active = true
    getPublishedPlans()
      .then((result) => { if (active) setPlans(result) })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  useEffect(() => {
    let active = true
    getPendingCheckout()
      .then((payment) => { if (active && payment) setCheckout(payment) })
      .catch((requestError) => { if (active) setPendingError(requestError.message) })
    return () => { active = false }
  }, [pendingRevision])

  const options = useMemo(() => planOptions.map((option) => ({
    id: option.id.toUpperCase(),
    label: option.label,
    months: option.months,
    plan: getPlanForOption(plans, option),
  })), [plans])
  const selectedOption = options.find((option) => option.id === selected)
  const selectedPlan = selectedOption?.plan
  const descriptionItems = selectedPlan?.description
    ?.split(/\r?\n/)
    .map((item) => item.trim())
    .filter(Boolean) || []

  const startCheckout = async (plan, phone) => {
    if (!plan || isCheckingOut) return
    setIsCheckingOut(true)
    setCheckoutError('')
    try {
      const payment = await createCheckout({
        planId: plan.id,
        firstName: checkoutDetails.firstName.trim(),
        phone,
      })
      setCheckout(payment)
      if (payment.checkoutUrl && payment.checkoutFields) {
        const form = document.createElement('form')
        form.method = 'POST'
        form.action = payment.checkoutUrl
        Object.entries(payment.checkoutFields).forEach(([name, value]) => {
          const input = document.createElement('input')
          input.type = 'hidden'
          input.name = name
          input.value = value
          form.appendChild(input)
        })
        document.body.appendChild(form)
        form.submit()
      } else {
        setIsCheckingOut(false)
      }
    } catch (requestError) {
      setCheckoutError(requestError.message)
      setIsCheckingOut(false)
    }
  }

  const verifyPayment = async () => {
    if (!checkout?.merchantTransactionId) return
    setIsCheckingOut(true)
    setCheckoutError('')
    try {
      const payment = await getPaymentStatus(checkout.merchantTransactionId)
      setCheckout(payment)
      if (payment.status === 'SUCCEEDED') {
        const subscription = await getMySubscription()
        setVerifiedSubscription(subscription)
      }
    } catch (requestError) {
      setCheckoutError(requestError.message)
    } finally {
      setIsCheckingOut(false)
    }
  }

  const cancelCheckout = async () => {
    if (!checkout?.merchantTransactionId || isCancelling) return
    if (!checkout.cancellable) return
    if (!window.confirm('Cancel this pending payment?')) return
    setIsCancelling(true)
    try {
      setCheckout(await cancelPendingCheckout(checkout.merchantTransactionId))
    } catch (requestError) {
      setCheckoutError(requestError.message)
      if (requestError.status === 409) {
        try {
          setCheckout(await getPaymentStatus(checkout.merchantTransactionId))
        } catch (refreshError) {
          setCheckoutError(`${requestError.message} Payment status could not be refreshed: ${refreshError.message}`)
        }
      }
    } finally {
      setIsCancelling(false)
    }
  }

  const submitCheckout = (event) => {
    event.preventDefault()
    const phone = checkoutDetails.phone.replace(/[\s()-]/g, '')
    if (!/^\+?[0-9]{7,15}$/.test(phone)) {
      setCheckoutError('Enter a valid phone number with 7–15 digits. Spaces, hyphens, and parentheses are allowed.')
      return
    }
    if (!selectedPlan || !selectedOption || !planMatchesBillingOption(selectedPlan, {
      id: selectedOption.id.toLowerCase(),
      months: selectedOption.months,
    })) {
      setCheckoutError('This plan’s configured billing term does not match the selected billing option. Please contact an administrator before checkout.')
      return
    }
    startCheckout(selectedPlan, phone)
  }

  if (loading) return <div className="rounded-2xl border border-zinc-200 bg-white p-12 text-center text-sm text-zinc-500">Loading plans…</div>

  return (
    <div className="space-y-8">
      <div>
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">Plans & Pricing</p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">Simple plans for creators</h1>
        <p className="mt-3 text-sm text-zinc-600">Choose the billing term that works for you.</p>
      </div>

      {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error} <button type="button" onClick={loadPlans} className="ml-2 font-bold underline">Retry</button></div>}
      {checkoutError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{checkoutError}</div>}
      {pendingError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">Could not load pending checkout: {pendingError}<button type="button" onClick={() => { setPendingError(''); setPendingRevision((value) => value + 1) }} className="ml-2 font-bold underline">Retry</button></div>}

      {checkout && (
        <div className="rounded-2xl border border-zinc-200 bg-white p-5 shadow-sm">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div>
              <p className="text-xs font-bold uppercase tracking-wider text-zinc-500">Current checkout</p>
              <p className="mt-1 font-semibold text-zinc-950">{checkout.planName}</p>
              <p className="mt-1 text-sm text-zinc-600">{checkout.status} · {formatMoney(checkout.amountMinor, checkout.currencySnapshot || checkout.currency)}</p>
              <p className="mt-1 font-mono text-xs text-zinc-500">{checkout.merchantTransactionId}</p>
            </div>
            {checkout.status === 'SUCCEEDED' && (
              <div className="flex flex-wrap gap-2">
                <button type="button" onClick={() => downloadPaymentReceipt(checkout, { name: user?.name, email: user?.email }, verifiedSubscription)} className="inline-flex items-center gap-2 rounded-xl bg-zinc-900 px-4 py-2.5 text-sm font-semibold text-white"><Download className="h-4 w-4" />Download receipt</button>
              </div>
            )}
          </div>
          {checkout.status === 'PENDING' || checkout.status === 'CREATED' ? (
            <div className="mt-4 flex flex-wrap gap-2">
              <button type="button" onClick={verifyPayment} disabled={isCheckingOut} className="inline-flex items-center gap-2 rounded-xl border border-zinc-300 px-4 py-2 text-sm font-semibold"><RefreshCw className={`h-4 w-4 ${isCheckingOut ? 'animate-spin' : ''}`} />Verify payment</button>
              {checkout.cancellable && <button type="button" onClick={cancelCheckout} disabled={isCancelling} className="inline-flex items-center gap-2 rounded-xl border border-red-200 px-4 py-2 text-sm font-semibold text-red-700"><X className="h-4 w-4" />{isCancelling ? 'Cancelling…' : 'Cancel pending'}</button>}
            </div>
          ) : null}
          {checkout.status === 'SUCCEEDED' && <p className="mt-4 text-sm font-semibold text-emerald-700">Payment successful. The receipt is available below and in Payment History.</p>}
          {['FAILED', 'CANCELLED'].includes(checkout.status) && <p className="mt-4 text-sm font-semibold text-red-700">Payment {checkout.status.toLowerCase()}. You can retry with a plan below.</p>}
        </div>
      )}

      <div className="grid gap-4 md:grid-cols-3">
        {options.map((option) => {
          const active = selected === option.id
          return (
            <button
              type="button"
              key={option.id}
              onClick={() => setSelected(option.id)}
              className={`relative rounded-2xl border p-5 text-left transition ${active ? 'border-emerald-600 bg-white shadow-[0_16px_40px_rgba(16,185,129,.10)]' : 'border-zinc-200 bg-white/80 hover:border-zinc-300'}`}
            >
              <p className="text-sm font-bold text-zinc-900">{option.label}</p>
              <div className="mt-5 flex items-end gap-2">
                <span className="font-editorial text-4xl text-zinc-950">{option.plan ? formatMoney(option.plan.priceMinor, option.plan.currency).replace(/\.00$/, '') : 'Unavailable'}</span>
              </div>
              <p className="mt-2 text-xs font-medium text-zinc-600">{option.plan ? formatPlanBillingTerm(option.plan) : 'This billing option is not currently offered.'}</p>
              {option.plan && !planMatchesBillingOption(option.plan, { id: option.id.toLowerCase(), months: option.months }) && <p className="mt-2 text-xs font-medium text-amber-800">Billing term does not match</p>}
              {option.plan?.referencePriceMinor > option.plan?.priceMinor && <p className="mt-2 text-xs text-zinc-500">Reference price: {formatMoney(option.plan.referencePriceMinor, option.plan.currency)}</p>}
              <span className={`mt-5 flex h-5 w-5 items-center justify-center rounded-full border ${active ? 'border-emerald-700 bg-emerald-700 text-white' : 'border-zinc-300'}`}>{active && <Check className="h-3 w-3" />}</span>
            </button>
          )
        })}
      </div>

      <section className="rounded-3xl border border-emerald-200 bg-white p-6 shadow-sm sm:p-8">
        <div className="grid gap-8 lg:grid-cols-[1fr_340px]">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">Plan description</p>
            <h2 className="mt-2 font-editorial text-3xl text-zinc-950">{selectedPlan?.name || 'Select an available plan'}</h2>
            {selectedPlan && selectedOption && !planMatchesBillingOption(selectedPlan, { id: selectedOption.id.toLowerCase(), months: selectedOption.months }) && (
              <p role="alert" className="mt-3 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5 text-sm leading-5 text-amber-900">
                This plan is named {selectedOption.label}, but is configured to bill for {formatPlanBillingTerm(selectedPlan)}. An administrator must correct its billing term before checkout.
              </p>
            )}
            <ul className="mt-6 space-y-2">
              {(descriptionItems.length
                ? descriptionItems
                : ['No description provided for this plan.']
              ).map((item, index) => (
                <li key={`${index}-${item}`} className="flex items-start gap-2.5 text-sm leading-6 text-zinc-700">
                  <Check className="mt-1 h-4 w-4 shrink-0 text-emerald-700" />
                  <span>{item}</span>
                </li>
              ))}
            </ul>
          </div>
          <div className="rounded-2xl bg-[#FAF9F6] p-5">
            <p className="text-sm font-semibold text-zinc-800">{selectedOption?.label}</p>
            <p className="mt-2 font-editorial text-4xl text-zinc-950">{selectedPlan ? formatMoney(selectedPlan.priceMinor, selectedPlan.currency) : 'Unavailable'}</p>
            <form onSubmit={submitCheckout} className="mt-5 space-y-3">
              <label className="block text-xs font-semibold text-zinc-700">First name
                <input required maxLength={60} autoComplete="given-name" value={checkoutDetails.firstName} onChange={(event) => setCheckoutDetails({ ...checkoutDetails, firstName: event.target.value })} className="mt-1 w-full rounded-lg border border-zinc-300 bg-white px-3 py-2.5 text-sm" />
              </label>
              <label className="block text-xs font-semibold text-zinc-700">Phone number
                <input required type="tel" inputMode="tel" maxLength={20} autoComplete="tel" value={checkoutDetails.phone} onChange={(event) => { setCheckoutDetails({ ...checkoutDetails, phone: event.target.value }); setCheckoutError('') }} className="mt-1 w-full rounded-lg border border-zinc-300 bg-white px-3 py-2.5 text-sm" />
                <span className="mt-1 block font-normal text-zinc-500">Use 7–15 digits. Spaces, hyphens, and parentheses are okay.</span>
              </label>
              <button
                type="submit"
                disabled={!selectedPlan || isCheckingOut || !selectedOption || !planMatchesBillingOption(selectedPlan, { id: selectedOption.id.toLowerCase(), months: selectedOption.months })}
                className="w-full rounded-xl bg-zinc-950 px-4 py-3 text-sm font-bold text-white disabled:cursor-not-allowed disabled:opacity-50"
              >
                {isCheckingOut ? 'Starting checkout…' : selectedPlan && selectedOption && !planMatchesBillingOption(selectedPlan, { id: selectedOption.id.toLowerCase(), months: selectedOption.months }) ? 'Fix billing term to continue' : `Choose ${selectedPlan?.name || 'plan'}`}
              </button>
            </form>
            <p className="mt-3 text-center text-xs text-zinc-500">Plan selection does not start a subscription.</p>
          </div>
        </div>
      </section>

      <section className="rounded-3xl border border-zinc-200 bg-white p-6 sm:p-8">
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-zinc-500">Agency / Enterprise</p>
        <div className="mt-3 flex flex-col justify-between gap-6 md:flex-row md:items-end">
          <div>
            <h2 className="font-editorial text-3xl text-zinc-950">Custom Pricing</h2>
            <ul className="mt-5 grid gap-2 text-sm text-zinc-700 sm:grid-cols-2">
              {['Multi-account management', 'Team access', 'Priority support', 'Custom limits'].map((feature) => <li key={feature} className="flex gap-2"><Check className="h-4 w-4 text-emerald-700" />{feature}</li>)}
            </ul>
          </div>
          <a href="mailto:contact@influencenexus.in" className="inline-flex items-center justify-center gap-2 rounded-xl bg-zinc-950 px-5 py-3 text-sm font-bold text-white">Contact Sales <ExternalLink className="h-4 w-4" /></a>
        </div>
      </section>
    </div>
  )
}

export function MySubscriptionScreen({ onNavigate }) {
  const [subscription, setSubscription] = useState(null)
  const [usage, setUsage] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    Promise.all([getMySubscription(), getMySubscriptionUsage()])
      .then(([subscriptionResult, usageResult]) => {
        if (!active) return
        setSubscription(subscriptionResult)
        setUsage(usageResult)
      })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  if (loading) return <div className="rounded-2xl border border-zinc-200 bg-white p-12 text-center text-sm text-zinc-500">Loading subscription…</div>

  const active = subscription?.status === 'AVAILABLE' && subscription.subscription

  return (
    <div className="space-y-6">
      <div>
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">Subscription</p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">My Subscription</h1>
      </div>
      {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">{error}</div>}

      {!active ? (
        <section className="rounded-3xl border border-zinc-200 bg-white px-6 py-16 text-center shadow-sm">
          <CreditCard className="mx-auto h-10 w-10 text-zinc-300" />
          <h2 className="mt-4 font-editorial text-3xl text-zinc-950">No active subscription</h2>
          <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-zinc-600">
            Explore the Creator plans and purchase a new subscription manually when you are ready.
          </p>
          <button type="button" onClick={() => onNavigate('plans')} className="mt-6 rounded-xl bg-zinc-950 px-5 py-3 text-sm font-bold text-white">Explore plans</button>
        </section>
      ) : (
        <section className="rounded-3xl border border-emerald-200 bg-white p-6 shadow-sm sm:p-8">
          <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-start">
            <div>
              <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">Active plan</p>
              <h2 className="mt-2 font-editorial text-4xl text-zinc-950">{subscription.subscription.planName}</h2>
              <span className="mt-3 inline-flex rounded-full border border-emerald-200 bg-emerald-50 px-3 py-1 text-xs font-bold text-emerald-800">{subscription.subscription.status}</span>
            </div>
            <div className="text-left sm:text-right">
              <p className="font-editorial text-3xl text-zinc-950">{formatMoney(subscription.subscription.priceMinor, subscription.subscription.currency)}</p>
              <p className="mt-1 text-xs text-zinc-500">{subscription.subscription.billingIntervalCount} {subscription.subscription.billingInterval.toLowerCase()}</p>
            </div>
          </div>
          <dl className="mt-8 grid gap-4 border-t border-zinc-200 pt-6 sm:grid-cols-2 lg:grid-cols-4">
            <div><dt className="text-xs font-semibold text-zinc-500">Started</dt><dd className="mt-1 text-sm font-semibold text-zinc-900">{formatDate(subscription.subscription.startsAt)}</dd></div>
            <div><dt className="text-xs font-semibold text-zinc-500">Expires</dt><dd className="mt-1 text-sm font-semibold text-zinc-900">{formatDate(subscription.subscription.expiresAt)}</dd></div>
            <div><dt className="text-xs font-semibold text-zinc-500">Billing interval</dt><dd className="mt-1 text-sm font-semibold text-zinc-900">{subscription.subscription.billingIntervalCount} {subscription.subscription.billingInterval}</dd></div>
            <div><dt className="text-xs font-semibold text-zinc-500">Subscription ID</dt><dd className="mt-1 text-sm font-semibold text-zinc-900">#{subscription.subscription.id}</dd></div>
          </dl>
          <div className="mt-6 border-t border-zinc-200 pt-6">
            <p className="text-xs font-bold uppercase tracking-[0.16em] text-zinc-500">Entitlements</p>
            {subscription.entitlements?.length ? (
              <ul className="mt-3 grid gap-2 sm:grid-cols-2">
                {subscription.entitlements.map((entry) => (
                  <li key={entry.key} className="rounded-xl border border-zinc-200 bg-[#FAF9F6] px-3 py-2 text-sm text-zinc-700">
                    <span className="font-semibold">{entry.key}</span>
                    <span className="float-right text-zinc-500">{entry.type === 'BOOLEAN' ? String(entry.booleanValue) : entry.numericValue}</span>
                  </li>
                ))}
              </ul>
            ) : <p className="mt-3 text-sm text-zinc-500">No entitlement details were returned.</p>}
          </div>
        </section>
      )}

      <section className="rounded-2xl border border-zinc-200 bg-white p-5">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.16em] text-zinc-500">Monthly usage</p>
            <h2 className="mt-1 text-lg font-bold text-zinc-950">{usage?.usageMonth || 'Current month'}</h2>
          </div>
          {usage?.status === 'AVAILABLE' && <Clock3 className="h-5 w-5 text-zinc-400" />}
        </div>
        {usage?.status === 'AVAILABLE' ? (
          <div className="mt-5 grid grid-cols-2 gap-3 sm:grid-cols-4">
            {[['Limit', usage.limit], ['Used', usage.used], ['Reserved', usage.reserved], ['Remaining', usage.remaining]].map(([label, value]) => (
              <div key={label} className="rounded-xl border border-zinc-200 px-3 py-3"><p className="text-xs text-zinc-500">{label}</p><p className="mt-1 text-lg font-bold text-zinc-950">{value ?? 0}</p></div>
            ))}
          </div>
        ) : (
          <p className="mt-4 text-sm text-zinc-600">{usage?.status === 'NO_ACTIVE_SUBSCRIPTION' ? 'Usage is unavailable without an active subscription.' : usage?.status === 'MISSING_ENTITLEMENT' ? 'The monthly DM entitlement is missing.' : usage?.status === 'TYPE_MISMATCH' ? 'The monthly DM entitlement is not numeric.' : 'Usage information is unavailable.'}</p>
        )}
      </section>
    </div>
  )
}

export function PaymentHistoryScreen({ user }) {
  const [history, setHistory] = useState({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0, first: true, last: true })
  const [page, setPage] = useState(0)
  const [historyRevision, setHistoryRevision] = useState(0)
  const [busyTransactionId, setBusyTransactionId] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    getPaymentHistory({ page, size: 10 })
      .then((result) => {
        if (!Array.isArray(result.content)) {
          throw new Error('The payment history response did not contain a payment list.')
        }
        if (active) setHistory(result)
      })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [page, historyRevision])

  const updatePaymentStatus = async (payment) => {
    setBusyTransactionId(payment.merchantTransactionId)
    setError('')
    try {
      const updatedPayment = await getPaymentStatus(payment.merchantTransactionId)
      setHistory((current) => ({
        ...current,
        content: current.content.map((item) => item.merchantTransactionId === updatedPayment.merchantTransactionId ? updatedPayment : item),
      }))
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setBusyTransactionId('')
    }
  }

  const cancelPayment = async (payment) => {
    if (!payment.cancellable || busyTransactionId) return
    if (!window.confirm('Cancel this pending payment?')) return
    setBusyTransactionId(payment.merchantTransactionId)
    setError('')
    try {
      const updatedPayment = await cancelPendingCheckout(payment.merchantTransactionId)
      setHistory((current) => ({
        ...current,
        content: current.content.map((item) => item.merchantTransactionId === updatedPayment.merchantTransactionId ? updatedPayment : item),
      }))
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setBusyTransactionId('')
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">Billing</p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">Payment History</h1>
      </div>
      {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">{error}<button type="button" onClick={() => { setError(''); setLoading(true); setHistoryRevision((value) => value + 1) }} className="ml-2 font-bold underline">Retry</button></div>}
      {loading ? (
        <div role="status" className="rounded-2xl border border-zinc-200 bg-white p-12 text-center text-sm text-zinc-500">Loading payment history…</div>
      ) : error && history.content.length === 0 ? null
      : history.content.length === 0 ? (
        <section className="rounded-2xl border border-zinc-200 bg-white px-5 py-16 text-center"><CreditCard className="mx-auto h-8 w-8 text-zinc-300" /><h2 className="mt-3 font-semibold text-zinc-900">No payments found</h2><p className="mt-1 text-sm text-zinc-500">Your transactions will appear here when available.</p></section>
      ) : (
        <div className="overflow-hidden rounded-2xl border border-zinc-200 bg-white">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[900px] text-left">
              <thead className="border-b border-zinc-200 bg-zinc-50 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Transaction','Plan','Amount','Provider','Status','Payment date','Receipt / actions'].map((label) => <th key={label} className="px-4 py-3">{label}</th>)}</tr></thead>
              <tbody className="divide-y divide-zinc-100">
                {history.content.map((payment) => (
                  <tr key={payment.merchantTransactionId} className="text-sm text-zinc-700">
                    <td className="px-4 py-3 font-mono text-xs">{payment.merchantTransactionId}</td>
                    <td className="px-4 py-3 font-semibold text-zinc-900">{payment.planName || 'Not provided'}</td>
                    <td className="px-4 py-3">{formatMoney(payment.amountMinor, payment.currencySnapshot || payment.currency)}</td>
                    <td className="px-4 py-3">{payment.provider || 'Not provided'}</td>
                    <td className="px-4 py-3"><span className={`rounded-full border px-2 py-1 text-xs font-bold ${payment.status === 'SUCCEEDED' ? 'border-emerald-200 bg-emerald-50 text-emerald-800' : ['FAILED', 'CANCELLED', 'EXPIRED'].includes(payment.status) ? 'border-red-200 bg-red-50 text-red-800' : 'border-amber-200 bg-amber-50 text-amber-800'}`}>{payment.status}</span></td>
                    <td className="px-4 py-3 text-xs">{formatDate(payment.completedAt || payment.createdAt)}</td>
                    <td className="px-4 py-3">
                      {payment.status === 'SUCCEEDED' ? (
                        <div>
                          {payment.receiptNumber && <p className="mb-1 text-xs text-zinc-500">Receipt {payment.receiptNumber}</p>}
                          <button type="button" onClick={() => downloadPaymentReceipt(payment, { name: user?.name, email: payment.billedToEmail || user?.email })} className="inline-flex items-center gap-2 rounded-lg border border-zinc-200 px-3 py-2 text-xs font-bold"><Download className="h-3.5 w-3.5" />Download</button>
                        </div>
                      ) : (
                        <div className="flex gap-2">
                          {['PENDING', 'CREATED'].includes(payment.status) && <button type="button" disabled={Boolean(busyTransactionId)} onClick={() => updatePaymentStatus(payment)} className="rounded-lg border border-zinc-200 px-3 py-2 text-xs font-bold disabled:opacity-50">{busyTransactionId === payment.merchantTransactionId ? 'Checking…' : 'Refresh status'}</button>}
                          {payment.cancellable && <button type="button" disabled={Boolean(busyTransactionId)} onClick={() => cancelPayment(payment)} className="rounded-lg border border-red-200 px-3 py-2 text-xs font-bold text-red-700 disabled:opacity-50">{busyTransactionId === payment.merchantTransactionId ? 'Updating…' : 'Cancel'}</button>}
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="flex flex-col gap-3 border-t border-zinc-200 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
            <span className="text-xs text-zinc-500">{history.totalElements === 0 ? 0 : history.page * history.size + 1}–{Math.min((history.page + 1) * history.size, history.totalElements)} of {history.totalElements}</span>
            <div className="flex items-center gap-3">
              <span className="text-xs font-semibold text-zinc-600">Page {history.page + 1} of {Math.max(history.totalPages, 1)}</span>
              <button type="button" disabled={history.first || page <= 0} onClick={() => { setError(''); setLoading(true); setPage((current) => Math.max(0, current - 1)) }} className="rounded-lg border border-zinc-200 px-3 py-2 text-xs font-bold disabled:opacity-40">Previous</button>
              <button type="button" disabled={history.last || page + 1 >= history.totalPages} onClick={() => { setError(''); setLoading(true); setPage((current) => current + 1) }} className="rounded-lg border border-zinc-200 px-3 py-2 text-xs font-bold disabled:opacity-40">Next</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

export function SubscriptionExpiryReminder({ onNavigate }) {
  const [subscription, setSubscription] = useState(null)
  const [dismissedLevel, setDismissedLevel] = useState('')

  useEffect(() => {
    getMySubscription().then(setSubscription).catch(() => setSubscription(null))
  }, [])

  const active = subscription?.status === 'AVAILABLE' && subscription.subscription
  const days = active ? remainingDays(subscription.subscription.expiresAt) : null
  if (days === null || days > 7) return null

  const level = days <= 0 ? 'expired' : days <= 1 ? 'urgent' : days <= 3 ? 'strong' : 'soon'
  if (dismissedLevel === level) return null

  const copy = days <= 0
    ? 'Your plan has expired. Renew your subscription to continue.'
    : days <= 1
      ? 'Your plan expires within 1 day.'
      : `Your plan expires in ${days} days.`

  return (
    <div role="alert" className={`mb-5 flex flex-col justify-between gap-3 rounded-2xl border px-4 py-3 sm:flex-row sm:items-center ${level === 'expired' || level === 'urgent' ? 'border-red-200 bg-red-50 text-red-900' : level === 'strong' ? 'border-amber-200 bg-amber-50 text-amber-900' : 'border-emerald-200 bg-emerald-50 text-emerald-900'}`}>
      <div className="flex items-start gap-3">
        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
        <div><p className="text-sm font-bold">{copy}</p><p className="mt-0.5 text-xs opacity-80">{subscription.subscription.planName} · Expires {formatDate(subscription.subscription.expiresAt)} · {days} {days === 1 ? 'day' : 'days'} remaining</p></div>
      </div>
      <div className="flex gap-2">
        <button type="button" onClick={() => onNavigate('plans')} className="rounded-lg bg-zinc-950 px-3 py-2 text-xs font-bold text-white">{days <= 0 ? 'Renew plan' : 'View plans'}</button>
        <button type="button" onClick={() => setDismissedLevel(level)} className="rounded-lg border border-current/20 px-3 py-2 text-xs font-bold">Dismiss</button>
      </div>
    </div>
  )
}
