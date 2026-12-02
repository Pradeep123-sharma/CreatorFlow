export const NAV_ITEMS = [
  { label: 'Triggers', href: '#triggers' },
  { label: 'Playbooks', href: '#playbooks' },
  { label: 'Who It’s For', href: '#audience' },
  { label: 'Capabilities', href: '#capabilities' },
  { label: 'Pricing', href: '#pricing' },
  { label: 'FAQ', href: '#faq' },
]

export const HERO_SCENARIOS = [
  {
    id: 'presets',
    keyword: 'PRESETS',
    label: 'Preset Drop',
    handle: 'sara.lin',
    initials: 'SL',
    sourceLabel: 'Replied to your Reel',
    userMessage: 'PRESETS please! Love the warm color grading ✨',
    botReply:
      'Thank you so much! Here is my 2026 Film Preset Pack + quick Lightroom walkthrough 👇',
    cardTitle: '2026 Film Presets (6 LUTs)',
    cardMeta: 'Instant download • Mobile & Desktop',
    ctaLabel: 'Open Preset Pack',
    followUp: 'Downloaded! Thank you so much 🤍',
    stat: '84.2% CTR • 0.4s reply',
  },
  {
    id: 'guide',
    keyword: 'GUIDE',
    label: 'Email Capture',
    handle: 'maya.studio',
    initials: 'MS',
    sourceLabel: 'Commented on Carousel',
    userMessage: 'GUIDE',
    botReply:
      'Hey! Drop your best email below and I’ll unlock the Notion Creator OS guide right here.',
    cardTitle: 'zoe.parker@atelier.co',
    cardMeta: 'Saved to Contacts & synced to Kit',
    ctaLabel: 'Download Notion Guide',
    followUp: 'Got it — straight to my inbox!',
    stat: '1,940 emails captured',
  },
  {
    id: 'coach',
    keyword: 'COACH',
    label: 'Call Qualifier',
    handle: 'priya.nair',
    initials: 'PN',
    sourceLabel: 'Replied to your Story',
    userMessage: 'COACH — looking to scale my boutique',
    botReply:
      'Love that! Before I send my calendar, are you currently earning $5k+/mo with offers?',
    cardTitle: '15-Min Discovery Session',
    cardMeta: 'Tues & Thurs slots available',
    ctaLabel: 'Book Your Call',
    followUp: 'Booked for Thursday 2pm!',
    stat: '3.1x booked calls',
  },
  {
    id: 'vip',
    keyword: 'CODE',
    label: 'VIP Drop',
    handle: 'marcus.atelier',
    initials: 'MA',
    sourceLabel: 'Sent you a DM',
    userMessage: 'CODE',
    botReply:
      'You’re early! Use this private studio code at checkout before midnight tonight.',
    cardTitle: 'ATELIER20 — 20% Off',
    cardMeta: 'Applied automatically at checkout',
    ctaLabel: 'Shop Collection',
    followUp: 'Just ordered the linen tote!',
    stat: '$14.2k attributed',
  },
]

export const TRIGGER_SURFACES = [
  {
    id: 'reels',
    surface: 'Instagram Reels',
    title: 'Reel comments that spark conversations',
    description:
      'Turn viral spikes into structured DMs in under a second—while rotating up to 5 natural public comment replies.',
    keyword: 'PRESETS',
    previewUser: '@elena.frames',
    previewReply: 'Sent to your DMs! Check requests ✨',
  },
  {
    id: 'posts',
    surface: 'Posts & Carousels',
    title: 'Editorial posts that convert readers',
    description:
      'Attach automations to specific carousels, your next post automatically, or every post on your grid.',
    keyword: 'LOOKBOOK',
    previewUser: '@studio.nord',
    previewReply: 'Just dropped the full shopping guide in your inbox.',
  },
  {
    id: 'stories',
    surface: 'Story Replies',
    title: 'Story reactions that open warm chats',
    description:
      'Detect keyword replies or quick emoji reactions on Stories and continue the conversation without friction.',
    keyword: 'WAITLIST',
    previewUser: '@claire.notes',
    previewReply: 'You’re on the early-access list 🌿',
  },
  {
    id: 'dms',
    surface: 'Direct DMs',
    title: 'Inbox keywords that answer themselves',
    description:
      'Let followers DM you directly with a word like GUIDE or PRICE—or match any word for concierge-style replies.',
    keyword: 'ANY WORD',
    previewUser: '@atelier.k',
    previewReply: 'Here are our studio hours & booking link.',
  },
]

