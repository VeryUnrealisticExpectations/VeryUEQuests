export type ThumbnailPriority = number | (() => number)

interface Subscriber<T> {
  resolve: (value: T) => void
  reject: (error: unknown) => void
  detach: () => void
  priority: ThumbnailPriority
}
interface Job<T> {
  key: string
  run: () => Promise<T>
  subscribers: Set<Subscriber<T>>
  started: boolean
}

export const aborted = () => new DOMException('Icon request cancelled.', 'AbortError')
export class ThumbnailQueueFullError extends Error { constructor() { super('The visible icon queue is full.') } }

export class ThumbnailScheduler<T> {
  private readonly jobs = new Map<string, Job<T>>()
  private readonly active = new Set<Promise<void>>()
  private readonly parallelism: number

  constructor(parallelism = 1) { this.parallelism = parallelism }

  async idle(): Promise<void> { await Promise.all(this.active) }
  get size() { return this.jobs.size }

  request(key: string, run: () => Promise<T>, signal: AbortSignal, priority: ThumbnailPriority = 0): Promise<T> {
    if (signal.aborted) {
      return Promise.reject(aborted())
    }
    let job = this.jobs.get(key)
    if (!job) {
      if (this.jobs.size >= 256) {
        return Promise.reject(new ThumbnailQueueFullError())
      }
      job = { key, run, subscribers: new Set(), started: false }
      this.jobs.set(key, job)
    }
    const current = job
    return new Promise<T>((resolve, reject) => {
      const cancel = () => {
        subscriber.detach()
        current.subscribers.delete(subscriber)
        reject(aborted())
        if (!current.started && !current.subscribers.size) {
          this.jobs.delete(key)
        }
      }
      const subscriber = { resolve, reject, detach: () => signal.removeEventListener('abort', cancel), priority }
      current.subscribers.add(subscriber)
      signal.addEventListener('abort', cancel, { once: true })
      queueMicrotask(() => this.pump())
    })
  }

  clear() {
    for (const job of this.jobs.values()) {
      for (const subscriber of job.subscribers) {
        subscriber.detach()
        subscriber.reject(aborted())
      }
      job.subscribers.clear()
    }
    this.jobs.clear()
  }

  private pump() {
    while (this.active.size < this.parallelism) {
      const job = this.nextJob()
      if (!job) {
        return
      }
      job.started = true
      const active = this.run(job)
      this.active.add(active)
      void active.then(() => {
        this.active.delete(active)
        this.pump()
      })
    }
  }

  private nextJob(): Job<T> | undefined {
    let next: Job<T> | undefined
    let priority = -Infinity
    for (const job of this.jobs.values()) {
      if (job.started) {
        continue
      }
      for (const subscriber of job.subscribers) {
        const rank = typeof subscriber.priority === 'function' ? subscriber.priority() : subscriber.priority
        if (rank > priority) {
          next = job
          priority = rank
        }
      }
    }
    return next
  }

  private async run(job: Job<T>) {
    try {
      const result = await job.run()
      for (const subscriber of job.subscribers) {
        subscriber.resolve(result)
      }
    } catch (error) {
      for (const subscriber of job.subscribers) {
        subscriber.reject(error)
      }
    } finally {
      for (const subscriber of job.subscribers) {
        subscriber.detach()
      }
      if (this.jobs.get(job.key) === job) {
        this.jobs.delete(job.key)
      }
    }
  }
}
