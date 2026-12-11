import { useMemo, useState } from 'react'
import {
  AlertCircle,
  AtSign,
  CheckCircle2,
  Clapperboard,
  Clock3,
  Edit3,
  Image,
  Link2,
  MessageCircle,
  MessageSquareText,
  Plus,
  Search,
  Send,
  Trash2,
  WandSparkles,
} from 'lucide-react'
import { InstagramPhonePreview } from '../../components/InstagramPhonePreview'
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

const fieldClass =
  'w-full rounded-xl border border-zinc-300 bg-white px-3.5 py-3 text-sm text-zinc-900 outline-none transition placeholder:text-zinc-400 focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/10 disabled:cursor-not-allowed disabled:bg-zinc-50'

const targets = [
  {
    id: 'specific-post',
    label: 'Specific post',
    description: 'Match comments on one post or Reel.',
    icon: Image,
  },
  {
    id: 'any-post',
    label: 'Any post',
    description: 'Match comments across posts and Reels.',
    icon: Clapperboard,
  },
  {
    id: 'story-reply',
    label: 'Story reply',
    description: 'A story reply trigger.',
    icon: MessageCircle,
  },
  {
    id: 'direct-message',
    label: 'Direct message',
    description: 'A new incoming message trigger.',
    icon: Send,
  },
]

const targetSupport = {
  'story-reply': 'Story reply triggers are not supported by the current rules API.',
  'direct-message':
    'Direct-message triggers are not supported by the current rules API.',
}

function makeInitialForm(automation, accounts, initialMessage) {
  if (automation) {
    return {
      instagramAccountId: String(automation.instagramAccountId),
      name: automation.name || '',
      target: automation.mediaId ? 'specific-post' : 'any-post',
      mediaId: automation.mediaId || '',
      keyword: automation.keyword || '',
      commentText: '',
      matchType: automation.matchType || 'EXACT',
      publicReplies: [],
      replyMessage: automation.replyMessage || '',
      linkLabel: '',
      linkUrl: '',
      active: Boolean(automation.active),
      priority: Number.isInteger(automation.priority) ? automation.priority : 100,
    }
  }

  return {
    instagramAccountId: accounts[0] ? String(accounts[0].id) : '',
    name: '',
    target: 'any-post',
    mediaId: '',
    keyword: '',
    commentText: '',
    matchType: 'EXACT',
    publicReplies: [],
    replyMessage: initialMessage || '',
    linkLabel: '',
    linkUrl: '',
    active: true,
    priority: 100,
  }
}