export const PLAYBOOKS = [
  {
    id: 'links',
    tag: 'Publishing',
    tone: 'emerald',
    keyword: 'LINK',
    title: 'Send links directly in DMs',
    description:
      'Replace “check my link in bio” drop-off with a curated card sent straight to their primary inbox.',
    commenter: '@noah.v',
    commentText: 'LINK please!',
    dmHeadline: 'Autumn Studio Gear List',
    dmSub: 'Camera, mic & lighting breakdown',
    dmAction: 'Open Gear Guide',
  },
  {
    id: 'emails',
    tag: 'Lead Magnet',
    tone: 'amber',
    keyword: 'GUIDE',
    title: 'Collect emails inside chat',
    description:
      'Ask for an email address conversationally before unlocking your PDF, Notion template, or newsletter.',
    commenter: '@lena.writes',
    commentText: 'GUIDE',
    dmHeadline: 'Email captured: lena@studio.io',
    dmSub: 'Synced to Contacts CRM & CSV',
    dmAction: 'Unlock Free PDF',
  },
  {
    id: 'coupons',
    tag: 'Commerce',
    tone: 'rose',
    keyword: 'PEACH15',
    title: 'Deliver private discount codes',
    description:
      'Reward engaged commenters with single-click promo codes and direct product checkout links.',
    commenter: '@hannah.b',
    commentText: 'Need that code!',
    dmHeadline: 'Code: STUDIO15',
    dmSub: '15% off your first capsule order',
    dmAction: 'Apply at Checkout',
  },
  {
    id: 'calls',
    tag: 'Coaching',
    tone: 'indigo',
    keyword: 'COACH',
    title: 'Qualify & book discovery calls',
    description:
      'Send a brief warm greeting and two qualifier questions before sharing your private booking link.',
    commenter: '@devon.fit',
    commentText: 'COACH info?',
    dmHeadline: '1:1 Strategy Session',
    dmSub: '20-min fit check • Calendly',
    dmAction: 'Choose a Time',
  },
  {
    id: 'giveaways',
    tag: 'Community',
    tone: 'emerald',
    keyword: 'WIN',
    title: 'Run calm, compliant giveaways',
    description:
      'Confirm entries automatically via DM, share giveaway rules, and notify winners without manual sorting.',
    commenter: '@mila.home',
    commentText: 'WIN ✨',
    dmHeadline: 'Entry Confirmed #418',
    dmSub: 'Winners announced Friday at 5pm',
    dmAction: 'Read Official Rules',
  },
  {
    id: 'followers',
    tag: 'Growth',
    tone: 'amber',
    keyword: 'FOLLOW',
    title: 'Prompt follows before delivery',
    description:
      'Send a friendly follow nudge with an “I’m following” tap button before revealing your bonus resource.',
    commenter: '@tomas.r',
    commentText: 'Send the template!',
    dmHeadline: 'One quick step first',
    dmSub: 'Tap below once you follow @sara.lin',
    dmAction: 'I’m Following — Unlock',
    disclosure: 'Soft creator prompt — we never run invasive follow-scraping checks.',
  },
]

