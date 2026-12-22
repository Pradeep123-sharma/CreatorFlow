import { useEffect, useMemo, useRef, useState } from 'react'
import {
  AtSign,
  CheckCircle2,
  Clock3,
  Edit3,
  MessageCircle,
  MessageSquareText,
  Plus,
  Search,
  Trash2,
  WandSparkles,
} from 'lucide-react'
import { InstagramPhonePreview } from '../../components/InstagramPhonePreview'
import { InstagramContentPicker } from '../../components/dashboard/InstagramContentPicker'
import {
  CreateAction,
  EmptyState,
  PageHeading,
  Panel,
  PrimaryButton,
  SecondaryButton,
  StatusBadge,
  Toggle,
} from '../../components/dashboard/DashboardPrimitives'
import { getMySubscription } from '../../services/subscriptionService'

const fieldClass =
  'w-full rounded-xl border border-zinc-300 bg-white px-3.5 py-3 text-sm text-zinc-900 outline-none transition placeholder:text-zinc-400 focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/10 disabled:cursor-not-allowed disabled:bg-zinc-50'

function makeInitialForm(automation, accounts, initialMessage, initialTemplate) {
  if (automation) {
    const mediaIds = automation.mediaIds?.length
      ? automation.mediaIds
      : automation.mediaId
        ? [automation.mediaId]
        : []
    const keywords = automation.keywords?.length
      ? automation.keywords.map(({ keyword, matchType }) => ({
          keyword: keyword || '',
          matchType: matchType || automation.matchType || 'CONTAINS',
        }))
      : automation.keyword
        ? [{
            keyword: automation.keyword,
            matchType: automation.matchType || 'CONTAINS',
          }]
        : [{ keyword: '', matchType: automation.matchType || 'CONTAINS' }]
    const replyVariants = automation.replyVariants?.length
      ? automation.replyVariants.map((variant, index) => ({
          replyMessage: variant.replyMessage || '',
          weight: variant.weight || 1,
          position: Number.isInteger(variant.position) ? variant.position : index,
          active: variant.active !== false,
        }))
      : automation.replyMessage
        ? [{
            replyMessage: automation.replyMessage,
            weight: 1,
            position: 0,
            active: true,
          }]
        : []
    return {
      instagramAccountId: String(automation.instagramAccountId),
      name: automation.name || '',
      mediaIds,
      keywords,
      commentText: '',
      matchType: automation.matchType || 'CONTAINS',
      publicReplies: automation.publicReplies?.map((reply) => ({
        replyMessage: reply.replyMessage || '',
        position: reply.position,
        active: reply.active !== false,
      })) || [],
      replyVariants,
      replyMessage: automation.replyMessage || '',
      dmCard: automation.dmCard || null,
      dmCardActive: automation.dmCard?.active !== false,
      dmCardTemplateType: automation.dmCard?.templateType || 'GENERIC',
      dmCardTitle: automation.dmCard?.title || '',
      dmCardSubtitle: automation.dmCard?.subtitle || '',
      dmCardImageUrl: automation.dmCard?.imageUrl || '',
      dmCardDefaultActionUrl: automation.dmCard?.defaultActionUrl || '',
      dmCardButtons: automation.dmCard?.buttons?.map((button, position) => ({
        buttonType: button.buttonType || 'WEB_URL',
        title: button.title || '',
        url: button.url || '',
        payload: button.payload || '',
        position: Number.isInteger(button.position) ? button.position : position,
      })) || [],
      isLinkEnabled: Boolean(automation.dmCard),
      followGateEnabled: Boolean(automation.followGateEnabled),
      followGateMessage: automation.followGateMessage || '',
      followGateFollowButtonTitle: automation.followGateFollowButtonTitle || 'Follow',
      followGateDoneButtonTitle: automation.followGateDoneButtonTitle || 'I followed',
      active: Boolean(automation.active),
      priority: Number.isInteger(automation.priority) ? automation.priority : 100,
    }
  }

  const defaultForm = {
    instagramAccountId: accounts[0] ? String(accounts[0].id) : '',
    name: '',
    mediaIds: [],
    keywords: [{ keyword: '', matchType: 'CONTAINS' }],
    commentText: '',
    matchType: 'CONTAINS',
    publicReplies: [],
    replyVariants: [{ replyMessage: initialMessage || '', weight: 1, position: 0, active: true }],
    replyMessage: initialMessage || '',
    dmCard: null,
    dmCardActive: true,
    dmCardTemplateType: 'GENERIC',
    dmCardTitle: '',
    dmCardSubtitle: '',
    dmCardImageUrl: '',
    dmCardDefaultActionUrl: '',
    dmCardButtons: [],
    isLinkEnabled: false,
    followGateEnabled: false,
    followGateMessage: 'Follow our Instagram account to unlock your exclusive guide!',
    followGateFollowButtonTitle: 'Follow',
    followGateDoneButtonTitle: 'I followed',
    active: true,
    priority: 100,
  }

  if (!initialTemplate) return defaultForm

  return {
    ...defaultForm,
    name: initialTemplate.name,
    keywords: [{
      keyword: initialTemplate.defaultKeyword,
      matchType: initialTemplate.matchType,
    }],
    commentText: initialTemplate.commentText,
    replyMessage: initialTemplate.replyMessage,
    replyVariants: [{
      replyMessage: initialTemplate.replyMessage,
      weight: 1,
      position: 0,
      active: true,
    }],
    dmCardTemplateType: initialTemplate.dmCardTemplateType,
    dmCardTitle: initialTemplate.dmCardTitle,
    dmCardSubtitle: initialTemplate.dmCardSubtitle,
    dmCardActive: initialTemplate.dmCardActive,
    dmCardButtons: [{
      buttonType: 'WEB_URL',
      title: initialTemplate.buttonText,
      url: initialTemplate.destinationUrl,
      payload: '',
      position: 0,
    }],
    isLinkEnabled: true,
    active: initialTemplate.active,
    priority: initialTemplate.priority,
    followGateEnabled: initialTemplate.followGateEnabled,
  }
}

function isValidHttpUrl(value) {
  try {
    const url = new URL(value)
    return url.protocol === 'https:' || url.protocol === 'http:'
  } catch {
    return false
  }
}

function Field({ label, htmlFor, hint, children }) {
  return (
    <div>
      <label
        htmlFor={htmlFor}
        className="mb-2 block text-sm font-semibold text-zinc-800"
      >
        {label}
      </label>
      {children}
      {hint && <p className="mt-1.5 text-xs leading-5 text-zinc-500">{hint}</p>}
    </div>
  )
}

