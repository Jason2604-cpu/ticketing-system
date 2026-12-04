import { createContext } from 'react'

export type ConfirmOptions = {
  title: string
  message: string
  /** Text of the confirming button, e.g. "Remove". Defaults to "Confirm". */
  confirmLabel?: string
  /** "danger" paints the confirming button red (deletes, removals). */
  tone?: 'danger' | 'default'
}

export const ConfirmContext = createContext<((opts: ConfirmOptions) => Promise<boolean>) | undefined>(undefined)
