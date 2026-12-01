import { useEffect, useRef, useState } from 'react'
import { cachedItemThumbnail, iconPriority, itemThumbnail } from '../lib/itemRenderer.ts'
import { ThumbnailQueueFullError } from '../lib/thumbnailScheduler.ts'
import { SquareSpinner } from './SquareSpinner.tsx'

export function ItemIcon({ id, epoch, kind = 'item', viewportPriority }: {
  id: string; epoch: number; kind?: 'item' | 'block'; viewportPriority?: number
}) {
  const [thumbnail, setThumbnail] = useState<{ key: string; url?: string; failed?: boolean }>()
  const ref = useRef<HTMLSpanElement>(null)
  const priorityRef = useRef(viewportPriority)
  const key = `${epoch}:${kind}:${id}`
  const managed = viewportPriority !== undefined
  const visible = !managed || viewportPriority > 0
  useEffect(() => { priorityRef.current = viewportPriority }, [viewportPriority])
  useEffect(() => {
    if (!visible) {
      return
    }
    const controller = new AbortController()
    let requested = false
    let retry: ReturnType<typeof setTimeout> | undefined
    const request = () => {
      if (requested) {
        return
      }
      requested = true
      const priority = ref.current?.closest('dialog[open]') ? iconPriority.dialog : iconPriority.graph
      itemThumbnail(id, kind, controller.signal, () => priorityRef.current ?? priority)
        .then(url => { if (!controller.signal.aborted) { setThumbnail({ key, url }) } })
        .catch(error => {
          if (controller.signal.aborted) {
            return
          }
          if (error instanceof ThumbnailQueueFullError) { requested = false; retry = setTimeout(request, 100) }
          else {
            setThumbnail({ key, failed: true })
          }
        })
    }
    let observer: IntersectionObserver | undefined
    if (managed) {
      request()
    } else if (ref.current) {
      observer = new IntersectionObserver(entries => {
        if (entries.some(entry => entry.isIntersecting)) {
          request()
          observer?.disconnect()
        }
      }, { rootMargin: '64px' })
      observer.observe(ref.current)
    }
    return () => { controller.abort(); observer?.disconnect(); clearTimeout(retry) }
  }, [id, kind, key, managed, visible])
  const current = thumbnail?.key === key ? thumbnail : undefined
  const url = current?.url ?? cachedItemThumbnail(id, kind, epoch)
  const failed = !url && current?.failed
  return <span ref={ref} className={`item-icon ${url ? '' : 'icon-placeholder'} ${failed ? 'unavailable' : ''}`}
    title={failed ? `Model unavailable: ${id}` : undefined} aria-hidden="true">
    {url ? <img src={url} alt="" draggable={false} style={{ width: '100%', height: '100%', objectFit: 'contain' }} />
      : failed ? '?' : <SquareSpinner />}
  </span>
}
