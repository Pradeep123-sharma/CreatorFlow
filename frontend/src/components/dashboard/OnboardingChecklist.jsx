import { useEffect, useMemo, useState } from 'react'
import { Check, ChevronRight, Circle, X } from 'lucide-react'

export function OnboardingChecklist({
  accounts,
  automations,
  dmSentObserved,
  onNavigate,
  workspace,
  onDismiss,
}) {
  const [showTestingHelp, setShowTestingHelp] = useState(false)
  const steps = useMemo(() => [
    {
      id: 'connect',
      title: 'Connect Instagram',
      description: 'Connect at least one Instagram account.',
      complete: accounts.length > 0,
      cta: 'Connect Instagram',
      action: () => onNavigate('accounts'),
    },
    {
      id: 'automation',
      title: 'Create first automation',
      description: 'Create an automation rule for a connected account.',
      complete: automations.length > 0,
      cta: 'Create automation',
      action: () => onNavigate('builder'),
    },
    {
      id: 'test',
      title: 'Test it',
      description: 'Send a test comment and wait for your first successful DM.',
      complete: dmSentObserved,
      cta: 'Open activity',
      action: () => onNavigate('activity'),
    },
  ], [accounts.length, automations.length, dmSentObserved, onNavigate])

  const completedCount = steps.filter((step) => step.complete).length
  const allComplete = completedCount === steps.length
  const nextStep = steps.find((step) => !step.complete)
  const progress = Math.round((completedCount / steps.length) * 100)

  useEffect(() => {
    if (allComplete && !workspace?.onboarding?.dismissed) {
      onDismiss()
    }
  }, [allComplete, onDismiss, workspace?.onboarding?.dismissed])

  if (workspace?.onboarding?.dismissed) return null

  return (
    <section className="animate-fade-up rounded-2xl border border-zinc-200/80 bg-white p-5 shadow-sm sm:p-6">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">
            {completedCount} of {steps.length} completed
          </p>
          <h2 className="mt-2 text-xl font-bold text-zinc-950">Get started with Influexa</h2>
          <p className="mt-1 text-sm leading-6 text-zinc-600">
            Complete these steps to launch your first Instagram automation.
          </p>
        </div>
        <button
          type="button"
          onClick={onDismiss}
          aria-label="Dismiss onboarding checklist"
          className="rounded-full p-2 text-zinc-400 transition hover:bg-zinc-100 hover:text-zinc-700"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <div className="mt-5 h-2 overflow-hidden rounded-full bg-zinc-100" aria-label={`${progress}% onboarding complete`}>
        <div className="h-full rounded-full bg-emerald-700 transition-[width] duration-300" style={{ width: `${progress}%` }} />
      </div>

      <div className="mt-5 grid gap-2 lg:grid-cols-3">
        {steps.map((step, index) => (
          <div
            key={step.id}
            className={`rounded-xl border p-4 transition ${
              step.complete
                ? 'border-emerald-200 bg-emerald-50/60'
                : step.id === nextStep?.id
                  ? 'border-zinc-300 bg-[#FAF9F6]'
                  : 'border-zinc-200 bg-white'
            }`}
          >
            <div className="flex items-start gap-3">
              <span className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full ${
                step.complete ? 'bg-emerald-700 text-white' : 'border border-zinc-300 text-zinc-500'
              }`}>
                {step.complete ? <Check className="h-3.5 w-3.5" /> : <Circle className="h-3.5 w-3.5" />}
              </span>
              <div className="min-w-0">
                <p className="text-sm font-semibold text-zinc-900">{index + 1}. {step.title}</p>
                {step.complete ? (
                  <p className="mt-1 text-xs font-medium text-emerald-800">Complete</p>
                ) : (
                  <p className="mt-1 text-xs leading-5 text-zinc-500">{step.description}</p>
                )}
              </div>
            </div>
            {step.id === 'test' && !step.complete && (
              <button
                type="button"
                onClick={() => setShowTestingHelp((visible) => !visible)}
                className="mt-3 text-xs font-semibold text-emerald-800 underline-offset-4 hover:underline"
              >
                {showTestingHelp ? 'Hide testing instructions' : 'How to test'}
              </button>
            )}
            {step.id === 'test' && showTestingHelp && (
              <p className="mt-2 text-xs leading-5 text-zinc-600">
                Comment with your trigger keyword on your connected Instagram post using a second Instagram account. Once the automation successfully sends its first DM, this step will be marked complete.
              </p>
            )}
          </div>
        ))}
        <div className={`rounded-xl border p-4 ${allComplete ? 'border-emerald-200 bg-emerald-50/60' : 'border-zinc-200 bg-white'}`}>
          <div className="flex items-start gap-3">
            <span className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full ${allComplete ? 'bg-emerald-700 text-white' : 'border border-zinc-300 text-zinc-500'}`}>
              {allComplete ? <Check className="h-3.5 w-3.5" /> : <Circle className="h-3.5 w-3.5" />}
            </span>
            <div>
              <p className="text-sm font-semibold text-zinc-900">4. Done</p>
              <p className="mt-1 text-xs text-zinc-500">{allComplete ? 'Complete' : 'Finish the first three steps'}</p>
            </div>
          </div>
        </div>
      </div>

      {nextStep && (
        <button
          type="button"
          onClick={nextStep.action}
          className="mt-5 inline-flex items-center justify-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-zinc-800"
        >
          {nextStep.cta}
          <ChevronRight className="h-4 w-4" />
        </button>
      )}
    </section>
  )
}
