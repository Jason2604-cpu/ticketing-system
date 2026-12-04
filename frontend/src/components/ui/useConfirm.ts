import { useContext } from 'react'
import { ConfirmContext } from './confirmContext'

/**
 * The in-app replacement for the browser's confirm(): resolves true when the user confirms,
 * false on Cancel, Escape or a click outside.
 *
 *   if (await confirm({ title: 'Remove user', message, confirmLabel: 'Remove', tone: 'danger' })) remove.mutate()
 */
export function useConfirm() {
  const ctx = useContext(ConfirmContext)
  if (!ctx) throw new Error('useConfirm must be used inside <ConfirmProvider>')
  return ctx
}
