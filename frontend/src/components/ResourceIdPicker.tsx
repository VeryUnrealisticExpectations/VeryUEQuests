import { useState } from 'react'
import type { RegistryEntry } from '../types.ts'
import { filterRegistry, isRegistryId } from '../lib/registryPicker.ts'

export interface PickerGroup {
  label?: string
  tone: 'fields' | 'presence' | 'tags'
  entries: RegistryEntry[]
}

export function ResourceIdPicker({ kind, entries, groups, value, onChoose, validId = isRegistryId }:
  { kind: string; entries: RegistryEntry[]; groups?: PickerGroup[]; value: string; onChoose: (id: string) => void; validId?: (id: string) => boolean }) {
  const [query, setQuery] = useState('')
  const raw = query.trim()
  const matchingGroups = groups?.map(group => ({ ...group, entries: filterRegistry(group.entries, raw) }))
    .filter(group => group.entries.length)
  const matches = matchingGroups ? matchingGroups.flatMap(group => group.entries) : filterRegistry(entries, raw)
  const exactMatch = matches.find(entry => entry.id === raw)
  const canEnterId = validId(raw)
  const search = `Search ${kind}${groups ? '' : ' or enter an ID'}`
  const resultButtons = (results: RegistryEntry[]) => results.map(({ id, name }) =>
    <button key={id} type="button" className="mc-button wizard-result-button"
      aria-pressed={id === value} onClick={() => onChoose(id)}>
      <span>{name}</span>{name !== id && <small>{id}</small>}
    </button>)
  return <>
    <label className="field"><span className="sr-only">{search}</span>
      <input type="search" data-panel-focus placeholder={search} value={query} spellCheck={false}
        onChange={event => setQuery(event.target.value)}
        onKeyDown={event => {
          if (event.key !== 'Enter') {
            return
          }
          event.preventDefault()
          if (exactMatch || matches.length === 1) {
            onChoose((exactMatch ?? matches[0]).id)
          } else if (canEnterId) {
            onChoose(raw)
          }
        }} />
    </label>
    <div className="wizard-search-results">
      {matchingGroups ? matchingGroups.map(group => <div key={group.tone} className="wizard-option-group" data-tone={group.tone}>
        {group.label && <h3>{group.label}</h3>}
        {resultButtons(group.entries)}
      </div>) : resultButtons(matches)}
      {!matches.length && <p className="muted">No matching {kind}.</p>}
    </div>
    {canEnterId && !exactMatch && <button type="button" className="mc-button" onClick={() => onChoose(raw)}>Use {raw}</button>}
  </>
}
