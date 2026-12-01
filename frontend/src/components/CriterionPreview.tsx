import {useEffect, useMemo, useState} from 'react'
import type {Catalog, Criterion} from '../types.ts'
import {criterionFrames} from '../lib/criteria.ts'
import {ItemIcon} from './ItemIcon.tsx'

export function CriterionPreview({criterion, catalog, iconFallback, epoch = 0, subtitle}:
  {criterion: Criterion; catalog?: Catalog; iconFallback?: string; epoch?: number; subtitle?: string}) {
  const frames = useMemo(() => criterionFrames(criterion, catalog), [criterion, catalog])
  const [tick, setTick] = useState(0)
  useEffect(() => {
    if (frames.length < 2) {
      return
    }
    const timer = window.setInterval(() => setTick(current => current + 1), 2000)
    return () => window.clearInterval(timer)
  }, [frames.length])
  const frame = frames[tick % frames.length]
  return <>
    {iconFallback && <ItemIcon id={frame.itemId ?? iconFallback} epoch={epoch}/>}
    <span title={frames.map(entry => entry.label).join('\n')}>
      {subtitle ? <><strong>{frame.label}</strong><small>{subtitle}</small></> : frame.label}
    </span>
  </>
}
