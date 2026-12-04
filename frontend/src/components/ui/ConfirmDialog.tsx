import { useCallback, useRef, useState, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { Modal } from './Modal'
import { Button } from './Button'
import { ConfirmContext, type ConfirmOptions } from './confirmContext'

/**
 * One confirm dialog for the whole app (see useConfirm). Rendered at body level, after everything
 * else, so it always sits above the modal it was opened from (e.g. Remove inside Edit User);
 * Modal's Escape handling closes only the top-most dialog.
 */
export function ConfirmProvider({ children }: { children: ReactNode }) {
  const [opts, setOpts] = useState<ConfirmOptions | null>(null)
  const resolver = useRef<((ok: boolean) => void) | null>(null)

  const confirm = useCallback((o: ConfirmOptions) => new Promise<boolean>((resolve) => {
    resolver.current?.(false) // a second request replaces an unanswered one
    resolver.current = resolve
    setOpts(o)
  }), [])

  const finish = useCallback((ok: boolean) => {
    resolver.current?.(ok)
    resolver.current = null
    setOpts(null)
  }, [])
  const cancel = useCallback(() => finish(false), [finish])

  return (
    <ConfirmContext.Provider value={confirm}>
      {children}
      {opts && createPortal(
        <Modal open onClose={cancel} title={opts.title}
          footer={<>
            <Button variant="secondary" onClick={cancel}>Cancel</Button>
            <Button variant={opts.tone === 'danger' ? 'danger' : 'primary'} onClick={() => finish(true)} autoFocus>{opts.confirmLabel ?? 'Confirm'}</Button>
          </>}>
          <p className="whitespace-pre-line text-sm text-gray-700">{opts.message}</p>
        </Modal>,
        document.body,
      )}
    </ConfirmContext.Provider>
  )
}
