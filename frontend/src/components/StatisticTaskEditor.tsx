import type { Catalog, Task } from '../types.ts'
import { exactCriterion, exactId } from '../lib/criteria.ts'
import { registryEntries } from '../lib/registryPicker.ts'
import { PickerField } from './ValuePicker.tsx'
import type { OpenPicker } from './ValuePicker.tsx'

export function StatisticTaskEditor({ task, catalog, onPick, onChange }:
  { task: Task; catalog: Catalog; onPick: OpenPicker; onChange: (task: Task) => void }) {
  const types = catalog.statisticTypes ?? []
  const selected = types.find(type => type.id === task.stat_type)
  return <>
    <PickerField title="Choose statistic type" kind="statistic types" value={task.stat_type ?? ''} entries={types}
      validId={id => types.some(type => type.id === id)} open={onPick}
      onChoose={stat_type => {
        if (stat_type !== task.stat_type) {
          onChange({ ...task, stat_type, criteria: exactCriterion('') })
        }
      }} />
    <PickerField title="Choose statistic" kind="statistics" value={exactId(task.criteria) ?? ''}
      entries={registryEntries(selected?.values ?? [])} open={onPick}
      onChoose={statistic => onChange({ ...task, criteria: exactCriterion(statistic) })} />
  </>
}
