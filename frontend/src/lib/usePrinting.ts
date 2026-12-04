import { useEffect, useState } from 'react'
import { flushSync } from 'react-dom'

/**
 * True while the browser is printing (the Analytics / Reports "PDF" button is window.print()).
 *
 * Charts use Recharts' ResponsiveContainer, which measures its box on screen and doesn't re-measure
 * for paper, so a printed chart kept its on-screen width. While this is true, ReportView draws each
 * chart at a fixed paper width instead. The update is flushed synchronously in `beforeprint`, so the
 * print layout already has the paper-sized charts.
 */
export function usePrinting(): boolean {
  const [printing, setPrinting] = useState(() => typeof window !== 'undefined' && !!window.matchMedia?.('print').matches)
  useEffect(() => {
    const start = () => flushSync(() => setPrinting(true))
    const stop = () => setPrinting(false)
    const mq = window.matchMedia?.('print')
    const onChange = (e: MediaQueryListEvent) => (e.matches ? start() : stop())
    window.addEventListener('beforeprint', start)
    window.addEventListener('afterprint', stop)
    mq?.addEventListener?.('change', onChange)
    return () => {
      window.removeEventListener('beforeprint', start)
      window.removeEventListener('afterprint', stop)
      mq?.removeEventListener?.('change', onChange)
    }
  }, [])
  return printing
}
