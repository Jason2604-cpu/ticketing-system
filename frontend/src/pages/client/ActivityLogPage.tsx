import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { ChevronLeft, ChevronRight, ScrollText, Search } from 'lucide-react'
import { Topbar } from '../../components/layout/Topbar'
import { Page } from '../../components/layout/AppShell'
import { Card } from '../../components/ui/Card'
import { Button } from '../../components/ui/Button'
import { Input } from '../../components/ui/Input'
import { SelectMenu } from '../../components/ui/SelectMenu'
import { GenericBadge } from '../../components/ui/Badge'
import { Alert, EmptyState } from '../../components/ui/Misc'
import { Table, Td, Th, Tr } from '../../components/ui/Table'
import { companyAuditApi, type CompanyAuditFilters } from '../../api/audit'
import { errorMessage } from '../../lib/api'
import { formatDateOnly } from '../../lib/format'
import type { CompanyAuditCategory, CompanyAuditEvent } from '../../types'

const PAGE_SIZE = 50

const CATEGORIES: { value: CompanyAuditCategory; label: string }[] = [
  { value: 'TICKETS', label: 'Tickets' },
  { value: 'TEAM', label: 'Team members' },
  { value: 'ASSETS', label: 'Equipment' },
  { value: 'AUTOMATION', label: 'Automation' },
  { value: 'SECURITY', label: 'Sign-ins and security' },
]

const WHO: Record<CompanyAuditEvent['actorType'], string> = {
  SUPPORT: 'Support team',
  COMPANY_ADMIN: 'Company Admin',
  MEMBER: 'Member',
  SYSTEM: 'Automatic',
  UNKNOWN: 'Sign-in attempt',
}

const humanAction = (action: string) =>
  action.toLowerCase().replace(/_/g, ' ').replace(/^./, (c) => c.toUpperCase())

const tone = (e: CompanyAuditEvent): 'gray' | 'red' | 'green' | 'blue' | 'purple' => {
  if (e.level === 'WARN') return 'red'
  if (e.category === 'SECURITY') return 'purple'
  if (e.action.includes('DELETED')) return 'red'
  if (e.action.includes('CREATED')) return 'green'
  return 'blue'
}

/**
 * Company Admin → Activity log (Enterprise plans). Changes to the company's tickets, team,
 * equipment and automation, and its own users' sign-ins. Support-team members appear by name
 * only; internal notes appear as "added", never with their text. The server applies all of that,
 * so this page only displays what it is sent.
 */
