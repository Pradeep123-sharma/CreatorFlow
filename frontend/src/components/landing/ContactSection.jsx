import { useState } from 'react'
import { ArrowUpRight, Mail } from 'lucide-react'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'
import { submitContactInquiry } from '../../services/contactService'


const fieldClass = `
  mt-2 w-full
  rounded-2xl
  border border-[#D5B8DF]
  bg-[#F0D9FA]
  px-4 py-3
  text-sm text-zinc-950
  placeholder:text-zinc-500
  outline-none
  shadow-[inset_3px_3px_8px_rgba(15,15,18,0.09),inset_-3px_-3px_8px_rgba(255,255,255,0.8)]
  transition-all duration-200
  focus:border-zinc-950
  focus:ring-0
  focus:shadow-none
`

export function ContactSection() {
  const [form, setForm] = useState({ fullName: '', email: '', subject: '', message: '', website: '' })
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')

  const updateField = (event) => {
    setForm((current) => ({
      ...current,
      [event.target.name]: event.target.value,
    }))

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

    if (
      request.fullName.length < 2 ||
      request.subject.length < 3 ||
      request.message.length < 10
    ) {
      setError(
        'Please check your name, subject, and message. The message must be at least 10 characters.'
      )
      return
    }

    setIsSubmitting(true)
    setNotice('')
    setError('')

    try {
      const result = await submitContactInquiry(request)

      if (!result?.delivered) {
        throw new Error(
          result?.message ||
          'We could not confirm delivery. Please try again or email us directly.'
        )
      }

      setNotice(result.message || 'Your message has been received.')

      setForm({
        fullName: '',
        email: '',
        subject: '',
        message: '',
        website: '',
      })
    } catch (submitError) {
      setError(submitError.message)
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <section
      id="contact"
      className="
        clay-contact relative overflow-hidden
        px-4 py-16
        sm:px-6 sm:py-20
        lg:px-8 lg:py-24
      "
    >
      <Container>

        {/* TWO COLUMN CONTACT LAYOUT */}
        <div
          className="
            mx-auto grid max-w-6xl
            grid-cols-1
            items-center
            gap-9
            lg:grid-cols-[0.85fr_1.15fr]
            lg:gap-12
          "
        >

          {/* LEFT: CONTACT INFORMATION */}
          <div className="flex flex-col">

            <SectionHeading
              eyebrow="Get in touch"
              title="Talk directly about your"
              highlight="creator workflow"
              description="Questions about Meta API verification, Creator Plan billing, or custom setups? Send us a note and we'll reply within one business day."
              align="left"
              highlightClassName="
                italic text-zinc-950
                underline decoration-[#FF7D72]
                decoration-[3px] underline-offset-4
              "
            />

            {/* EMAIL CARD */}
            <a
              href="mailto:contact@influencenexus.in"
              className="
                group mt-8
                flex items-center gap-4
                rounded-[24px]
                border border-white/50
                bg-[#FFB4AD]
                px-5 py-5
                text-zinc-950
                shadow-[0_12px_22px_rgba(15,15,18,0.13),inset_4px_4px_10px_rgba(255,255,255,0.55),inset_-4px_-4px_10px_rgba(15,15,18,0.08)]
                transition-all duration-300
                hover:-translate-y-1
              "
            >
              <span
                className="
                  flex h-11 w-11 shrink-0
                  items-center justify-center
                  rounded-full
                  bg-[#D4FF3F]
                  shadow-[0_5px_10px_rgba(15,15,18,0.13),inset_2px_2px_5px_rgba(255,255,255,0.6)]
                "
              >
                <Mail className="h-5 w-5 text-zinc-950" />
              </span>

              <span className="min-w-0 flex-1">
                <span className="block text-[10px] font-bold uppercase tracking-wider text-zinc-800">
                  Email us directly
                </span>

                <span className="mt-1 block break-all text-sm font-semibold text-zinc-950">
                  contact@influencenexus.in
                </span>
              </span>

              <ArrowUpRight
                className="
                  h-5 w-5 shrink-0
                  transition-transform duration-200
                  group-hover:translate-x-1
                  group-hover:-translate-y-1
                "
              />
            </a>
          </div>

          {/* RIGHT: CONTACT FORM */}
          <div
            className="
              rounded-[28px] sm:rounded-[34px]
              border border-white/50
              bg-[#DFB2F2]
              p-5 sm:p-7 lg:p-8
              shadow-[0_18px_35px_rgba(15,15,18,0.16),inset_5px_5px_13px_rgba(255,255,255,0.62),inset_-5px_-6px_13px_rgba(15,15,18,0.10)]
            "
          >
            <form
              onSubmit={handleSubmit}
              className="grid grid-cols-1 gap-x-4 gap-y-4 sm:grid-cols-2"
            >

              {/* FULL NAME */}
              <label className="text-xs font-bold text-zinc-900">
                Your name

                <input
                  name="fullName"
                  autoComplete="name"
                  placeholder="Enter your name"
                  required
                  minLength={2}
                  maxLength={120}
                  value={form.fullName}
                  onChange={updateField}
                  className={fieldClass}
                />
              </label>

              {/* EMAIL */}
              <label className="text-xs font-bold text-zinc-900">
                Email or @handle

                <input
                  name="email"
                  type="email"
                  autoComplete="email"
                  placeholder="you@example.com"
                  required
                  maxLength={254}
                  value={form.email}
                  onChange={updateField}
                  className={fieldClass}
                />
              </label>

              {/* SUBJECT / TOPIC */}
              <label className="text-xs font-bold text-zinc-900 sm:col-span-2">
                Topic

                <input
                  name="subject"
                  placeholder="General Question"
                  required
                  minLength={3}
                  maxLength={160}
                  value={form.subject}
                  onChange={updateField}
                  className={fieldClass}
                />
              </label>

              {/* MESSAGE */}
              <label className="text-xs font-bold text-zinc-900 sm:col-span-2">
                Message

                <textarea
                  name="message"
                  placeholder="Tell us about your Instagram workflow or question..."
                  required
                  minLength={10}
                  maxLength={3000}
                  rows={4}
                  value={form.message}
                  onChange={updateField}
                  className={`${fieldClass} min-h-[110px] resize-y`}
                />
              </label>

              {/* HONEYPOT - PRESERVED */}
              <label
                aria-hidden="true"
                className="absolute -left-[10000px] h-px w-px overflow-hidden"
              >
                Website

                <input
                  name="website"
                  tabIndex={-1}
                  autoComplete="off"
                  value={form.website}
                  onChange={updateField}
                />
              </label>

              {/* SUCCESS / ERROR */}
              {(notice || error) && (
                <p
                  role={error ? 'alert' : 'status'}
                  className={`
                    rounded-xl border px-3 py-3
                    text-sm sm:col-span-2
                    ${error
                      ? 'border-red-300 bg-red-50 text-red-800'
                      : 'border-emerald-300 bg-emerald-50 text-emerald-900'
                    }
                  `}
                >
                  {error || notice}
                </p>
              )}

              {/* SUBMIT BUTTON */}
              <div className="pt-1 sm:col-span-2">
                <button
                  type="submit"
                  disabled={isSubmitting}
                  className="
                    clay-pill
                    inline-flex min-h-11
                    items-center justify-center gap-2
                    rounded-full
                    bg-[#D4FF3F]
                    px-6 py-3
                    text-sm font-bold
                    text-[#0F0F12]
                    transition-all duration-200
                    hover:-translate-y-0.5
                    disabled:cursor-wait disabled:opacity-60
                    focus-visible:outline
                    focus-visible:outline-2
                    focus-visible:outline-offset-2
                    focus-visible:outline-[#0F0F12]
                  "
                >
                  {isSubmitting ? 'Sending…' : 'Send Message'}

                  <ArrowUpRight className="h-4 w-4" />
                </button>
              </div>

            </form>
          </div>

        </div>
      </Container>
    </section>
  )
}
