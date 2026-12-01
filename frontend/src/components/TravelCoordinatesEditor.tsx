import type { Catalog, Task } from '../types.ts'
import { integerInput, taskInputId } from '../lib/questWizard.ts'
import type { InputDrafts } from '../lib/questWizard.ts'
import { exactCriterion, exactId } from '../lib/criteria.ts'
import { registryEntries } from '../lib/registryPicker.ts'
import { PickerField } from './ValuePicker.tsx'
import type { OpenPicker } from './ValuePicker.tsx'

export function TravelCoordinatesEditor({ task, rowKey, catalog, inputs, onInput, onPick, onChange }:
  { task: Task; rowKey: string; catalog: Catalog; inputs: InputDrafts;
    onInput: (id: string, text: string) => void; onPick: OpenPicker; onChange: (task: Task) => void }) {
  return <>
    <PickerField title="Choose dimension" kind="dimensions" value={exactId(task.criteria) ?? ''}
      entries={registryEntries(catalog.dimensions ?? [])} open={onPick}
      onChoose={dimension => onChange({ ...task, criteria: exactCriterion(dimension) })} />
    <p className="muted">Both corners are inclusive block coordinates. Set matching corners to require one block.</p>
    {(['min', 'max'] as const).map(corner => <div key={corner} className="coordinate-row"
      role="group" aria-label={corner === 'min' ? 'Minimum coordinates' : 'Maximum coordinates'}>
      <span aria-hidden="true">{corner === 'min' ? 'Min' : 'Max'}</span>
      {(['x', 'y', 'z'] as const).map(axis => {
        const field = `${corner}_${axis}` as const
        const id = taskInputId(rowKey, field)
        const text = inputs[id] ?? String(task[field] ?? '')
        return <label className="field" key={field}>{axis.toUpperCase()}
          <input id={id} type="text" inputMode="numeric" value={text} aria-label={corner + ' ' + axis.toUpperCase()}
            aria-invalid={integerInput(text, -2_147_483_648, 2_147_483_647) === undefined} onChange={event => {
              onInput(id, event.target.value)
              const value = integerInput(event.target.value, -2_147_483_648, 2_147_483_647)
              if (value !== undefined) {
                onChange({ ...task, [field]: value })
              }
            }} />
        </label>
      })}
    </div>)}
  </>
}
