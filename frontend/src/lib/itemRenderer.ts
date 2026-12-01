import { BoundedCache } from './boundedCache.ts'
import { flatItemThumbnail } from './flatItemThumbnail.ts'
import { INVENTORY_VISIBLE_ROWS } from './registryPicker.ts'
import { aborted, ThumbnailScheduler } from './thumbnailScheduler.ts'
import type { ThumbnailPriority } from './thumbnailScheduler.ts'
import type { PreparedAssets, VirtualHandler } from 'block-model-renderer'
import type { RegistryEntry } from '../types.ts'
import rendererAssetsUrl from '../../node_modules/block-model-renderer/assets.zip?url'

interface Session { revision: string; version: string; controller: AbortController; assets?: Promise<PreparedAssets> }
let epoch = 0
let session: Session | undefined
const thumbnails = new BoundedCache<string, string>(4 * 1024 * 1024, 256)
const scheduler = new ThumbnailScheduler<string>()
const preparation = new ThumbnailScheduler<string | undefined>(6)
const listeners = new Set<() => void>()
export const iconPriority = { graph: 1, dialog: 2, inventory: 3, highlighted: 4 } as const
export function cachedItemThumbnail(id: string, kind: 'item' | 'block', assetEpoch: number): string | undefined {
  return thumbnails.peek(`${assetEpoch}:${kind}:${id}`)
}

export function subscribeRenderer(listener: () => void): () => void { listeners.add(listener); return () => { listeners.delete(listener) } }
export function rendererEpoch(): number { return epoch }

export function setRendererAssets(revision: string, version: string): number {
  if (session?.revision === revision && session.version === version) {
    return epoch
  }
  const previous = session
  const previousAssets = previous?.assets
  previous?.controller.abort(); preparation.clear(); scheduler.clear(); thumbnails.clear()
  // Disposal is queued behind any active render, since the library shares textures within a session.
  if (previousAssets) {
    void Promise.all([preparation.idle(), scheduler.idle()]).then(async () => {
      const assets = await previousAssets.catch(() => undefined)
      if (assets) {
        (await import('block-model-renderer')).disposeCache(assets)
      }
    }).catch(() => undefined)
  }
  session = { revision, version, controller: new AbortController() }
  void assets(session).catch(() => undefined)
  epoch++; listeners.forEach(listener => listener())
  return epoch
}

function assets(current: Session): Promise<PreparedAssets> {
  if (current.assets) {
    return current.assets
  }
  const pending = (async () => {
    const archive = fetch(`/api/assets/item-models?${new URLSearchParams({ revision: current.revision })}`, {
      signal: current.controller.signal, cache: 'force-cache',
    }).then(response => response.ok ? response.arrayBuffer() : undefined).catch(() => undefined)
    const [renderer, THREE, modelArchive] = await Promise.all([
      import('block-model-renderer'), import('three'), archive,
    ])
    renderer.configure({ THREE, assetsUrl: rendererAssetsUrl })
    const options = { cache: true, version: current.version }
    if (current.controller.signal.aborted) {
      throw aborted()
    }
    const resourceCache = new BoundedCache<string, Uint8Array | null>(8 * 1024 * 1024, 1024)
    const resourcesInFlight = new Map<string, Promise<Uint8Array | null>>()
    const resource = async (endpoint: 'file' | 'list', path: string) => {
      const query = new URLSearchParams({ path, revision: current.revision })
      const response = await fetch(`/api/assets/${endpoint}?${query}`, { signal: current.controller.signal, cache: 'force-cache' })
      if (response.status === 404 && endpoint === 'file') {
        return null
      }
      if (!response.ok) {
        throw new Error('Could not read the game resources.')
      }
      return response
    }
    const resources: VirtualHandler = {
      read(path) {
        if (!path.startsWith('assets/')) {
          return null
        }
        const cached = resourceCache.get(path)
        if (cached !== undefined) {
          return cached
        }
        const inFlight = resourcesInFlight.get(path)
        if (inFlight) {
          return inFlight
        }
        const pending = resource('file', path).then(async response => {
          const contents = response ? new Uint8Array(await response.arrayBuffer()) : null
          resourceCache.set(path, contents, (contents?.byteLength ?? 0) + path.length * 2 + 128)
          return contents
        })
        resourcesInFlight.set(path, pending)
        return pending.finally(() => resourcesInFlight.delete(path))
      },
      async list(path) { return (await resource('list', path))!.json() },
    }
    if (modelArchive) {
      try {
        const bundled = await renderer.zipAssets(modelArchive)
        const usesSeparateTexture = (path: string) => /^assets\/[^/]+\/textures\/gui(?:\/|$)/.test(path)
        return await renderer.prepareAssets({
          ...bundled,
          read: path => usesSeparateTexture(path) ? resources.read(path) : bundled.read(path),
          list: path => usesSeparateTexture(path) ? resources.list(path) : bundled.list(path),
        }, options)
      } catch {
        // Continue with individual resources when an archive cannot be prepared.
      }
    }
    return renderer.prepareAssets(resources, options)
  })()
  current.assets = pending
  void pending.catch(() => {
    if (current.assets === pending) {
      current.assets = undefined
    }
  })
  return pending
}