export const AUDIENCE_PERSONAS = [
  {
    id: 'creators',
    label: 'Creators',
    headline: 'More time to create, an audience list you actually own',
    description:
      'Stop answering “link?” at midnight. Capture emails inside Instagram DMs, share digital downloads, and stay present in your craft.',
    bullets: [
      'Live phone preview while you write',
      'Built-in Contacts CRM with one-click CSV export',
      'Zero complex flowcharts — launch in 90 seconds',
    ],
    previewTitle: 'Creator Contact Ledger',
    previewMetric: '+184 leads this week',
    previewRows: [
      { name: 'zoe.parker@atelier.co', tag: 'GUIDE', time: '2m ago' },
      { name: 'mateo.design@gmail.com', tag: 'PRESETS', time: '11m ago' },
      { name: 'nina.creates@icloud.com', tag: 'WAITLIST', time: '28m ago' },
    ],
  },
  {
    id: 'brands',
    label: 'Boutique Brands',
    headline: 'Product comments that turn smoothly into checkout orders',
    description:
      'Reply instantly to “price?”, “restock?”, or “shade?” on product Reels with curated links, sizing notes, and VIP codes.',
    bullets: [
      'Up to 20 keywords or Any-Word concierge matching',
      'Attach to your next post or every post automatically',
      'Link click attribution by campaign and hour',
    ],
    previewTitle: 'Drop Campaign • Linen Capsule',
    previewMetric: '11.8% Link CTR',
    previewRows: [
      { name: 'Comment: "Size?" → Sizing card sent', tag: 'ORDER', time: '0.4s' },
      { name: 'Story reply → STUDIO15 code sent', tag: 'VIP', time: '0.3s' },
      { name: 'Rewind triggered on 92 past comments', tag: 'REWIND', time: 'Done' },
    ],
  },
  {
    id: 'agencies',
    label: 'Studios & Agencies',
    headline: 'Every client Instagram workspace under one calm login',
    description:
      'Keep automations, contact lists, and click analytics cleanly isolated per client account—without juggling browser profiles.',
    bullets: [
      'Dedicated Workspaces per client IG handle',
      'Reusable DM templates across client launches',
      'Transparent flat monthly pricing with no per-contact tax',
    ],
    previewTitle: 'Active Agency Workspaces',
    previewMetric: '5 workspaces live',
    previewRows: [
      { name: '@maison.verre', tag: '12 flows', time: '4,210 DMs' },
      { name: '@dr.ananya.clinic', tag: '6 flows', time: '1,890 DMs' },
      { name: '@solstice.roasters', tag: '9 flows', time: '3,140 DMs' },
    ],
  },
]

export const NICHES = [
  'Creators & Educators',
  'Fashion & Styling',
  'Photography & LUTs',
  'Coaching & Consulting',
  'Courses & Templates',
  'Beauty & Skincare',
  'Fitness & Wellness',
  'Food & Recipes',
  'Travel Guides',
  'Real Estate',
  'Finance & Newsletters',
  'Art & Prints',
  'Music & Releases',
  'Local Studios',
  'Hospitality',
  'Tech & Indie SaaS',
  'Affiliates & Curators',
  'Pet Brands',
]

export const HOW_IT_WORKS_STEPS = [
  {
    step: '01',
    title: 'Connect via official Meta OAuth',
    description:
      'Authorize your Instagram Business or Creator account in one tap. Built strictly on the official Instagram Graph API—no password sharing, no risky extensions.',
    meta: 'Meta Tech Provider',
  },
  {
    step: '02',
    title: 'Pick a post, keyword & warm DM',
    description:
      'Choose a Reel, Story, next post, or every post. Type up to 20 trigger words (or Any Word) and preview the exact message on a live iPhone frame.',
    meta: 'Under 90 seconds',
  },
  {
    step: '03',
    title: 'Grow leads & clicks around the clock',
    description:
      'Influexa replies in under a second—nights, weekends, and launch spikes—while logging clicks, CTR, and captured emails cleanly.',
    meta: '24/7 autopilot',
  },
]

export const COMPARISON_POINTS = {
  manual: [
    'Hours of delay while commenters lose interest and scroll away',
    'Overnight Reel momentum cools down before morning coffee',
    'Sending followers to “link in bio” drops up to 80% of clicks',
    'Copy-pasting links manually risks Instagram rate-limit flags',
  ],
  influexa: [
    'Personal-sounding DM arrives 0.4 seconds after their comment',
    'Works 24/7 across weekends, launches, and time zones',
    'Rotating public comment replies keep your thread organic',
    'Official Meta Graph API with built-in Contacts CRM & analytics',
  ],
}

