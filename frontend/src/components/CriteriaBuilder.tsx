import { useId, useMemo, useRef, useState } from 'react'
import type { Catalog, CriteriaTarget, Criterion, Task } from '../types.ts'
import { allowedCriteria, criterionLabels, criterionName, describeCriterion, exactCriterion, exactIds, isGroup } from '../lib/criteria.ts'
import type { ComponentCondition, DoubleRange } from '../lib/criteria.ts'
import { componentDefault, ItemComponentValue, numericComponent } from './ItemComponentFields.tsx'
import { ValueEditor, valueFields } from './ValueEditor.tsx'
import { idEntries, PickerField } from './ValuePicker.tsx'
import type { OpenPicker } from './ValuePicker.tsx'

interface CriteriaBuilderProps {
  task: Task
  target: CriteriaTarget
  catalog: Catalog
  onPick: OpenPicker
  onChange: (criterion: Criterion) => void
}

export function CriteriaBuilder({ task, target, catalog, onPick, onChange }: CriteriaBuilderProps) {
  const ids = useMemo(() => exactIds(target, catalog, task.stat_type), [target, catalog, task.stat_type])
  const namespaces = useMemo(() => [...new Set(ids.map(id => id.split(':')[0]))].sort(), [ids])
  return <div className="criteria-list">
    <CriterionRow node={task.criteria ?? exactCriterion('')} target={target} catalog={catalog}
      depth={1} ids={ids} namespaces={namespaces} onPick={onPick} onChange={onChange} />
  </div>
}

interface CriterionRowProps {
  node: Criterion
  target: CriteriaTarget
  depth: number
  ids: string[]
  namespaces: string[]
  catalog: Catalog
  onPick: OpenPicker
  onChange: (criterion: Criterion) => void
  onRemove?: () => void
}

function CriterionRow(props: CriterionRowProps) {
  const { target, depth, ids, namespaces, catalog, onPick, onChange, onRemove } = props
  const originalType = criterionName(props.node.type)
  const node = originalType === 'durability'
    ? { type: 'data_component', value: { component: 'minecraft:damage', remaining_percent: props.node.value } }
    : props.node
  const type = criterionName(node.type)
  const choices = allowedCriteria(target, depth)
  const known = choices.includes(type)
  const grouped = known && isGroup(type)
  const children = grouped && Array.isArray(node.value) ? node.value as Criterion[] : []
  const textValue = typeof node.value === 'string' ? node.value : ''
  const [expanded, setExpanded] = useState(depth === 1 || node.value === '')
  const [childKeys, setChildKeys] = useState(() => children.map((_, index) => index))
  const nextChild = useRef(children.length)
  const id = useId()
  const setValue = (value: unknown) => onChange({ ...node, value })
  const changeType = (next: string) => {
    if (next === type) {
      return
    }
    if (isGroup(next)) {
      if (!grouped) {
        setChildKeys([nextChild.current++])
      }
      onChange({ type: next, value: grouped ? children : [node] })
    } else {
      onChange({ type: next, value: next === 'data_component' ? { component: '' } : '' })
    }
  }
  const exactRegistry = target === 'item' ? 'items' : target === 'entity' ? 'entities' : undefined
  const exactKind = { item: 'items', entity: 'entities', biome: 'biomes', structure: 'structures',
    advancement: 'advancements', dimension: 'dimensions', statistic: 'statistics' }[target]
  const tags = type === 'enchantment_tag' ? catalog.criteria?.tags.enchantment : catalog.criteria?.tags[target]

  return <>
    <div className="criteria-row" data-child={depth > 1 || undefined}>
      <div className="criteria-row-header">
        <button type="button" className="criteria-toggle" aria-controls={id} aria-expanded={expanded}
          data-panel-focus={depth === 1 || undefined} onClick={() => setExpanded(value => !value)}>
          <span className="criteria-arrow" aria-hidden="true" />
          <span>{describeCriterion(node)}</span>
        </button>
        {onRemove && <button type="button" className="mc-button mc-button--red mc-button--icon mc-button--small"
          aria-label={'Remove ' + describeCriterion(node)} onClick={onRemove}>×</button>}
      </div>
      {expanded && <div className="criteria-row-body" id={id}>
        {(choices.length > 1 || !known) && <select aria-label="Criterion type" value={type} onChange={event => changeType(event.target.value)}>
          {!known && <option value={type}>{type}</option>}
          {choices.map(choice => <option key={choice} value={choice}>{criterionLabels[choice]}</option>)}
        </select>}
        {known && type === 'exact' && <PickerField title={'Choose ' + exactKind} kind={exactKind}
          value={textValue} registry={exactRegistry} entries={exactRegistry ? undefined : idEntries(ids)}
          open={onPick} onChoose={setValue} />}
        {known && type === 'namespace' && <PickerField title="Choose namespace" kind="namespaces" value={textValue}
          entries={idEntries(namespaces)} validId={value => /^[a-z0-9_.-]+$/.test(value)} open={onPick} onChoose={setValue} />}
        {known && (type === 'tag' || type === 'enchantment_tag') && <PickerField title={'Choose ' + criterionLabels[type].toLowerCase()}
          kind={type === 'enchantment_tag' ? 'enchantment tags' : 'registry tags'} value={textValue}
          entries={idEntries(tags ?? [])} validId={tagId} open={onPick} onChoose={setValue} />}
        {known && type === 'data_component' && <ComponentFields value={valueFields(node.value) as unknown as ComponentCondition}
          catalog={catalog} onPick={onPick} onChange={value => {
            if (value.remaining_percent && !catalog.criteria?.numericComponents) {
              onChange({ type: 'durability', value: value.remaining_percent })
            } else {
              setValue(value)
            }
          }} />}
        {!known && <ValueEditor value={node.value} onChange={setValue} />}
      </div>}
    </div>
    {expanded && grouped && <>
      {children.map((child, index) => <CriterionRow key={childKeys[index] ?? index} {...props} depth={depth + 1} node={child}
        onChange={updated => setValue(children.map((entry, position) => position === index ? updated : entry))}
        onRemove={() => {
          setChildKeys(keys => keys.filter((_, position) => position !== index))
          setValue(children.filter((_, position) => position !== index))
        }} />)}
      <button type="button" className="mc-button mc-button--small criteria-add" onClick={() => {
        const key = nextChild.current++
        setChildKeys(keys => [...keys, key])
        setValue([...children, exactCriterion('')])
      }}>Add condition</button>
    </>}
  </>
}