export function AutomationBuilderScreen({
  automation,
  accounts,
  templates = [],
  onSave,
  onCancel,
  onDelete,
  onCreateTemplate,
  initialMessage = '',
  initialTemplate = null,
}) {
  const [form, setForm] = useState(() =>
    makeInitialForm(automation, accounts, initialMessage, initialTemplate),
  )
  const [activeReplyIndex, setActiveReplyIndex] = useState(0)
  const [formError, setFormError] = useState('')
  const [isSaving, setIsSaving] = useState(false)
  const [isDeleting, setIsDeleting] = useState(false)
  const [hasActiveSubscription, setHasActiveSubscription] = useState(false)
  const [isCheckingSubscription, setIsCheckingSubscription] = useState(true)
  const [subscriptionError, setSubscriptionError] = useState('')
  const [toastMessage, setToastMessage] = useState('')
  const submissionGuard = useRef(false)
  const account = accounts.find(
    (item) => String(item.id) === form.instagramAccountId,
  )
  const activeReplyVariants = form.replyVariants.filter(
    (variant) => variant.active && variant.replyMessage.trim(),
  )
  const firstKeyword = form.keywords.find((item) => item.keyword.trim())
  const hasInvalidCardImage = Boolean(form.dmCardImageUrl.trim()) &&
    (!isValidHttpUrl(form.dmCardImageUrl.trim()) || form.dmCardImageUrl.length > 2048)
  const hasInvalidDefaultAction = Boolean(form.dmCardDefaultActionUrl.trim()) &&
    (!isValidHttpUrl(form.dmCardDefaultActionUrl.trim()) || form.dmCardDefaultActionUrl.length > 2048)
  const hasInvalidLink = form.isLinkEnabled && (
    form.dmCardButtons.length > 3 ||
    form.dmCardButtons.some((button) => (
      !button.title.trim() ||
      button.title.trim().length > 20 ||
      (button.buttonType === 'WEB_URL'
        ? !button.url.trim() || button.url.length > 2048 || !isValidHttpUrl(button.url.trim())
        : !button.payload.trim() || button.payload.length > 1000)
    )) ||
    (form.dmCardTemplateType === 'BUTTON' && form.dmCardButtons.length === 0) ||
    (form.dmCardTemplateType === 'GENERIC' &&
      form.dmCardDefaultActionUrl.trim() &&
      (!isValidHttpUrl(form.dmCardDefaultActionUrl.trim()) || form.dmCardDefaultActionUrl.length > 2048))
  )
  const canSave =
    Boolean(account) &&
    Boolean(form.name.trim()) &&
    form.name.trim().length <= 150 &&
    form.keywords.some((item) => item.keyword.trim()) &&
    form.keywords.every((item) => item.keyword.trim().length <= 255) &&
    form.keywords.length <= 20 &&
    (activeReplyVariants.length > 0 ||
      (form.isLinkEnabled && form.dmCardActive && form.dmCardTitle.trim())) &&
    (!form.isLinkEnabled ||
      (Boolean(form.dmCardTitle.trim()) &&
        form.dmCardTitle.trim().length <= (form.dmCardTemplateType === 'BUTTON' ? 640 : 80))) &&
    form.replyVariants.length <= 20 &&
    form.replyVariants.every((variant) =>
      Number.isInteger(Number(variant.weight)) &&
      Number(variant.weight) > 0 &&
      Number(variant.weight) <= 2147483647
    ) &&
    form.replyVariants.every((variant) => variant.replyMessage.length <= 1000) &&
    form.publicReplies.length <= 5 &&
    form.publicReplies.every((reply) => reply.replyMessage.length <= 1000) &&
    form.mediaIds.length <= 50 &&
    Number.isInteger(Number(form.priority)) &&
    Number(form.priority) >= 0 &&
    (!form.isLinkEnabled ||
      (form.dmCardTitle.trim().length <= (form.dmCardTemplateType === 'BUTTON' ? 640 : 80) &&
        form.dmCardSubtitle.trim().length <= 80 &&
        (form.dmCardTemplateType !== 'GENERIC' ||
          (!hasInvalidCardImage && !hasInvalidDefaultAction)))) &&
    !hasInvalidLink &&
    (!form.followGateEnabled ||
      (form.followGateMessage.trim().length <= 640 &&
        form.followGateFollowButtonTitle.trim().length <= 20 &&
        form.followGateDoneButtonTitle.trim().length <= 20)) &&
    !isSaving

  const updateForm = (field, value) =>
    setForm((current) => ({ ...current, [field]: value }))

  useEffect(() => {
    let active = true
    getMySubscription()
      .then((subscription) => {
        if (!active) return
        setHasActiveSubscription(
          subscription?.status === 'AVAILABLE' && Boolean(subscription.subscription),
        )
      })
      .catch((error) => {
        if (!active) return
        setSubscriptionError(error.message)
      })
      .finally(() => {
        if (active) setIsCheckingSubscription(false)
      })

    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (!toastMessage) return undefined
    const timer = window.setTimeout(() => setToastMessage(''), 4000)
    return () => window.clearTimeout(timer)
  }, [toastMessage])

  const handleFollowGateChange = (enabled) => {
    if (!enabled) {
      updateForm('followGateEnabled', false)
      return
    }
    if (isCheckingSubscription) return
    if (subscriptionError) {
      setToastMessage(`Unable to verify your subscription: ${subscriptionError}`)
      return
    }
    if (!hasActiveSubscription) {
      setToastMessage('You have to purchase a plan to activate this feature.')
      return
    }
    updateForm('followGateEnabled', true)
  }

  const addPublicReply = () => {
    setForm((current) => ({
      ...current,
      publicReplies: [...current.publicReplies, { replyMessage: '', active: true }],
    }))
    setActiveReplyIndex(form.publicReplies.length)
  }

  const updatePublicReply = (index, value) => {
    setForm((current) => ({
      ...current,
      publicReplies: current.publicReplies.map((reply, replyIndex) =>
        replyIndex === index ? { ...reply, replyMessage: value } : reply,
      ),
    }))
  }

  const removePublicReply = (index) => {
    setForm((current) => ({
      ...current,
      publicReplies: current.publicReplies.filter(
        (_, replyIndex) => replyIndex !== index,
      ),
    }))
    setActiveReplyIndex((index) =>
      Math.max(0, Math.min(index, form.publicReplies.length - 2)),
    )
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (submissionGuard.current) return
    setFormError('')

    if (!account) {
      setFormError('Connect an Instagram account before saving an automation.')
      return
    }
    if (!form.name.trim() || form.name.trim().length > 150) {
      setFormError('Enter an automation name no longer than 150 characters.')
      return
    }
    const keywords = form.keywords
      .filter((item) => item.keyword.trim())
      .map((item) => ({
        keyword: item.keyword.trim(),
        matchType: item.matchType,
      }))
    if (!keywords.length || keywords.some((item) => item.keyword.length > 255)) {
      setFormError('Add at least one keyword or phrase, up to 255 characters each.')
      return
    }
    if (form.mediaIds.some((mediaId) => !/^[0-9]{1,100}$/.test(mediaId))) {
      setFormError('One or more selected Instagram media IDs are invalid.')
      return
    }
    if (form.mediaIds.length > 50) {
      setFormError('Select no more than 50 Instagram posts or Reels.')
      return
    }
    if (form.replyVariants.length > 20 || form.publicReplies.length > 5) {
      setFormError('A rule can include up to 20 DM replies and 5 public replies.')
      return
    }
    if (form.replyVariants.some((variant) => (
      variant.replyMessage.trim() && variant.replyMessage.trim().length > 1000
    ))) {
      setFormError('Each DM reply must be no longer than 1,000 characters.')
      return
    }
    if (form.replyVariants.some((variant) => (
      !Number.isInteger(Number(variant.weight)) ||
      Number(variant.weight) <= 0 ||
      Number(variant.weight) > 2147483647
    ))) {
      setFormError('Reply variant weights must be positive whole numbers.')
      return
    }
    if (form.isLinkEnabled && !form.dmCardTitle.trim()) {
      setFormError('Enter a title for the DM card or disable the card.')
      return
    }
    if (form.isLinkEnabled && form.dmCardTemplateType === 'BUTTON' && form.dmCardButtons.length === 0) {
      setFormError('A button-style DM card requires at least one button.')
      return
    }
    if (hasInvalidLink) {
      setFormError('Enter a valid https:// destination URL.')
      return
    }
    if (form.followGateEnabled && !form.followGateMessage.trim()) {
      setFormError('Enter a follow gate message or disable Follow-to-Unlock.')
      return
    }
    if (form.followGateEnabled && form.followGateMessage.trim().length > 640) {
      setFormError('The follow gate message must be 640 characters or fewer.')
      return
    }
    if (!Number.isInteger(Number(form.priority)) || Number(form.priority) < 0) {
      setFormError('Priority must be a non-negative whole number.')
      return
    }

    submissionGuard.current = true
    setIsSaving(true)
    const dmCard = form.isLinkEnabled
      ? {
          templateType: form.dmCardTemplateType,
          title: form.dmCardTitle.trim(),
          subtitle: form.dmCardTemplateType === 'GENERIC'
            ? form.dmCardSubtitle.trim() || null
            : null,
          imageUrl: form.dmCardTemplateType === 'GENERIC'
            ? form.dmCardImageUrl.trim() || null
            : null,
          defaultActionUrl: form.dmCardTemplateType === 'GENERIC'
            ? form.dmCardDefaultActionUrl.trim() || null
            : null,
          active: form.dmCardActive,
          buttons: form.dmCardButtons.map((button, position) => ({
            buttonType: button.buttonType,
            title: button.title.trim(),
            url: button.buttonType === 'WEB_URL' ? button.url.trim() : null,
            payload: button.buttonType === 'POSTBACK' ? button.payload.trim() : null,
            position,
          })),
        }
      : null
    const publicReplies = form.publicReplies
      .filter((reply) => reply.replyMessage.trim())
      .map((reply, position) => ({
        replyMessage: reply.replyMessage.trim(),
        position,
        active: reply.active !== false,
      }))

    let saved
    try {
      saved = await onSave({
        instagramAccountId: Number(form.instagramAccountId),
        name: form.name.trim(),
        keyword: keywords[0].keyword,
        matchType: keywords[0].matchType,
        keywords,
        mediaId: form.mediaIds.length === 1 ? form.mediaIds[0] : null,
        mediaIds: form.mediaIds,
        replyMessage: activeReplyVariants[0]?.replyMessage.trim() || null,
        replyVariants: form.replyVariants
          .filter((variant) => variant.replyMessage.trim())
          .map((variant, position) => ({
            replyMessage: variant.replyMessage.trim(),
            weight: Number(variant.weight) || 1,
            position,
            active: variant.active !== false,
          })),
        publicReplies,
        dmCard,
        active: form.active,
        priority: Number(form.priority),
        followGateEnabled: form.followGateEnabled,
        followGateMessage: form.followGateEnabled ? form.followGateMessage.trim() : null,
        followGateFollowButtonTitle: form.followGateEnabled
          ? form.followGateFollowButtonTitle.trim()
          : null,
        followGateDoneButtonTitle: form.followGateEnabled
          ? form.followGateDoneButtonTitle.trim()
          : null,
      })
    } finally {
      submissionGuard.current = false
      setIsSaving(false)
    }
    if (!saved) setFormError('The automation could not be saved. Review the error above and try again.')
  }

  const handleDelete = async () => {
    setIsDeleting(true)
    await onDelete(automation)
    setIsDeleting(false)
  }

  const previewReply = form.publicReplies[activeReplyIndex]?.replyMessage || ''
  const previewHandle = account?.username || 'your_account'

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Automation builder · 8 steps"
        title={automation ? 'Edit automation' : 'Build an Auto-DM'}
        description={initialTemplate
          ? 'Your playbook is a draft. Review and edit every detail before creating the automation.'
          : 'Configure a supported comment keyword rule and preview the private reply as you work.'}
        action={
          <SecondaryButton onClick={onCancel}>
            <span aria-hidden="true">←</span>
            Back to automations
          </SecondaryButton>
        }
      />

      {toastMessage && (
        <div
          role="alert"
          className="fixed bottom-5 right-5 z-50 max-w-sm rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800 shadow-lg"
        >
          {toastMessage}
        </div>
      )}

      {initialTemplate && (
        <Panel
          title={`Playbook draft · ${initialTemplate.title}`}
          description="Nothing has been created yet. Choose the Instagram content, review the keyword and message, replace the example destination URL with your own, then confirm with Create Automation."
          className="border-[#CB83E8]/40 bg-[#EDD0FA]/60"
        />
      )}

      {accounts.length === 0 ? (
        <EmptyState
          title="Connect an Instagram account"
          description="An Instagram Creator or Business account is required before you can create an automation."
          icon={AtSign}
          action={
            <a
              href="/connect-instagram"
              className="inline-flex items-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-zinc-800"
            >
              Connect Instagram
            </a>
          }
        />
      ) : (
        <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1.1fr)_minmax(320px,0.9fr)]">
          <form onSubmit={handleSubmit} className="min-w-0 space-y-5">
            <Panel
              title="Step 1 · Instagram account"
              description="Choose the connected account this rule belongs to."
            >
              <Field
                label="Connected account"
                htmlFor="rule-account"
                hint={
                  automation
                    ? 'The backend does not support moving a rule to another account.'
                    : undefined
                }
              >
                <select
                  id="rule-account"
                  value={form.instagramAccountId}
                  disabled={Boolean(automation)}
                  onChange={(event) =>
                    setForm((current) => ({
                      ...current,
                      instagramAccountId: event.target.value,
                      mediaIds: [],
                    }))
                  }
                  className={fieldClass}
                >
                  {accounts.map((connectedAccount) => (
                    <option key={connectedAccount.id} value={connectedAccount.id}>
                      @{connectedAccount.username}
                      {connectedAccount.tokenExpired ? ' — reconnect needed' : ''}
                    </option>
                  ))}
                </select>
              </Field>
              <div className="mt-4">
                <Field label="Automation name" htmlFor="rule-name">
                  <input
                    id="rule-name"
                    value={form.name}
                    maxLength={150}
                    onChange={(event) => updateForm('name', event.target.value)}
                    placeholder="e.g. Send the studio guide"
                    className={fieldClass}
                    required
                  />
                </Field>
              </div>
            </Panel>

            <Panel
              title="Step 2 · Select trigger"
              description="Comment keyword is the supported automation trigger. Story replies and direct-message triggers are not exposed by the current rules API."
            >
              <div className="flex items-center gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3">
                <MessageCircle className="h-5 w-5 shrink-0 text-emerald-800" />
                <div>
                  <p className="text-sm font-semibold text-emerald-950">
                    Instagram comment
                  </p>
                  <p className="mt-0.5 text-xs text-emerald-800">
                    Run when a comment matches one of your configured keywords.
                  </p>
                </div>
              </div>
            </Panel>

            <InstagramContentPicker
              key={form.instagramAccountId}
              accountId={form.instagramAccountId}
              selectedIds={form.mediaIds}
              onToggleSelection={(mediaId) => {
                setForm((current) => ({
                  ...current,
                  mediaIds: current.mediaIds.includes(mediaId)
                    ? current.mediaIds.filter((id) => id !== mediaId)
                    : [...current.mediaIds, mediaId],
                }))
              }}
            />

            <Panel
              title="Step 4 · Configure keywords"
              description="Configure up to 20 keywords. Each can use Exact or Contains matching."
              action={
                <button
                  type="button"
                  disabled={form.keywords.length >= 20}
                  onClick={() => setForm((current) => ({
                    ...current,
                    keywords: [...current.keywords, { keyword: '', matchType: 'EXACT' }],
                  }))}
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950 disabled:opacity-50"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add keyword
                </button>
              }
            >
              <div className="space-y-3">
                {form.keywords.map((keyword, index) => (
                  <div key={`keyword-${index}`} className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_150px_auto]">
                    <label className="sr-only" htmlFor={`rule-keyword-${index}`}>
                      Keyword {index + 1}
                    </label>
                    <input
                      id={`rule-keyword-${index}`}
                      value={keyword.keyword}
                      maxLength={255}
                      onChange={(event) => setForm((current) => ({
                        ...current,
                        keywords: current.keywords.map((item, itemIndex) => (
                          itemIndex === index
                            ? { ...item, keyword: event.target.value }
                            : item
                        )),
                      }))}
                      placeholder="e.g. guide"
                      className={fieldClass}
                    />
                    <label className="sr-only" htmlFor={`rule-match-type-${index}`}>
                      Match type for keyword {index + 1}
                    </label>
                    <select
                      id={`rule-match-type-${index}`}
                      value={keyword.matchType}
                      onChange={(event) => setForm((current) => ({
                        ...current,
                        keywords: current.keywords.map((item, itemIndex) => (
                          itemIndex === index
                            ? { ...item, matchType: event.target.value }
                            : item
                        )),
                      }))}
                      className={fieldClass}
                    >
                      <option value="CONTAINS">Contains</option>
                      <option value="EXACT">Exact</option>
                    </select>
                    <button
                      type="button"
                      aria-label={`Remove keyword ${index + 1}`}
                      disabled={form.keywords.length <= 1}
                      onClick={() => setForm((current) => ({
                        ...current,
                        keywords: current.keywords.filter((_, itemIndex) => itemIndex !== index),
                      }))}
                      className="rounded-xl border border-zinc-200 px-3 text-zinc-500 hover:bg-red-50 hover:text-red-700 disabled:opacity-30"
                    >
                      <Trash2 className="mx-auto h-4 w-4" />
                    </button>
                  </div>
                ))}
              </div>
              <div className="mt-4">
                <Field
                  label="Example comment"
                  htmlFor="rule-preview-comment"
                  hint="Preview-only text."
                >
                  <input
                    id="rule-preview-comment"
                    value={form.commentText}
                    onChange={(event) =>
                      updateForm('commentText', event.target.value)
                    }
                    placeholder="Try a sample comment"
                    className={fieldClass}
                  />
                </Field>
              </div>
            </Panel>

            <Panel
              title="Step 5 · Public replies"
              description="Optional public replies are rotated alongside the private DM. Up to five replies are supported."
              action={
                <button
                  type="button"
                  disabled={form.publicReplies.length >= 5}
                  onClick={addPublicReply}
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950 disabled:opacity-50"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add reply
                </button>
              }
            >
              {form.publicReplies.length === 0 ? (
                <p className="rounded-xl border border-dashed border-zinc-300 bg-[#FAF9F6] px-4 py-4 text-sm text-zinc-500">
                  No public reply is configured. The private DM will still be sent.
                </p>
              ) : (
                <div className="space-y-3">
                  {form.publicReplies.map((reply, index) => (
                    <div
                      key={`public-reply-${index}`}
                      className="rounded-xl border border-zinc-200 p-3"
                    >
                      <div className="mb-2 flex items-center justify-between">
                        <button
                          type="button"
                          aria-pressed={activeReplyIndex === index}
                          onClick={() => setActiveReplyIndex(index)}
                          className="text-xs font-semibold text-emerald-800 underline-offset-2 hover:underline"
                        >
                          Preview reply {index + 1}
                        </button>
                        <button
                          type="button"
                          aria-label={`Remove public reply ${index + 1}`}
                          onClick={() => removePublicReply(index)}
                          className="rounded-lg p-2 text-zinc-400 hover:bg-red-50 hover:text-red-700"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                      <textarea
                        aria-label={`Public comment reply ${index + 1}`}
                        rows={2}
                        maxLength={1000}
                        value={reply.replyMessage}
                        onChange={(event) =>
                          updatePublicReply(index, event.target.value)
                        }
                        placeholder="Write a public comment reply…"
                        className={`${fieldClass} resize-y`}
                      />
                    </div>
                  ))}
                </div>
              )}
            </Panel>

            <Panel
              title="Step 6 · Automated DM"
              description="Add up to 20 rotating private replies, or include an optional DM card."
              /* action={
                onCreateTemplate && (
                  <button
                    type="button"
                    onClick={onCreateTemplate}
                    className="text-xs font-semibold text-emerald-800 hover:text-emerald-950"
                  >
                    Manage templates
                  </button>
                )
              } */
            >
              {templates.length > 0 && (
                <Field label="Use a saved reply" htmlFor="rule-template">
                  <select
                    id="rule-template"
                    value=""
                    onChange={(event) => {
                      const selected = templates.find(
                        (template) => template.id === event.target.value,
                      )
                      if (selected) {
                        setForm((current) => ({
                          ...current,
                          replyMessage: selected.message,
                          replyVariants: current.replyVariants.length
                            ? current.replyVariants.map((variant, index) => (
                                index === 0
                                  ? { ...variant, replyMessage: selected.message }
                                  : variant
                              ))
                            : [{
                                replyMessage: selected.message,
                                weight: 1,
                                position: 0,
                                active: true,
                              }],
                        }))
                      }
                    }}
                    className={`${fieldClass} mb-4`}
                  >
                    <option value="">Select a saved template…</option>
                    {templates.map((template) => (
                      <option key={template.id} value={template.id}>
                        {template.name}
                      </option>
                    ))}
                  </select>
                </Field>
              )}
              <div className="space-y-3">
                {form.replyVariants.map((variant, index) => (
                  <div key={`dm-variant-${index}`} className="rounded-xl border border-zinc-200 p-3">
                    <div className="mb-2 flex items-center justify-between gap-3">
                      <p className="text-xs font-semibold text-zinc-700">
                        Rotating reply {index + 1}
                      </p>
                      <div className="flex items-center gap-3">
                        <label className="flex items-center gap-1.5 text-[11px] text-zinc-500">
                          Weight
                          <input
                            type="number"
                            min="1"
                            step="1"
                            value={variant.weight}
                            onChange={(event) => setForm((current) => ({
                              ...current,
                              replyVariants: current.replyVariants.map((item, itemIndex) => (
                                itemIndex === index
                                  ? { ...item, weight: event.target.value }
                                  : item
                              )),
                            }))}
                            className="w-16 rounded-lg border border-zinc-200 px-2 py-1 text-xs"
                          />
                        </label>
                        <Toggle
                          checked={variant.active}
                          onChange={(active) => setForm((current) => ({
                            ...current,
                            replyVariants: current.replyVariants.map((item, itemIndex) => (
                              itemIndex === index ? { ...item, active } : item
                            )),
                          }))}
                          label={`Activate rotating reply ${index + 1}`}
                        />
                        <button
                          type="button"
                          aria-label={`Remove rotating reply ${index + 1}`}
                          onClick={() => setForm((current) => ({
                            ...current,
                            replyVariants: current.replyVariants.filter((_, itemIndex) => itemIndex !== index),
                          }))}
                          className="rounded-lg p-1.5 text-zinc-400 hover:bg-red-50 hover:text-red-700"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </div>
                    <textarea
                      aria-label={`Rotating DM reply ${index + 1}`}
                      rows={3}
                      maxLength={1000}
                      value={variant.replyMessage}
                      onChange={(event) => setForm((current) => ({
                        ...current,
                        replyMessage: index === 0 ? event.target.value : current.replyMessage,
                        replyVariants: current.replyVariants.map((item, itemIndex) => (
                          itemIndex === index
                            ? { ...item, replyMessage: event.target.value }
                            : item
                        )),
                      }))}
                      placeholder="Thanks for commenting! Here’s the guide you asked for…"
                      className={`${fieldClass} resize-y`}
                    />
                    <p className="mt-1 text-right text-xs text-zinc-400">
                      {variant.replyMessage.length}/1000
                    </p>
                  </div>
                ))}
              </div>
              <button
                type="button"
                disabled={form.replyVariants.length >= 20}
                onClick={() => setForm((current) => ({
                  ...current,
                  replyVariants: [...current.replyVariants, {
                    replyMessage: '',
                    weight: 1,
                    position: current.replyVariants.length,
                    active: true,
                  }],
                }))}
                className="mt-3 inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950 disabled:opacity-50"
              >
                <Plus className="h-3.5 w-3.5" />
                Add rotating reply
              </button>
              {form.isLinkEnabled && (
                <p className="mt-4 rounded-xl border border-violet-200 bg-violet-50 px-3 py-2.5 text-xs leading-5 text-violet-900">
                  An active DM card takes precedence over text reply variants when the backend selects a response.
                </p>
              )}
              <button
                type="button"
                onClick={() => updateForm('isLinkEnabled', !form.isLinkEnabled)}
                className="mt-4 ml-4 inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950"
              >
                {form.isLinkEnabled ? (
                  <>
                    <Trash2 className="h-3.5 w-3.5" />
                    Remove DM card
                  </>
                ) : (
                  <>
                    <Plus className="h-3.5 w-3.5" />
                    Add DM card
                  </>
                )}
              </button>
              {form.isLinkEnabled && (
                <div className="mt-4 space-y-4 rounded-xl border border-zinc-200 bg-[#FAF9F6] p-4">
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <p className="text-sm font-semibold text-zinc-800">Use this card as the DM reply</p>
                      <p className="mt-1 text-xs text-zinc-500">
                        When active, the backend chooses this card instead of a text reply variant.
                      </p>
                    </div>
                    <Toggle
                      checked={form.dmCardActive}
                      onChange={(active) => updateForm('dmCardActive', active)}
                      label="Activate DM card reply"
                    />
                  </div>
                  <div className="grid gap-4 sm:grid-cols-2">
                    <Field label="Card template" htmlFor="rule-card-template">
                      <select
                        id="rule-card-template"
                        value={form.dmCardTemplateType}
                        onChange={(event) => updateForm('dmCardTemplateType', event.target.value)}
                        className={fieldClass}
                      >
                        <option value="GENERIC">Generic</option>
                        <option value="BUTTON">Button template</option>
                      </select>
                    </Field>
                    <Field
                      label="Card title"
                      htmlFor="rule-card-title"
                      hint={`Maximum ${form.dmCardTemplateType === 'BUTTON' ? 640 : 80} characters.`}
                    >
                      <input
                        id="rule-card-title"
                        value={form.dmCardTitle}
                        maxLength={form.dmCardTemplateType === 'BUTTON' ? 640 : 80}
                        onChange={(event) => updateForm('dmCardTitle', event.target.value)}
                        placeholder="Your guide is ready"
                        className={fieldClass}
                      />
                    </Field>
                  </div>
                  {form.dmCardTemplateType === 'GENERIC' && (
                    <div className="grid gap-4 sm:grid-cols-2">
                      <Field label="Card subtitle" htmlFor="rule-card-subtitle" hint="Optional; maximum 80 characters.">
                        <input
                          id="rule-card-subtitle"
                          value={form.dmCardSubtitle}
                          maxLength={80}
                          onChange={(event) => updateForm('dmCardSubtitle', event.target.value)}
                          placeholder="Tap below to open it"
                          className={fieldClass}
                        />
                      </Field>
                      <Field
                        label="Card image URL"
                        htmlFor="rule-card-image"
                        hint={hasInvalidCardImage ? 'Enter a valid HTTP or HTTPS image URL.' : 'Optional HTTP or HTTPS image URL.'}
                      >
                        <input
                          id="rule-card-image"
                          type="url"
                          value={form.dmCardImageUrl}
                          maxLength={2048}
                          onChange={(event) => updateForm('dmCardImageUrl', event.target.value)}
                          placeholder="https://example.com/image.jpg"
                          aria-invalid={hasInvalidCardImage}
                          className={`${fieldClass} ${hasInvalidCardImage ? 'border-red-400' : ''}`}
                        />
                      </Field>
                      <Field label="Default action URL" htmlFor="rule-card-default-url">
                        <input
                          id="rule-card-default-url"
                          type="url"
                          value={form.dmCardDefaultActionUrl}
                          maxLength={2048}
                          onChange={(event) => updateForm('dmCardDefaultActionUrl', event.target.value)}
                          placeholder="https://example.com"
                          aria-invalid={hasInvalidDefaultAction}
                          className={`${fieldClass} ${hasInvalidDefaultAction ? 'border-red-400' : ''}`}
                        />
                      </Field>
                    </div>
                  )}
                  <div className="space-y-3">
                    <div className="flex items-center justify-between gap-3">
                      <p className="text-xs font-semibold text-zinc-700">Card buttons</p>
                      <button
                        type="button"
                        disabled={form.dmCardButtons.length >= 3}
                        onClick={() => setForm((current) => ({
                          ...current,
                          dmCardButtons: [...current.dmCardButtons, {
                            buttonType: 'WEB_URL',
                            title: '',
                            url: '',
                            payload: '',
                            position: current.dmCardButtons.length,
                          }],
                        }))}
                        className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-800 disabled:opacity-50"
                      >
                        <Plus className="h-3.5 w-3.5" />
                        Add button
                      </button>
                    </div>
                    {form.dmCardButtons.map((button, index) => (
                      <div key={`dm-card-button-${index}`} className="grid gap-2 rounded-xl border border-zinc-200 bg-white p-3 sm:grid-cols-[140px_minmax(0,1fr)_auto]">
                        <label className="sr-only" htmlFor={`dm-card-button-type-${index}`}>
                          Button type {index + 1}
                        </label>
                        <select
                          id={`dm-card-button-type-${index}`}
                          value={button.buttonType}
                          onChange={(event) => setForm((current) => ({
                            ...current,
                            dmCardButtons: current.dmCardButtons.map((item, itemIndex) => (
                              itemIndex === index
                                ? { ...item, buttonType: event.target.value }
                                : item
                            )),
                          }))}
                          className={fieldClass}
                        >
                          <option value="WEB_URL">Web link</option>
                          <option value="POSTBACK">Postback</option>
                        </select>
                        <label className="sr-only" htmlFor={`dm-card-button-title-${index}`}>
                          Button title {index + 1}
                        </label>
                        <input
                          id={`dm-card-button-title-${index}`}
                          value={button.title}
                          maxLength={20}
                          onChange={(event) => setForm((current) => ({
                            ...current,
                            dmCardButtons: current.dmCardButtons.map((item, itemIndex) => (
                              itemIndex === index
                                ? { ...item, title: event.target.value }
                                : item
                            )),
                          }))}
                          placeholder="Button title"
                          className={fieldClass}
                        />
                        <button
                          type="button"
                          aria-label={`Remove DM card button ${index + 1}`}
                          onClick={() => setForm((current) => ({
                            ...current,
                            dmCardButtons: current.dmCardButtons.filter((_, itemIndex) => itemIndex !== index),
                          }))}
                          className="rounded-xl border border-zinc-200 px-3 text-zinc-500 hover:bg-red-50 hover:text-red-700"
                        >
                          <Trash2 className="mx-auto h-4 w-4" />
                        </button>
                        <label className="sr-only" htmlFor={`dm-card-button-value-${index}`}>
                          {button.buttonType === 'WEB_URL' ? 'Destination URL' : 'Postback payload'}
                        </label>
                        <input
                          id={`dm-card-button-value-${index}`}
                          type={button.buttonType === 'WEB_URL' ? 'url' : 'text'}
                          value={button.buttonType === 'WEB_URL' ? button.url : button.payload}
                          maxLength={button.buttonType === 'WEB_URL' ? 2048 : 1000}
                          onChange={(event) => setForm((current) => ({
                            ...current,
                            dmCardButtons: current.dmCardButtons.map((item, itemIndex) => (
                              itemIndex === index
                                ? button.buttonType === 'WEB_URL'
                                  ? { ...item, url: event.target.value }
                                  : { ...item, payload: event.target.value }
                                : item
                            )),
                          }))}
                          placeholder={button.buttonType === 'WEB_URL' ? 'https://example.com' : 'Postback payload'}
                          className={`${fieldClass} sm:col-span-2`}
                        />
                      </div>
                    ))}
                    <p className="text-[11px] leading-5 text-zinc-500">
                      {form.dmCardTemplateType === 'BUTTON'
                        ? 'Button templates require at least one button and do not support subtitle, image, or default-action fields.'
                        : 'Generic cards support optional WEB_URL and POSTBACK buttons.'}
                    </p>
                  </div>
                </div>
              )}

              <div className="mt-5 border-t border-zinc-100 pt-5">
                <div className="flex items-start justify-between gap-4">
                  <div>
                    <p className="text-sm font-semibold text-zinc-900">
                      Step 7 · Follow-to-Unlock
                    </p>
                    <p className="mt-1 text-xs leading-5 text-zinc-500">
                      Settings are saved with this rule. The backend performs the follower check.
                    </p>
                  </div>
                  <Toggle
                    checked={form.followGateEnabled}
                    onChange={handleFollowGateChange}
                    disabled={isCheckingSubscription}
                    label="Enable Follow-to-Unlock"
                  />
                </div>
                {form.followGateEnabled && (
                  <div className="mt-4 space-y-4">
                    <Field
                      label="Gate message"
                      htmlFor="follow-gate-message"
                      hint="Maximum 640 characters."
                    >
                      <textarea
                        id="follow-gate-message"
                        rows={3}
                        maxLength={640}
                        value={form.followGateMessage}
                        onChange={(event) => updateForm('followGateMessage', event.target.value)}
                        aria-invalid={form.followGateMessage.trim().length === 0}
                        className={`${fieldClass} resize-y ${
                          form.followGateMessage.trim().length === 0
                            ? 'border-red-400'
                            : ''
                        }`}
                        required
                      />
                    </Field>
                    <p className="mt-1 text-right text-xs text-zinc-400">
                      {form.followGateMessage.length}/640
                    </p>
                    <div className="grid gap-4 sm:grid-cols-2">
                      <Field label="Follow button title" htmlFor="follow-gate-follow-button">
                        <input
                          id="follow-gate-follow-button"
                          value={form.followGateFollowButtonTitle}
                          maxLength={20}
                          onChange={(event) => updateForm('followGateFollowButtonTitle', event.target.value)}
                          className={fieldClass}
                        />
                      </Field>
                      <Field label="Confirmation button title" htmlFor="follow-gate-done-button">
                        <input
                          id="follow-gate-done-button"
                          value={form.followGateDoneButtonTitle}
                          maxLength={20}
                          onChange={(event) => updateForm('followGateDoneButtonTitle', event.target.value)}
                          className={fieldClass}
                        />
                      </Field>
                    </div>
                  </div>
                )}
              </div>
            </Panel>

            <Panel title="Step 8 · Review and save">
              <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                <div className="min-w-0">
                  <label
                    htmlFor="rule-priority"
                    className="block text-sm font-semibold text-zinc-800"
                  >
                    Rule priority
                  </label>
                  <input
                    id="rule-priority"
                    type="number"
                    min="0"
                    step="1"
                    value={form.priority}
                    onChange={(event) =>
                      updateForm('priority', event.target.value)
                    }
                    className={`${fieldClass} mt-2 max-w-36`}
                  />
                </div>
                <div className="flex items-center gap-3">
                  <div>
                    <p className="text-sm font-semibold text-zinc-900">
                      Activate rule
                    </p>
                    <p className="mt-1 text-xs text-zinc-500">
                      Persisted by the rules API.
                    </p>
                  </div>
                  <Toggle
                    checked={form.active}
                    onChange={(active) => updateForm('active', active)}
                    label="Activate automation rule"
                  />
                </div>
              </div>
            </Panel>

            {formError && (
              <p
                role="alert"
                className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
              >
                {formError}
              </p>
            )}
            <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
              {automation && (
                <SecondaryButton
                  onClick={handleDelete}
                  disabled={isSaving || isDeleting}
                  className="!text-red-700"
                >
                  <Trash2 className="h-4 w-4" />
                  {isDeleting ? 'Deleting…' : 'Delete'}
                </SecondaryButton>
              )}
              <SecondaryButton onClick={onCancel}>Cancel</SecondaryButton>
              <PrimaryButton type="submit" disabled={!canSave}>
                <CheckCircle2 className="h-4 w-4" />
                {isSaving
                  ? 'Saving…'
                  : automation
                    ? 'Save changes'
                    : 'Create Automation'}
              </PrimaryButton>
            </div>
          </form>

          <aside className="min-w-0 xl:sticky xl:top-4">
            <Panel
              title="Live Instagram preview"
              description="A visual preview only. Changes are not sent to Instagram until a saved rule runs."
              className="p-4 sm:p-5"
            >
              <div
                aria-live="polite"
                className="flex flex-col items-center gap-4"
              >
                <div className="w-full max-w-[348px] rounded-xl border border-zinc-200 bg-[#FAF9F6] p-3">
                  <p className="flex items-center gap-2 text-xs font-semibold text-zinc-700">
                    <AtSign className="h-3.5 w-3.5 text-emerald-700" />
                    @{previewHandle}
                    <span className="ml-auto rounded-full bg-emerald-100 px-2 py-0.5 text-[10px] text-emerald-800">
                      {firstKeyword?.matchType === 'CONTAINS' ? 'Contains' : 'Exact'}
                    </span>
                  </p>
                  {firstKeyword && (
                    <p className="mt-2 truncate text-[11px] text-zinc-500">
                      Keyword: <span className="font-semibold text-zinc-800">{firstKeyword.keyword}</span>
                    </p>
                  )}
                  {form.publicReplies.length > 1 && (
                    <div className="mt-2 flex flex-wrap gap-1.5">
                      {form.publicReplies.map((_, index) => (
                        <button
                          type="button"
                          key={`reply-preview-${index}`}
                          aria-pressed={activeReplyIndex === index}
                          onClick={() => setActiveReplyIndex(index)}
                          className={`rounded-full px-2.5 py-1 text-[10px] font-semibold ${
                            activeReplyIndex === index
                              ? 'bg-zinc-900 text-white'
                              : 'bg-white text-zinc-600'
                          }`}
                        >
                          Reply {index + 1}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
                <InstagramPhonePreview
                  initials={
                    account?.username?.slice(0, 2).toUpperCase() || 'CF'
                  }
                  handle={previewHandle}
                  sourceLabel={
                    form.mediaIds.length > 0
                      ? `Comment on ${form.mediaIds.length} selected item${form.mediaIds.length === 1 ? '' : 's'}`
                      : 'Comment on any post or Reel'
                  }
                  userMessage={
                    form.commentText.trim()
                      ? form.commentText.trim()
                      : firstKeyword
                        ? `Can you send me ${firstKeyword.keyword}?`
                      : 'Your comment will appear here'
                  }
                  commentReply={previewReply}
                  botReply={
                    form.isLinkEnabled && form.dmCardActive
                      ? ''
                      : activeReplyVariants[0]?.replyMessage ||
                        'Your private reply will appear here as you type.'
                  }
                  cardEnabled={form.isLinkEnabled}
                  cardTitle={form.isLinkEnabled ? form.dmCardTitle : undefined}
                  cardMeta={form.isLinkEnabled
                    ? form.dmCardTemplateType === 'GENERIC'
                      ? form.dmCardDefaultActionUrl
                      : undefined
                    : undefined}
                  cardImageUrl={
                    form.isLinkEnabled && form.dmCardTemplateType === 'GENERIC'
                      ? form.dmCardImageUrl || undefined
                      : undefined
                  }
                  cardSubtitle={
                    form.isLinkEnabled && form.dmCardTemplateType === 'GENERIC'
                      ? form.dmCardSubtitle || undefined
                      : undefined
                  }
                  cardButtons={
                    form.isLinkEnabled
                      ? form.dmCardButtons.map((button) => button.title).filter(Boolean)
                      : []
                  }
                  ctaLabel={form.isLinkEnabled ? form.dmCardButtons[0]?.title || '' : ''}
                  followToUnlock={
                    form.followGateEnabled
                      ? form.followGateMessage.trim() || 'Follow to unlock'
                      : undefined
                  }
                  followToUnlockFollowButtonTitle={form.followGateFollowButtonTitle}
                  followToUnlockDoneButtonTitle={form.followGateDoneButtonTitle}
                  stat={
                    form.publicReplies.length > 0
                      ? `Public reply ${Math.min(
                          activeReplyIndex + 1,
                          form.publicReplies.length,
                        )} of ${form.publicReplies.length}`
                      : 'Preview updates as you type'
                  }
                />
              </div>
            </Panel>
          </aside>
        </div>
      )}
    </div>
  )
}

function formatCreatedDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? '—'
    : new Intl.DateTimeFormat(undefined, {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
      }).format(date)
}