export const CAPABILITY_HIGHLIGHTS = [
  {
    id: 'analytics',
    eyebrow: 'Telemetry',
    title: 'Calm, actionable DM analytics',
    description:
      'Track DMs sent, link clicks, captured emails, CTR, and peak engagement hours without drowning in spreadsheets.',
    metrics: [
      { label: 'DMs Sent', value: '3,412' },
      { label: 'Link Clicks', value: '2,894' },
      { label: 'Avg. CTR', value: '84.8%' },
    ],
  },
  {
    id: 'email-gate',
    eyebrow: 'Owned Audience',
    title: 'Email Gate & built-in Contacts CRM',
    description:
      'Collect verified emails directly inside Instagram DMs, store every lead in your contact ledger, and export clean CSVs anytime.',
    pill: 'Saved to your contacts & CSV ready',
  },
  {
    id: 'rewind',
    eyebrow: 'Recovery',
    title: 'Rewind past comments',
    description:
      'Post went viral before you turned automation on? Trigger Rewind to message recent commenters retroactively in one click.',
    pill: '+128 missed leads recovered',
  },
  {
    id: 'workspaces',
    eyebrow: 'Multi-Brand',
    title: 'Isolated Workspaces',
    description:
      'Manage your personal brand, studio storefront, or up to 5 client accounts from one quiet dashboard.',
    pill: 'Instant account switching',
  },
]

export const COMPACT_CAPABILITIES = [
  {
    title: 'Up to 5 rotating public replies',
    detail: 'Vary your public comment responses automatically so every reply reads human.',
  },
  {
    title: '20 keywords or Any-Word mode',
    detail: 'Match exact phrases, typos, or reply to every comment on a launch post.',
  },
  {
    title: 'Next-post & Every-post rules',
    detail: 'Pre-arm an automation before publishing or run an evergreen funnel grid-wide.',
  },
  {
    title: 'Opening message warmup',
    detail: 'Send a brief personal greeting before delivering your link card or prompt.',
  },
  {
    title: 'Link click tracking',
    detail: 'See which Reel, Story, or DM keyword actually drove clicks and signups.',
  },
  {
    title: 'Ready-made DM templates',
    detail: 'Start from curated editorial copy for guides, gear lists, bookings, and codes.',
  },
  {
    title: 'One-click CSV export',
    detail: 'Your subscriber list belongs to you—import easily into Kit, Mailchimp, or Flodesk.',
  },
  {
    title: 'Zero per-contact pricing traps',
    detail: 'Predictable flat monthly plans that never penalize you for growing your list.',
  },
]

export const CREATOR_STORIES = [
  {
    quote:
      '“I moved off bloated flowchart tools in ten minutes. One weekend Reel drove 1,900 newsletter signups while I was completely offline.”',
    name: 'Elena Vance',
    role: 'Visual Essayist • 180K',
    outcome: '+1,900 leads',
  },
  {
    quote:
      '“Our skincare restock Reels used to drown in ‘link?’ comments. Now every single person gets the shade guide and 15% code in half a second.”',
    name: 'Marcus & Co',
    role: 'Botanical Studio • 94K',
    outcome: '81% DM open rate',
  },
  {
    quote:
      '“Cleanest interface in the creator stack. It feels like Notion met Instagram DMs—calm, fast, and genuinely pleasant to work inside.”',
    name: 'Priya Nair',
    role: 'Creative Director & Coach',
    outcome: '$14.2k / mo',
  },
]

export const PRICING_PLANS = [
  {
    id: 'free',
    name: 'Creator Free',
    tagline: 'Everything you need to launch your first calm DM funnel.',
    monthlyPrice: 0,
    annualPrice: 0,
    featured: false,
    cta: 'Start Free',
    features: [
      '1,000 automated DMs / month',
      'Unlimited automations & keywords',
      'Reels, Posts, Stories & DM triggers',
      'Rotating public comment replies',
      'All 1-click editorial templates',
    ],
  },
  {
    id: 'pro',
    name: 'Studio Pro',
    tagline: 'For growing creators capturing emails and tracking link revenue.',
    monthlyPrice: 15,
    annualPrice: 12,
    featured: true,
    badge: 'Most Popular',
    cta: 'Start 14-Day Free Trial',
    features: [
      '10,000 automated DMs / month',
      'Email Gate + built-in Contacts CRM',
      'Rewind (message past commenters)',
      'Full link click & hour analytics',
      'One-click CSV export & priority sync',
    ],
  },
  {
    id: 'growth',
    name: 'Atelier Agency',
    tagline: 'For boutique brands & studios managing multiple Instagram accounts.',
    monthlyPrice: 32,
    annualPrice: 26,
    featured: false,
    cta: 'Upgrade to Atelier',
    features: [
      'Unlimited DMs & contacts',
      'Up to 5 isolated client Workspaces',
      'Shared team templates & handoff',
      'Follow prompt + custom brand tone',
      'Dedicated onboarding support',
    ],
  },
]