function tagId(value: string) {
  return /^#?[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(value)
}

function RangeFields({ value, percent, onChange }: {
  value: DoubleRange; percent: boolean; onChange: (range: DoubleRange) => void
}) {
  return <div className="criteria-range">
    {(['min', 'max'] as const).map(bound => {
      const inclusive = bound === 'min' ? 'min_inclusive' : 'max_inclusive'
      const label = bound === 'min' ? 'Minimum' : 'Maximum'
      return <div key={bound} className="criteria-bound">
        <label className="field">{label}{percent ? ' (%)' : ''}
          <input type="number" min={percent ? 0 : undefined} max={percent ? 100 : undefined}
            step="any" value={value[bound] ?? ''} onChange={event => {
              const number = event.target.valueAsNumber
              onChange({ ...value, [bound]: Number.isFinite(number) ? number : undefined })
            }} />
        </label>
        <label className="check-field"><input type="checkbox" checked={value[inclusive] !== false} disabled={value[bound] === undefined}
          onChange={event => onChange({ ...value, [inclusive]: event.target.checked })} />Inclusive</label>
      </div>
    })}
  </div>
}

function ComponentFields({ value, catalog, onPick, onChange }: {
  value: ComponentCondition; catalog: Catalog; onPick: OpenPicker; onChange: (value: ComponentCondition) => void
}) {
  const component = value.component ?? ''
  const entries = catalog.criteria?.components ?? {}
  const compare = component !== '' && entries[component] !== false
  const range = compare && numericComponent(component, catalog)
  const damage = component === 'minecraft:damage'
  const operation = value.remaining_percent ? 'remaining_percent' : value.range ? 'range'
    : Object.hasOwn(value, 'equals') ? 'equals' : 'present'
  return <>
    <PickerField title="Choose data component" kind="data components" value={component}
      entries={idEntries(Object.keys(entries))} open={onPick} onChoose={id => {
        if (id !== component) {
          onChange({ component: id })
        }
      }} />
    {component && <select aria-label="Component comparison" value={operation} onChange={event => {
      const next = event.target.value
      if (next === 'equals') {
        onChange({ component, equals: componentDefault(component, catalog) })
      } else if (next === 'range' || next === 'remaining_percent') {
        onChange({ component, [next]: {} })
      } else {
        onChange({ component })
      }
    }}>
      <option value="present">Is present</option>
      {compare && <option value="equals">Equals</option>}
      {(range || operation === 'range') && <option value="range">{damage ? 'Damage points in range' : 'In range'}</option>}
      {damage && <option value="remaining_percent">Remaining durability in range</option>}
    </select>}
    {operation === 'equals' && <ItemComponentValue key={component} component={component} value={value.equals}
      catalog={catalog} onChange={equals => onChange({ component, equals })} />}
    {operation === 'range' && <RangeFields value={value.range ?? {}} percent={false}
      onChange={range => onChange({ component, range })} />}
    {operation === 'remaining_percent' && <RangeFields value={value.remaining_percent ?? {}} percent
      onChange={remaining_percent => onChange({ component, remaining_percent })} />}
  </>
}