export default function ActivityLogPage() {
  const [category, setCategory] = useState<CompanyAuditCategory | ''>('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)

  const filters: CompanyAuditFilters = useMemo(() => ({
    category: category || undefined, from: from || undefined, to: to || undefined, q: q || undefined,
  }), [category, from, to, q])

  const data = useQuery({
    queryKey: ['company-audit', filters, page],
    queryFn: () => companyAuditApi.list(filters, page, PAGE_SIZE),
    refetchInterval: false,
    staleTime: 30_000,
  })

  const applyFilter = (fn: () => void) => { fn(); setPage(0) }
  const rows = data.data?.events ?? []
  const total = data.data?.totalElements ?? 0
  const totalPages = data.data?.totalPages ?? 0
  const anyFilter = !!(category || from || to || q)
  const since = data.data?.since

  return (
    <>
      <Topbar
        title="Activity Log"
        subtitle={since ? `Everything recorded for your company since ${formatDateOnly(since.slice(0, 10))}` : 'Everything recorded for your company'}
        search={false}
        newTicket={false}
      />
      <Page>
        <Card className="mb-4 p-3">
          <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
            <div className="relative flex-1">
              <Search size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" />
              <Input className="pl-9" placeholder="Search by person or action…" value={q} onChange={(e) => applyFilter(() => setQ(e.target.value))} />
            </div>
            <SelectMenu
              className="lg:w-56"
              value={category}
              onChange={(v) => applyFilter(() => setCategory(v === 'ALL' ? '' : (v as CompanyAuditCategory)))}
              placeholder="Everything"
              options={[{ value: 'ALL', label: 'Everything' }, ...CATEGORIES]}
            />
            <div className="flex items-center gap-2">
              <Input type="date" className="w-40" value={from} onChange={(e) => applyFilter(() => setFrom(e.target.value))} aria-label="From date" />
              <span className="text-sm text-muted">to</span>
              <Input type="date" className="w-40" value={to} onChange={(e) => applyFilter(() => setTo(e.target.value))} aria-label="To date" />
            </div>
          </div>
          {anyFilter && (
            <div className="mt-2 flex items-center gap-3 px-1 text-xs text-muted">
              <span>{total.toLocaleString()} matching event{total === 1 ? '' : 's'}</span>
              <button className="font-medium text-brand-600 hover:underline" onClick={() => applyFilter(() => { setCategory(''); setFrom(''); setTo(''); setQ('') })}>
                Clear filters
              </button>
            </div>
          )}
        </Card>

        {data.isError ? (
          <Alert tone="error">{errorMessage(data.error)}</Alert>
        ) : data.isLoading ? (
          <Card><div className="p-10 text-center text-sm text-muted">Loading activity…</div></Card>
        ) : rows.length === 0 ? (
          <Card>
            <EmptyState
              icon={<ScrollText size={22} />}
              title={anyFilter ? 'Nothing matches those filters' : 'Nothing recorded yet'}
              hint={anyFilter ? 'Try widening the date range or choosing Everything.' : 'Sign-ins and changes to your tickets, team and equipment will appear here.'}
            />
          </Card>
        ) : (
          <>
            <Card className="overflow-hidden">
              <div className="overflow-x-auto">
                <Table>
                  <thead className="bg-gray-50/60">
                    <tr><Th>When</Th><Th>Action</Th><Th>Who</Th><Th>Details</Th><Th>IP</Th></tr>
                  </thead>
                  <tbody>{rows.map((e) => <ActivityRow key={e.id} e={e} />)}</tbody>
                </Table>
              </div>
            </Card>
            <div className="mt-4 flex items-center justify-between">
              <p className="text-sm text-muted">
                Showing {(page * PAGE_SIZE + 1).toLocaleString()}–{Math.min((page + 1) * PAGE_SIZE, total).toLocaleString()} of {total.toLocaleString()}
              </p>
              <div className="flex items-center gap-2">
                <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}><ChevronLeft size={15} /> Previous</Button>
                <span className="text-sm text-muted">Page {page + 1} of {Math.max(totalPages, 1)}</span>
                <Button size="sm" variant="secondary" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>Next <ChevronRight size={15} /></Button>
              </div>
            </div>
          </>
        )}
      </Page>
    </>
  )
}

function ActivityRow({ e }: { e: CompanyAuditEvent }) {
  const when = new Date(e.createdAt)
  return (
    <Tr>
      <Td>
        <p className="whitespace-nowrap text-sm">{when.toLocaleDateString()}</p>
        <p className="whitespace-nowrap text-xs text-muted">{when.toLocaleTimeString()}</p>
      </Td>
      <Td><GenericBadge tone={tone(e)}>{humanAction(e.action)}</GenericBadge></Td>
      <Td>
        <p className="whitespace-nowrap text-sm font-medium">{e.actorName ?? e.actorEmail ?? WHO[e.actorType]}</p>
        <p className="whitespace-nowrap text-xs text-muted">{WHO[e.actorType]}{e.actorEmail && e.actorName ? ` · ${e.actorEmail}` : ''}</p>
      </Td>
      <Td><span className="line-clamp-2 max-w-md text-sm text-gray-700">{e.details ?? '—'}</span></Td>
      <Td><span className="whitespace-nowrap font-mono text-xs text-muted">{e.ipAddress ?? '—'}</span></Td>
    </Tr>
  )
}
