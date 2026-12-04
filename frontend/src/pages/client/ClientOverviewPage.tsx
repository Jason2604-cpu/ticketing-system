import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { AlertCircle, BarChart3, Bell, CheckCircle2, ChevronRight, CirclePause, LifeBuoy, Loader, MessageSquare, Plus, RefreshCw, UserCheck } from 'lucide-react'
import { Topbar } from '../../components/layout/Topbar'
import { Page } from '../../components/layout/AppShell'
import { StatCard } from '../../components/ui/StatCard'
import { Card, CardBody, CardHeader } from '../../components/ui/Card'
import { PriorityBadge, StatusBadge } from '../../components/ui/Badge'
import { EmptyState } from '../../components/ui/Misc'
import { ticketsApi } from '../../api/tickets'
import { notificationsApi } from '../../api/notifications'
import { useAuth } from '../../auth/useAuth'
import { useFeature } from '../../lib/useFeature'
import { notificationTarget } from '../../lib/notificationTarget'
import { timeAgo } from '../../lib/format'
import type { NotificationType } from '../../types'

const FEED_STYLE: Partial<Record<NotificationType, { icon: React.ReactNode; tone: string }>> = {
  TICKET_RESOLVED: { icon: <CheckCircle2 size={14} />, tone: 'bg-green-100 text-green-600' },
  TICKET_CLOSED: { icon: <CheckCircle2 size={14} />, tone: 'bg-green-100 text-green-600' },
  TICKET_ON_HOLD: { icon: <CirclePause size={14} />, tone: 'bg-purple-100 text-purple-700' },
  TICKET_ASSIGNED_NOTICE: { icon: <UserCheck size={14} />, tone: 'bg-blue-100 text-blue-600' },
  TICKET_REPLY: { icon: <MessageSquare size={14} />, tone: 'bg-brand-100 text-brand-600' },
}

/** Start of the current calendar month, local time. */
const monthStart = () => { const d = new Date(); return new Date(d.getFullYear(), d.getMonth(), 1).getTime() }

export default function ClientOverviewPage() {
  const { user } = useAuth()
  const isCompanyAdmin = user?.role === 'CUSTOMER_ADMIN'
  const hasReporting = useFeature('REPORTING')
  const hasKb = useFeature('KNOWLEDGE_BASE')
  // The backend already scopes this: a member gets only their own tickets, a Company Admin the company's.
  const { data: all = [] } = useQuery({ queryKey: ['tickets', 'all'], queryFn: () => ticketsApi.list() })
  // The Activity Feed is the user's own notifications: real events, with the time they happened.
  const { data: notifications = [] } = useQuery({ queryKey: ['notifications'], queryFn: notificationsApi.list })
  const tickets = all.filter((t) => t.companyId === user?.companyId)

  const open = tickets.filter((t) => t.status === 'OPEN').length
  const inProgress = tickets.filter((t) => t.status === 'IN_PROGRESS' || t.status === 'ON_HOLD').length
  const onHold = tickets.filter((t) => t.status === 'ON_HOLD').length
  const since = monthStart()
  const doneThisMonth = tickets.filter((t) => {
    const at = t.status === 'CLOSED' ? t.closedAt ?? t.resolvedAt : t.status === 'RESOLVED' ? t.resolvedAt : undefined
    return !!at && new Date(at).getTime() >= since
  }).length

  const feed = notifications.slice(0, 5)

  return (
    <>
      <Topbar title="My Overview" />
      <Page>
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          <StatCard label="Open Tickets" value={open} icon={<AlertCircle size={18} />} tone="blue" sub="Awaiting response" />
          <StatCard label="In Progress" value={inProgress} icon={<Loader size={18} />} tone="orange" sub={onHold > 0 ? `Being worked on · ${onHold} on hold` : 'Being worked on'} />
          <StatCard label="Resolved / Closed" value={doneThisMonth} icon={<CheckCircle2 size={18} />} tone="green" sub="This month" />
        </div>

        <div className="mt-4 grid grid-cols-1 gap-4 xl:grid-cols-[3fr_2fr]">
          <Card>
            <CardHeader title="Recent Tickets" action={<Link to="/tickets" className="text-sm font-medium text-brand-600 hover:underline">View all</Link>} />
            <CardBody className="divide-y divide-line">
              {tickets.slice(0, 5).map((t) => (
                <Link key={t.id} to={`/tickets/${t.id}`} className="flex items-center gap-3 py-3 hover:bg-gray-50">
                  <PriorityBadge priority={t.priority} />
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-medium">{t.title}</p>
                    <p className="text-sm text-muted">#{t.id} · {timeAgo(t.createdAt)}</p>
                  </div>
                  <StatusBadge status={t.status} />
                  <ChevronRight size={16} className="text-gray-300" />
                </Link>
              ))}
              {tickets.length === 0 && <EmptyState title="No tickets yet" hint="Submit your first ticket and it will show up here." action={<Link to="/tickets/new"><NewTicketButton /></Link>} />}
            </CardBody>
          </Card>

          <Card>
            <CardHeader title="Activity Feed" />
            <CardBody className="space-y-4">
              {feed.map((n) => {
                const style = FEED_STYLE[n.type] ?? { icon: <Bell size={14} />, tone: 'bg-gray-100 text-gray-600' }
                const to = notificationTarget(n)
                return (
                  <div key={n.id} className="flex items-start gap-3">
                    <span className={`mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full ${style.tone}`}>{style.icon}</span>
                    <div className="min-w-0 flex-1">
                      <p className="text-sm">{n.body}</p>
                      <p className="text-xs text-muted">{timeAgo(n.createdAt)}</p>
                    </div>
                    {to && <Link to={to} className="text-sm font-medium text-brand-600 hover:underline">View</Link>}
                  </div>
                )
              })}
              {feed.length === 0 && <p className="text-sm text-muted">Nothing yet.</p>}
            </CardBody>
          </Card>
        </div>

        <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-3">
          <Link to="/tickets/new" className="rounded-xl border border-brand-200 bg-brand-50 p-5 transition-colors hover:bg-brand-100">
            <Plus size={22} className="text-brand-600" />
            <p className="mt-3 font-semibold">Submit Ticket</p>
            <p className="text-sm text-muted">Report a new issue</p>
          </Link>
          <Link to="/tickets" className="rounded-xl border border-blue-200 bg-blue-50 p-5 transition-colors hover:bg-blue-100">
            <RefreshCw size={22} className="text-blue-600" />
            <p className="mt-3 font-semibold">Check Status</p>
            <p className="text-sm text-muted">View all your tickets</p>
          </Link>
          {isCompanyAdmin && hasReporting ? (
            <Link to="/reports" className="rounded-xl border border-line bg-surface p-5 transition-colors hover:bg-gray-50">
              <BarChart3 size={22} className="text-gray-600" />
              <p className="mt-3 font-semibold">Reports</p>
              <p className="text-sm text-muted">Your company's support history</p>
            </Link>
          ) : hasKb ? (
            <Link to="/help" className="rounded-xl border border-line bg-surface p-5 transition-colors hover:bg-gray-50">
              <LifeBuoy size={22} className="text-gray-600" />
              <p className="mt-3 font-semibold">Help Centre</p>
              <p className="text-sm text-muted">Answers to common questions</p>
            </Link>
          ) : null}
        </div>
      </Page>
    </>
  )
}

function NewTicketButton() {
  return <span className="inline-flex h-9 items-center rounded-lg bg-brand-600 px-4 text-sm font-medium text-white">New ticket</span>
}