export async function itemThumbnail(id: string, kind: 'item' | 'block', signal: AbortSignal, priority: ThumbnailPriority = 0): Promise<string> {
  if (signal.aborted) {
    throw aborted()
  }
  const current = session, key = `${epoch}:${kind}:${id}`
  if (!current) {
    throw new Error('Game assets are not connected.')
  }
  const cached = thumbnails.get(key)
  if (cached) {
    return cached
  }
  if (kind === 'item') {
    const flat = await preparation.request(key, async () => {
      const [renderer, prepared] = await Promise.all([import('block-model-renderer'), assets(current)])
      if (current.controller.signal.aborted) {
        throw aborted()
      }
      const thumbnail = await flatItemThumbnail(renderer, prepared, id, current.version)
      if (thumbnail) {
        rememberThumbnail(current, key, thumbnail)
      }
      return thumbnail
    }, signal, priority)
    if (flat) {
      return flat
    }
  }
  return scheduler.request(key, async () => {
    const ready = thumbnails.get(key)
    if (ready) {
      return ready
    }
    if (current.controller.signal.aborted) {
      throw aborted()
    }
    const prepared = await assets(current)
    if (current.controller.signal.aborted) {
      throw aborted()
    }
    const renderer = await import('block-model-renderer')
    const canvas = document.createElement('canvas')
    const options = { id, assets: prepared, canvas, width: 64, height: 64 }
    if (kind === 'block') {
      await renderer.renderBlock(options)
    } else {
      await renderer.renderItem(options)
    }
    if (current.controller.signal.aborted) {
      throw aborted()
    }
    const thumbnail = canvas.toDataURL('image/png')
    rememberThumbnail(current, key, thumbnail)
    return thumbnail
  }, signal, priority)
}

function rememberThumbnail(current: Session, key: string, thumbnail: string) {
  if (session === current) {
    thumbnails.set(key, thumbnail, thumbnail.length * 2 + key.length * 2 + 128)
  }
}

export function warmInventoryIcons(items: readonly RegistryEntry[]): () => void {
  const controller = new AbortController()
  const visible = items.slice(0, 9 * INVENTORY_VISIBLE_ROWS)
  const useIdle = typeof window.requestIdleCallback === 'function'
  let index = 0
  let handle: number
  const schedule = () => {
    if (controller.signal.aborted || index >= visible.length) {
      return
    }
    const next = () => {
      const rows = visible.slice(index, index + 9)
      index += rows.length
      void Promise.allSettled(rows.map(item => itemThumbnail(item.id, 'item', controller.signal))).then(schedule)
    }
    handle = useIdle ? window.requestIdleCallback(next, { timeout: 500 }) : window.setTimeout(next, 75)
  }
  schedule()
  return () => {
    controller.abort()
    if (useIdle) {
      window.cancelIdleCallback(handle)
    } else {
      window.clearTimeout(handle)
    }
  }
}