export function AutomationListScreen({
  automations,
  isLoading,
  onCreate,
  onEdit,
  onDelete,
  onToggle,
  busyRuleId,
  error,
  onRetry,
}) {
  const [query, setQuery] = useState('')
  const filteredAutomations = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    if (!normalizedQuery) return automations
    return automations.filter((automation) =>
      [
        automation.name,
        automation.instagramUsername,
        automation.keyword,
        automation.matchType,
        automation.replyMessage,
        ...(automation.keywords || []).map((item) => item.keyword),
      ]
        .join(' ')
        .toLowerCase()
        .includes(normalizedQuery),
    )
  }, [automations, query])

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Engagement"
        title="Automations"
        description="Manage keyword rules saved by the CreatorFlow backend."
        action={<CreateAction onClick={onCreate}>New automation</CreateAction>}
      />
      <Panel
        title={`${automations.length} saved ${
          automations.length === 1 ? 'automation' : 'automations'
        }`}
        description="Rules and status are loaded from your authenticated workspace."
      >
        <label
          htmlFor="automation-search"
          className="mb-4 flex max-w-sm items-center gap-2 rounded-xl border border-zinc-200 bg-white px-3.5 py-2.5 text-sm text-zinc-500 focus-within:border-emerald-700"
        >
          <Search className="h-4 w-4" />
          <input
            id="automation-search"
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search automations"
            className="w-full bg-transparent text-sm text-zinc-900 outline-none placeholder:text-zinc-400"
          />
        </label>

        {error ? (
          <div role="alert" className="rounded-xl border border-red-200 bg-red-50 px-4 py-4 text-sm text-red-800">
            <p>{error}</p>
            <button
              type="button"
              onClick={onRetry}
              disabled={isLoading}
              className="mt-3 inline-flex items-center gap-2 font-semibold underline underline-offset-4 disabled:opacity-50"
            >
              Try again
            </button>
          </div>
        ) : isLoading ? (
          <div role="status" className="space-y-3 py-5">
            <p className="text-sm text-zinc-500">Loading automations…</p>
            <div className="h-12 animate-pulse rounded-xl bg-zinc-100" />
            <div className="h-12 animate-pulse rounded-xl bg-zinc-100" />
          </div>
        ) : automations.length === 0 ? (
          <EmptyState
            title="Your automations start here"
            description="Create a comment keyword rule for all content or selected Instagram posts and Reels."
            action={<CreateAction onClick={onCreate} />}
            icon={WandSparkles}
          />
        ) : filteredAutomations.length === 0 ? (
          <p className="rounded-xl bg-[#FAF9F6] px-4 py-8 text-center text-sm text-zinc-500">
            No automations match “{query}”.
          </p>
        ) : (
          <div className="space-y-3">
            {filteredAutomations.map((automation) => (
              <article
                key={automation.id}
                className="rounded-2xl border border-zinc-200 bg-white p-4 sm:p-5"
              >
                <div className="flex flex-col gap-4 xl:flex-row xl:items-start xl:justify-between">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <h3 className="text-sm font-bold text-zinc-950">
                        {automation.name}
                      </h3>
                      <StatusBadge active={automation.active}>
                        {automation.active ? 'Active' : 'Inactive'}
                      </StatusBadge>
                    </div>
                    <p className="mt-1 text-xs text-zinc-500">
                      @{automation.instagramUsername || 'Instagram account'} ·{' '}
                      {automation.mediaIds?.length
                        ? `${automation.mediaIds.length} selected item${automation.mediaIds.length === 1 ? '' : 's'}`
                        : 'Any post or Reel'}
                    </p>
                    <div className="mt-3 flex flex-wrap gap-2">
                      <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-900">
                        {(automation.keywords || [])
                          .map((item) => item.keyword)
                          .filter(Boolean)
                          .join(', ') || automation.keyword}
                      </span>
                      <span className="inline-flex items-center gap-1 rounded-full bg-zinc-100 px-2.5 py-1 text-xs text-zinc-600">
                        <Clock3 className="h-3 w-3" />
                        {formatCreatedDate(automation.createdAt)}
                      </span>
                    </div>
                    <p className="mt-3 max-w-3xl whitespace-pre-wrap text-sm leading-6 text-zinc-600">
                      {automation.replyMessage}
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <Toggle
                      checked={automation.active}
                      onChange={(active) => onToggle(automation, active)}
                      label={`${automation.active ? 'Deactivate' : 'Activate'} ${automation.name}`}
                      disabled={String(busyRuleId) === String(automation.id)}
                    />
                    <button
                      type="button"
                      onClick={() => onEdit(automation)}
                      aria-label={`Edit ${automation.name}`}
                      className="rounded-lg p-2.5 text-zinc-500 hover:bg-zinc-100 hover:text-zinc-900 focus-visible:outline-2 focus-visible:outline-emerald-700 disabled:opacity-50"
                      disabled={String(busyRuleId) === String(automation.id)}
                    >
                      <Edit3 className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => onDelete(automation)}
                      aria-label={`Delete ${automation.name}`}
                      className="rounded-lg p-2.5 text-zinc-500 hover:bg-red-50 hover:text-red-700 focus-visible:outline-2 focus-visible:outline-red-700 disabled:opacity-50"
                      disabled={String(busyRuleId) === String(automation.id)}
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
                {String(busyRuleId) === String(automation.id) && (
                  <p role="status" className="mt-3 text-xs text-zinc-500">
                    Updating this automation…
                  </p>
                )}
              </article>
            ))}
          </div>
        )}
      </Panel>
      <p className="flex items-start gap-2 text-xs leading-5 text-zinc-500">
        <MessageSquareText className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700" />
        This rule is saved against the backend-supported comment keyword, media,
        reply, card, and Follow-to-Unlock fields.
      </p>
    </div>
  )
}
