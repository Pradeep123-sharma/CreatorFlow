import { Search } from 'lucide-react'
import { EmptyState, PageHeader } from '../components/AdminPrimitives'

export function AdminPayments() {
  return (
    <div className="space-y-5">
      <PageHeader title="Payments" description="Payment management is not yet connected because the backend has no admin payment-list API." />
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        {[
          ['Total payments', 'Unavailable'],
          ['Successful', 'Unavailable'],
          ['Pending', 'Unavailable'],
          ['Failed', 'Unavailable'],
        ].map(([label, value]) => (
          <div key={label} className="rounded-2xl border border-zinc-200 bg-white p-5">
            <p className="text-xs font-semibold text-zinc-500">{label}</p>
            <p className="mt-2 text-xl font-bold text-zinc-400">{value}</p>
          </div>
        ))}
      </div>
      <section className="rounded-2xl border border-zinc-200 bg-white">
        <div className="flex flex-col gap-3 border-b border-zinc-200 p-4 sm:flex-row">
          <label className="relative flex-1">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
            <input disabled placeholder="Search requires a backend payment-list API" className="h-10 w-full rounded-lg border border-zinc-200 pl-9 pr-3 text-sm disabled:bg-zinc-50" />
          </label>
          <select disabled aria-label="Status filter" className="h-10 rounded-lg border border-zinc-200 px-3 text-sm disabled:bg-zinc-50"><option>All statuses</option></select>
        </div>
        <EmptyState title="Admin payment records unavailable" description="Do not use user-scoped APIs or fake transactions. Required backend support: authorized admin payment listing, filters, pagination, and payment detail APIs." />
      </section>
    </div>
  )
}
