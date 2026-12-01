import { useId } from 'react'
import type { Catalog, RegistryEntry } from '../types.ts'
import { RegistryPicker } from './RegistryPicker.tsx'
import { ResourceIdPicker } from './ResourceIdPicker.tsx'

export interface PickerRequest {
  title: string
  kind: string
  value: string
  trigger: string
  registry?: 'items' | 'entities'
  entries?: RegistryEntry[]
  validId?: (value: string) => boolean
  onChoose: (value: string) => void
}

export type OpenPicker = (request: PickerRequest) => void

export function PickerField({ open, ...request }: Omit<PickerRequest, 'trigger'> & { open: OpenPicker }) {
  const trigger = useId()
  return <button id={trigger} type="button" className="mc-button picker-field" aria-haspopup="dialog"
    aria-controls="quest-wizard-picker"
    aria-label={request.value ? request.title + ': ' + request.value : request.title}
    onClick={() => open({ ...request, trigger })}>
    <span>{request.value || request.title}</span><span aria-hidden="true">…</span>
  </button>
}

export function ValuePicker({ request, catalog, epoch, onChoose }: {
  request: PickerRequest; catalog: Catalog; epoch: number; onChoose: (value: string) => void
}) {
  if (request.registry) {
    return <RegistryPicker label={request.title} value={request.value} kind={request.registry}
      catalog={catalog} epoch={epoch} panel onChange={onChoose} />
  }
  return <ResourceIdPicker kind={request.kind} entries={request.entries ?? []} value={request.value}
    validId={request.validId} onChoose={onChoose} />
}

export function idEntries(ids: string[]): RegistryEntry[] {
  return ids.map(id => ({ id, name: id }))
}