export const FAQ_ITEMS = [
  {
    question: 'What is Influexa and how fast can I set it up?',
    answer:
      'Influexa is an editorial-first Instagram DM automation studio. Instead of wiring complex flowcharts, you connect your Instagram account, pick a Reel, Post, or Story, choose a trigger keyword, and write your reply with a live phone preview—typically in under 90 seconds.',
  },
  {
    question: 'Is Influexa safe for my Instagram account?',
    answer:
      'Yes. Influexa connects exclusively via Meta’s official Instagram Graph API using OAuth login. We never ask for your Instagram password, never use browser extensions, and respect official Meta rate limits so your account stays 100% compliant.',
  },
  {
    question: 'How does Influexa compare to ManyChat or other DM tools?',
    answer:
      'Traditional tools are built around dense multi-channel node builders and often charge extra as your contact count grows. Influexa focuses 100% on calm, high-converting Instagram automations with unlimited flows even on the Free plan and flat monthly pricing.',
  },
  {
    question: 'Can I collect email addresses directly inside Instagram DMs?',
    answer:
      'Yes—with Email Gate on Studio Pro and Atelier Agency, Influexa asks commenters for their email inside the DM conversation before delivering your link or download. Every email is stored in your Contacts CRM and ready for CSV export.',
  },
  {
    question: 'Will automated replies look robotic or spammy?',
    answer:
      'No. You write every message in your own voice, optionally add a warm opening greeting, and rotate up to 5 different public comment replies. DMs are only sent to people who actively commented on or messaged your content.',
  },
  {
    question: 'What is Rewind and when should I use it?',
    answer:
      'If a Reel takes off before you set up an automation, Rewind lets you retroactively send your DM flow to people who already commented on that post—recovering missed clicks and leads automatically.',
  },
  {
    question: 'Which Instagram account types are supported?',
    answer:
      'Meta’s official API supports Instagram Professional accounts (both Creator and Business profiles) linked to a Facebook Page. Personal Instagram profiles can be switched to a free Creator account in seconds inside Instagram settings.',
  },
]

export const FOOTER_COLUMNS = [
  {
    heading: 'Product',
    links: [
      { label: 'Reel Comment Triggers', href: '#triggers' },
      { label: 'Story Reply Flows', href: '#triggers' },
      { label: 'Email Gate & CRM', href: '#capabilities' },
      { label: 'Rewind Recovery', href: '#capabilities' },
      { label: 'Pricing', href: '#pricing' },
    ],
  },
  {
    heading: 'Playbooks',
    links: [
      { label: 'Send Links in DMs', href: '#playbooks' },
      { label: 'Lead Magnet Drops', href: '#playbooks' },
      { label: 'Discount Codes', href: '#playbooks' },
      { label: 'Discovery Call Booking', href: '#playbooks' },
      { label: 'Giveaway Flows', href: '#playbooks' },
    ],
  },
  {
    heading: 'Who It’s For',
    links: [
      { label: 'Solo Creators', href: '#audience' },
      { label: 'Boutique Brands', href: '#audience' },
      { label: 'Studios & Agencies', href: '#audience' },
      { label: 'Creator Stories', href: '#stories' },
    ],
  },
  {
    heading: 'Resources',
    links: [
      { label: 'Meta API Safety Guide', href: '#faq' },
      { label: 'Editorial DM Copybook', href: '#playbooks' },
      { label: 'FAQ', href: '#faq' },
      { label: 'Support', href: '#cta' },
    ],
  },
]
