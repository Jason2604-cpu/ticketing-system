import type { AppNotification } from '../types'

/**
 * Where a notification opens: its own in-app link (Knowledge Base, contracts), else its ticket.
 * Only same-site paths are followed: "//host" is a protocol-relative URL to another site, so it's refused.
 */
export const notificationTarget = (n: AppNotification): string | null =>
  n.link?.startsWith('/') && !n.link.startsWith('//') && !n.link.startsWith('/\\') ? n.link : n.ticketId ? `/tickets/${n.ticketId}` : null
