import { useState } from 'react'
import { ArrowUpRight, Mail } from 'lucide-react'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'
import { submitContactInquiry } from '../../services/contactService'

const fieldClass = 'w-full rounded-xl border border-black/15 bg-white/80 px-4 py-3 text-sm text-zinc-950 outline-none transition focus:border-zinc-900 focus:ring-2 focus:ring-zinc-900/10'

export function ContactSection() {
  const [form, setForm] = useState({ fullName: '', email: '', subject: '', message: '', website: '' })
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')

  const updateField = (event) => {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }))
    setNotice('')
    setError('')
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (isSubmitting) return
    const request = {
      fullName: form.fullName.trim(),
      email: form.email.trim(),
      subject: form.subject.trim(),
      message: form.message.trim(),
      website: form.website,
    }
    if (request.fullName.length < 2 || request.subject.length < 3 || request.message.length < 10) {
      setError('Please check your name, subject, and message. The message must be at least 10 characters.')
      return
    }

    setIsSubmitting(true)
    setNotice('')
    setError('')
    try {
      const result = await submitContactInquiry(request)
      if (!result?.delivered) {
        throw new Error(result?.message || 'We could not confirm delivery. Please try again or email us directly.')
      }
      setNotice(result.message || 'Your message has been received.')
      setForm({ fullName: '', email: '', subject: '', message: '', website: '' })
    } catch (submitError) {
      setError(submitError.message)
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <section id="contact" className="clay-contact py-16 sm:py-24">
      <Container>
        <div className="clay-card grid items-start gap-8 rounded-[32px] border border-black/10 bg-[#E5FF8A] p-6 sm:p-10 lg:grid-cols-[minmax(0,0.8fr)_minmax(0,1.2fr)]">
          <div>
            <SectionHeading
              eyebrow="Get in touch"
              title="Questions about your"
              highlight="creator workflow?"
              description="Talk with our team about setting up your Instagram automation."
              align="left"
            />
            <a href="mailto:contact@influencenexus.in" className="mt-5 inline-flex items-center gap-2 text-sm font-bold text-zinc-900 underline underline-offset-4">
              <Mail className="h-4 w-4" /> Email us directly <ArrowUpRight className="h-4 w-4" />
            </a>
          </div>
          <form onSubmit={handleSubmit} className="grid gap-3 sm:grid-cols-2">
            <label className="text-xs font-bold text-zinc-800">Full name
              <input name="fullName" autoComplete="name" required minLength={2} maxLength={120} value={form.fullName} onChange={updateField} className={`mt-1 ${fieldClass}`} />
            </label>
            <label className="text-xs font-bold text-zinc-800">Email
              <input name="email" type="email" autoComplete="email" required maxLength={254} value={form.email} onChange={updateField} className={`mt-1 ${fieldClass}`} />
            </label>
            <label className="text-xs font-bold text-zinc-800 sm:col-span-2">Subject
              <input name="subject" required minLength={3} maxLength={160} value={form.subject} onChange={updateField} className={`mt-1 ${fieldClass}`} />
            </label>
            <label className="text-xs font-bold text-zinc-800 sm:col-span-2">Message
              <textarea name="message" required minLength={10} maxLength={3000} rows={4} value={form.message} onChange={updateField} className={`mt-1 resize-y ${fieldClass}`} />
            </label>
            <label aria-hidden="true" className="absolute -left-[10000px] h-px w-px overflow-hidden">
              Website
              <input name="website" tabIndex={-1} autoComplete="off" value={form.website} onChange={updateField} />
            </label>
            {(notice || error) && (
              <p role={error ? 'alert' : 'status'} className={`rounded-xl border px-3 py-2.5 text-sm sm:col-span-2 ${error ? 'border-red-300 bg-red-50 text-red-800' : 'border-emerald-300 bg-emerald-50 text-emerald-900'}`}>
                {error || notice}
              </p>
            )}
            <button type="submit" disabled={isSubmitting} className="clay-pill inline-flex min-h-12 items-center justify-center gap-2 rounded-full bg-[#D4FF3F] px-6 py-3 text-sm font-bold text-[#0F0F12] transition-transform hover:-translate-y-0.5 disabled:cursor-wait disabled:opacity-60 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#0F0F12] sm:col-span-2">
              {isSubmitting ? 'Sending…' : 'Send message'} <ArrowUpRight className="h-4 w-4" />
            </button>
          </form>
        </div>
      </Container>
    </section>
  )
}