function getUnsupportedReasons(form) {
  const reasons = []
  if (targetSupport[form.target]) reasons.push(targetSupport[form.target])
  if (form.matchType === 'ANY_WORD') {
    reasons.push('Any Word matching is not supported; choose Exact or Contains.')
  }
  if (form.publicReplies.length > 0) {
    reasons.push(
      'Public comment replies and reply rotation are not supported by the current backend.',
    )
  }
  if (form.linkLabel.trim() || form.linkUrl.trim()) {
    reasons.push(
      'Separate link-button labels and URLs are not supported by the current backend.',
    )
  }
  return reasons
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
}) {
  const [form, setForm] = useState(() =>
    makeInitialForm(automation, accounts, initialMessage),
  )
  const [isLinkEnabled, setIsLinkEnabled] = useState(false)
  const [activeReplyIndex, setActiveReplyIndex] = useState(0)
  const [formError, setFormError] = useState('')
  const [isSaving, setIsSaving] = useState(false)
  const [isDeleting, setIsDeleting] = useState(false)
  const unsupportedReasons = getUnsupportedReasons(form)
  const account = accounts.find(
    (item) => String(item.id) === form.instagramAccountId,
  )
  const isMediaIdValid = /^\d{1,100}$/.test(form.mediaId.trim())
  const hasInvalidLink =
    Boolean(form.linkUrl.trim()) && !isValidHttpUrl(form.linkUrl.trim())
  const canSave =
    Boolean(account) &&
    Boolean(form.name.trim()) &&
    form.name.trim().length <= 150 &&
    Boolean(form.keyword.trim()) &&
    form.keyword.trim().length <= 255 &&
    Boolean(form.replyMessage.trim()) &&
    form.replyMessage.trim().length <= 1000 &&
    Number.isInteger(Number(form.priority)) &&
    Number(form.priority) >= 0 &&
    (form.target !== 'specific-post' || isMediaIdValid) &&
    form.matchType !== 'ANY_WORD' &&
    unsupportedReasons.length === 0 &&
    !hasInvalidLink &&
    !isSaving

  const updateForm = (field, value) =>
    setForm((current) => ({ ...current, [field]: value }))

  const addPublicReply = () => {
    setForm((current) => ({
      ...current,
      publicReplies: [...current.publicReplies, ''],
    }))
    setActiveReplyIndex(form.publicReplies.length)
  }

  const updatePublicReply = (index, value) => {
    setForm((current) => ({
      ...current,
      publicReplies: current.publicReplies.map((reply, replyIndex) =>
        replyIndex === index ? value : reply,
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
    setFormError('')

    if (!account) {
      setFormError('Connect an Instagram account before saving an automation.')
      return
    }
    if (!form.name.trim() || form.name.trim().length > 150) {
      setFormError('Enter an automation name no longer than 150 characters.')
      return
    }
    if (!form.keyword.trim() || form.keyword.trim().length > 255) {
      setFormError('Enter one keyword or phrase, up to 255 characters.')
      return
    }
    if (!form.replyMessage.trim() || form.replyMessage.trim().length > 1000) {
      setFormError('Enter a DM reply no longer than 1,000 characters.')
      return
    }
    if (form.target === 'specific-post' && !isMediaIdValid) {
      setFormError('Enter the numeric Instagram media ID for the selected post.')
      return
    }
    if (hasInvalidLink) {
      setFormError('Enter a valid http:// or https:// destination URL.')
      return
    }
    if (unsupportedReasons.length) {
      setFormError(
        'Remove unsupported options before saving. They cannot be stored by the current backend.',
      )
      return
    }
    if (!Number.isInteger(Number(form.priority)) || Number(form.priority) < 0) {
      setFormError('Priority must be a non-negative whole number.')
      return
    }

    setIsSaving(true)
    const saved = await onSave({
      instagramAccountId: Number(form.instagramAccountId),
      name: form.name.trim(),
      keyword: form.keyword.trim(),
      matchType: form.matchType,
      mediaId: form.target === 'specific-post' ? form.mediaId.trim() : null,
      replyMessage: form.replyMessage.trim(),
      active: form.active,
      priority: Number(form.priority),
    })
    setIsSaving(false)
    if (!saved) setFormError('The automation could not be saved. Review the error above and try again.')
  }

  const handleDelete = async () => {
    setIsDeleting(true)
    await onDelete(automation)
    setIsDeleting(false)
  }

  const previewReply = form.publicReplies[activeReplyIndex] || ''
  const previewHandle = account?.username || 'your_account'

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Automation builder"
        title={automation ? 'Edit automation' : 'Build an Auto-DM'}
        description="Configure a supported comment keyword rule and preview the private reply as you work."
        action={
          <SecondaryButton onClick={onCancel}>
            <span aria-hidden="true">←</span>
            Back to automations
          </SecondaryButton>
        }
      />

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
              title="Instagram account"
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
                    updateForm('instagramAccountId', event.target.value)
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
              title="Automation target"
              description="Only comment keyword rules can currently be persisted by the backend."
            >
              <div className="grid gap-2 sm:grid-cols-2">
                {targets.map(({ id, label, description, icon: Icon }) => {
                  const selected = form.target === id
                  const supported = id === 'specific-post' || id === 'any-post'
                  return (
                    <button
                      type="button"
                      key={id}
                      aria-pressed={selected}
                      onClick={() => updateForm('target', id)}
                      className={`rounded-xl border p-3 text-left transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 ${
                        selected
                          ? 'border-emerald-700 bg-emerald-50 ring-1 ring-emerald-700/20'
                          : 'border-zinc-200 bg-white hover:border-zinc-300 hover:bg-zinc-50'
                      }`}
                    >
                      <span className="flex items-center gap-2 text-sm font-semibold text-zinc-900">
                        <Icon className="h-4 w-4 text-emerald-800" />
                        {label}
                        {!supported && (
                          <span className="ml-auto rounded-full bg-amber-100 px-2 py-0.5 text-[10px] font-semibold text-amber-900">
                            Not supported
                          </span>
                        )}
                      </span>
                      <span className="mt-1 block text-xs leading-5 text-zinc-500">
                        {description}
                      </span>
                    </button>
                  )
                })}
              </div>
              {form.target === 'specific-post' && (
                <div className="mt-4">
                  <Field
                    label="Instagram media ID"
                    htmlFor="rule-media-id"
                    hint="No media-list API is available. Enter the numeric media ID; mock content selections are not used here."
                  >
                    <input
                      id="rule-media-id"
                      inputMode="numeric"
                      pattern="[0-9]{1,100}"
                      maxLength={100}
                      value={form.mediaId}
                      onChange={(event) =>
                        updateForm('mediaId', event.target.value)
                      }
                      placeholder="Numeric media ID"
                      className={fieldClass}
                      required
                    />
                  </Field>
                </div>
              )}
            </Panel>

            <Panel
              title="Keyword configuration"
              description="The current API accepts one keyword and Exact or Contains matching."
            >
              <Field
                label="Keyword or phrase"
                htmlFor="rule-keyword"
                hint="Use one keyword or phrase. Multiple keyword chips are not supported by the API."
              >
                <input
                  id="rule-keyword"
                  value={form.keyword}
                  maxLength={255}
                  onChange={(event) => updateForm('keyword', event.target.value)}
                  placeholder="e.g. guide"
                  className={fieldClass}
                  required
                />
              </Field>
              {form.keyword.trim() && (
                <div className="mt-3 flex flex-wrap items-center gap-2">
                  <span className="text-xs font-medium text-zinc-500">
                    Selected keyword
                  </span>
                  <span className="rounded-full border border-emerald-200 bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-900">
                    {form.keyword.trim()}
                  </span>
                </div>
              )}
              <div className="mt-4">
                <Field
                  label="Example comment"
                  htmlFor="rule-preview-comment"
                  hint="Preview-only text. It is not sent to the backend."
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
              <div className="mt-4 grid grid-cols-3 gap-2">
                {[
                  ['EXACT', 'Exact'],
                  ['CONTAINS', 'Contains'],
                  ['ANY_WORD', 'Any Word'],
                ].map(([value, label]) => (
                  <button
                    type="button"
                    key={value}
                    aria-pressed={form.matchType === value}
                    onClick={() => updateForm('matchType', value)}
                    className={`rounded-xl border px-2 py-2.5 text-xs font-semibold transition ${
                      form.matchType === value
                        ? 'border-zinc-900 bg-zinc-900 text-white'
                        : 'border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-50'
                    }`}
                  >
                    {label}
                    {value === 'ANY_WORD' && (
                      <span className="mt-0.5 block text-[9px] font-medium opacity-70">
                        Not supported
                      </span>
                    )}
                  </button>
                ))}
              </div>
            </Panel>

            <Panel
              title="Public comment replies"
              description="Add, edit, remove, and preview replies. These replies are not part of the current backend rule DTO."
              action={
                <button
                  type="button"
                  onClick={addPublicReply}
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add reply
                </button>
              }
            >
              {form.publicReplies.length === 0 ? (
                <p className="rounded-xl border border-dashed border-zinc-300 bg-[#FAF9F6] px-4 py-4 text-sm text-zinc-500">
                  No public replies added. The backend currently supports the private reply below only.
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
                        value={reply}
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
              title="Private reply / DM"
              description="This is the single replyMessage field persisted by the current backend."
              action={
                onCreateTemplate && (
                  <button
                    type="button"
                    onClick={onCreateTemplate}
                    className="text-xs font-semibold text-emerald-800 hover:text-emerald-950"
                  >
                    Manage templates
                  </button>
                )
              }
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
                        updateForm('replyMessage', selected.message)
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
              <Field
                label="Message"
                htmlFor="rule-dm-message"
                hint="The selected message is sent as the private reply. Maximum 1,000 characters."
              >
                <textarea
                  id="rule-dm-message"
                  rows={5}
                  maxLength={1000}
                  value={form.replyMessage}
                  onChange={(event) =>
                    updateForm('replyMessage', event.target.value)
                  }
                  placeholder="Thanks for commenting! Here’s the guide you asked for…"
                  className={`${fieldClass} resize-y`}
                  required
                />
              </Field>
              <p className="mt-1 text-right text-xs text-zinc-400">
                {form.replyMessage.length}/1000
              </p>
              <button
                type="button"
                onClick={() => {
                  if (isLinkEnabled) {
                    updateForm('linkLabel', '')
                    updateForm('linkUrl', '')
                  }
                  setIsLinkEnabled((enabled) => !enabled)
                }}
                className="mt-4 inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950"
              >
                {isLinkEnabled ? (
                  <>
                    <Trash2 className="h-3.5 w-3.5" />
                    Remove link button
                  </>
                ) : (
                  <>
                    <Plus className="h-3.5 w-3.5" />
                    Add link button
                  </>
                )}
              </button>
              {isLinkEnabled && (
                <div className="mt-4 grid gap-4 sm:grid-cols-2">
                  <Field label="Link button label" htmlFor="rule-link-label">
                    <input
                      id="rule-link-label"
                      value={form.linkLabel}
                      onChange={(event) =>
                        updateForm('linkLabel', event.target.value)
                      }
                      placeholder="e.g. View the guide"
                      className={fieldClass}
                    />
                  </Field>
                  <Field
                    label="Destination URL"
                    htmlFor="rule-link-url"
                    hint={
                      hasInvalidLink
                        ? 'Enter a valid http:// or https:// URL.'
                        : undefined
                    }
                  >
                    <input
                      id="rule-link-url"
                      type="url"
                      value={form.linkUrl}
                      onChange={(event) =>
                        updateForm('linkUrl', event.target.value)
                      }
                      placeholder="https://example.com"
                      aria-invalid={hasInvalidLink}
                      className={`${fieldClass} ${
                        hasInvalidLink ? 'border-red-400' : ''
                      }`}
                    />
                  </Field>
                </div>
              )}
              {(form.linkLabel.trim() || form.linkUrl.trim()) && (
                <p className="mt-3 flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5 text-xs leading-5 text-amber-900">
                  <Link2 className="mt-0.5 h-4 w-4 shrink-0" />
                  Link buttons are preview-only until the backend exposes link-button fields.
                </p>
              )}
            </Panel>

            <Panel title="Save and activate">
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

            {unsupportedReasons.length > 0 && (
              <div
                role="status"
                className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-950"
              >
                <p className="flex items-center gap-2 font-semibold">
                  <AlertCircle className="h-4 w-4" />
                  Backend support required
                </p>
                <ul className="mt-2 list-disc space-y-1 pl-5 text-xs leading-5">
                  {unsupportedReasons.map((reason) => (
                    <li key={reason}>{reason}</li>
                  ))}
                </ul>
              </div>
            )}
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
                    : 'Save automation'}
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
                      {form.matchType === 'ANY_WORD'
                        ? 'Any Word (preview)'
                        : form.matchType === 'CONTAINS'
                          ? 'Contains'
                          : 'Exact'}
                    </span>
                  </p>
                  {form.keyword.trim() && (
                    <p className="mt-2 truncate text-[11px] text-zinc-500">
                      Keyword: <span className="font-semibold text-zinc-800">{form.keyword}</span>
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
                    form.target === 'story-reply'
                      ? 'Story reply'
                      : form.target === 'direct-message'
                        ? 'Direct message'
                        : form.target === 'specific-post'
                          ? 'Comment on selected post'
                          : 'Comment on a post'
                  }
                  userMessage={
                    form.commentText.trim()
                      ? form.commentText.trim()
                      : form.keyword.trim()
                        ? `Can you send me ${form.keyword.trim()}?`
                      : 'Your comment will appear here'
                  }
                  commentReply={previewReply}
                  botReply={
                    form.replyMessage.trim() ||
                    'Your private reply will appear here as you type.'
                  }
                  cardTitle={form.linkLabel.trim() || 'Instagram private reply'}
                  cardMeta={form.linkUrl.trim() || undefined}
                  ctaLabel={form.linkLabel.trim()}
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

        {isLoading ? (
          <div role="status" className="space-y-3 py-5">
            <p className="text-sm text-zinc-500">Loading automations…</p>
            <div className="h-12 animate-pulse rounded-xl bg-zinc-100" />
            <div className="h-12 animate-pulse rounded-xl bg-zinc-100" />
          </div>
        ) : automations.length === 0 ? (
          <EmptyState
            title="Your automations start here"
            description="Create a comment keyword rule for any post or one specific media ID."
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
                      {automation.mediaId ? 'Specific post' : 'Any post'}
                    </p>
                    <div className="mt-3 flex flex-wrap gap-2">
                      <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-900">
                        {automation.keyword}
                      </span>
                      <span className="rounded-full bg-zinc-100 px-2.5 py-1 text-xs font-medium text-zinc-700">
                        {automation.matchType}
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
        The backend rule supports one keyword, one private reply, an optional
        numeric media ID, and an active status.
      </p>
    </div>
  )
}
