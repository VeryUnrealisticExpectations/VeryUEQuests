import { ButtonSymbol } from './ButtonSymbol.tsx'
import { useId, useMemo, useRef, useState } from 'react'
import type { Catalog, ComponentFieldSpec, CriteriaTarget, Criterion, NumericBounds, Task } from '../types.ts'
import { allowedCriteria, componentFieldPathKey, criterionLabels, criterionName, describeCriterion, exactCriterion, exactIds, isGroup } from '../lib/criteria.ts'
import type { ComponentCondition, ComponentFieldCheck, DoubleRange } from '../lib/criteria.ts'
import { ItemComponentValue } from './ItemComponentFields.tsx'
import { ValueEditor, ValueSummary } from './ValueEditor.tsx'
import { valueFields } from '../lib/value.ts'
import { registryEntries } from '../lib/registryPicker.ts'
import { PickerField } from './ValuePicker.tsx'
import type { OpenPicker } from './ValuePicker.tsx'
import { CriterionPreview } from './CriterionPreview.tsx'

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
    setExpanded(true)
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
  const tagLabel = type === 'enchantment_tag' ? 'Enchantment tags' : 'Tags'

  return <>
    <div className="criteria-row" data-group={grouped ? type : undefined}>
      <div className="criteria-row-header">
        <button type="button" className="criteria-toggle" aria-controls={id} aria-expanded={expanded}
          data-panel-focus={depth === 1 || undefined} onClick={() => setExpanded(value => !value)}>
          <span className="criteria-arrow" aria-hidden="true" />
          <CriterionPreview criterion={node} catalog={catalog}/>
        </button>
        {(choices.length > 1 || !known) && <select className="criteria-type" aria-label="Criterion type"
          value={type} onChange={event => changeType(event.target.value)}>
          {!known && <option value={type}>{type}</option>}
          {choices.map(choice => <option key={choice} value={choice}>{criterionLabels[choice]}</option>)}
        </select>}
        {grouped && <button type="button" className="mc-button mc-button--green mc-button--icon mc-button--small"
          aria-label={'Add condition to ' + criterionLabels[type]} onClick={() => {
            const key = nextChild.current++
            setChildKeys(keys => [...keys, key])
            setValue([...children, exactCriterion('')])
            setExpanded(true)
          }}><ButtonSymbol symbol="plus" /></button>}
        {onRemove && <button type="button" className="mc-button mc-button--red mc-button--icon mc-button--small"
          aria-label={'Remove ' + describeCriterion(node)} onClick={onRemove}><ButtonSymbol symbol="close" /></button>}
      </div>
      {!grouped && <div className="criteria-row-body" id={id} hidden={!expanded}>
        {expanded && <>
          {known && type === 'exact' && <PickerField title={'Choose ' + exactKind} kind={exactKind}
            value={textValue} registry={exactRegistry} entries={exactRegistry ? undefined : registryEntries(ids)}
            open={onPick} onChoose={setValue} />}
          {known && type === 'namespace' && <PickerField title="Choose namespace" kind="namespaces" value={textValue}
            entries={registryEntries(namespaces)} validId={value => /^[a-z0-9_.-]+$/.test(value)} open={onPick} onChoose={setValue} />}
          {known && (type === 'tag' || type === 'enchantment_tag') && <PickerField title={'Choose ' + tagLabel.toLowerCase()}
            kind={tagLabel.toLowerCase()} value={textValue}
            groups={[{ tone: 'tags', entries: registryEntries(tags ?? [], readableRegistryName) }]}
            validId={tagId} open={onPick} onChoose={setValue} />}
          {known && type === 'data_component' && <ComponentFields value={valueFields(node.value) as unknown as ComponentCondition}
            catalog={catalog} onPick={onPick} onChange={value => {
              if (value.remaining_percent && !catalog.criteria?.numericComponents) {
                onChange({ type: 'durability', value: value.remaining_percent })
              } else {
                setValue(value)
              }
            }} />}
          {!known && <ValueEditor value={node.value} onChange={setValue} />}
        </>}
      </div>}
    </div>
    {grouped && <div className="criteria-children" data-group={type} id={id} hidden={!expanded}>
      {expanded && children.map((child, index) => <CriterionRow key={childKeys[index] ?? index} {...props} depth={depth + 1} node={child}
        onChange={updated => setValue(children.map((entry, position) => position === index ? updated : entry))}
        onRemove={() => {
          setChildKeys(keys => keys.filter((_, position) => position !== index))
          setValue(children.filter((_, position) => position !== index))
        }} />)}
    </div>}
  </>
}

function tagId(value: string) {
  return /^#?[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(value)
}

function readableRegistryName(id: string) {
  const path = id.slice(id.indexOf(':') + 1).replaceAll('_', ' ')
  return path.charAt(0).toUpperCase() + path.slice(1)
}

function RangeFields({ value, bounds, onChange }: {
  value: DoubleRange; bounds?: NumericBounds & { wholeNumbers?: boolean }; onChange: (range: DoubleRange) => void
}) {
  return <div className="criteria-range">
    {(['min', 'max'] as const).map(bound => {
      const inclusive = bound === 'min' ? 'min_inclusive' : 'max_inclusive'
      const label = bound === 'min' ? 'Minimum' : 'Maximum'
      return <div key={bound} className="criteria-bound">
        <label className="field">{label}
          <input type="number" min={bounds?.min} max={bounds?.max}
            step={bounds?.wholeNumbers ? 1 : 'any'} value={value[bound] ?? ''} onChange={event => {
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
  const profiles = catalog.criteria?.componentFields ?? {}
  const specs = profiles[component] ?? []
  const editableSpecs = specs.filter(spec => spec.editable !== false)
  const enchantments = component === 'minecraft:enchantments' || component === 'minecraft:stored_enchantments'
  const choices = registryEntries(Object.keys(entries).sort(), readableRegistryName)
  const checks = value.fields ?? []
  const operation = value.fields ? 'fields'
    : value.remaining_percent || value.range || Object.hasOwn(value, 'equals') ? 'existing' : 'present'
  const editFields = (fields: ComponentFieldCheck[]) => onChange(fields.length ? { component, fields } : { component })
  const initialCheck = (spec: ComponentFieldSpec): ComponentFieldCheck => ({ path: spec.path, equals: spec.example })
  const selectedPaths = new Set(checks.map(check => componentFieldPathKey(check.path)))
  const available = editableSpecs.filter(spec => !selectedPaths.has(componentFieldPathKey(spec.path)))
  const documentation = new Map<string, string>()
  if (operation === 'fields') {
    for (const spec of specs) {
      if (spec.documentation && selectedPaths.has(componentFieldPathKey(spec.path))) {
        documentation.set(spec.documentation.url, spec.documentation.label)
      }
    }
  }
  return <>
    <div className="criteria-component-controls">
      <PickerField title="Choose data component" kind="data components" value={component}
        groups={[
          { label: 'Editable fields', tone: 'fields', entries: choices.filter(entry => profiles[entry.id]?.some(spec => spec.editable !== false)) },
          { label: 'Presence only', tone: 'presence', entries: choices.filter(entry => !profiles[entry.id]?.some(spec => spec.editable !== false)) },
        ]} validId={id => Object.hasOwn(entries, id)} open={onPick} onChoose={id => {
          if (id !== component) {
            onChange({ component: id })
          }
        }} />
      {component && (editableSpecs.length > 0 || operation !== 'present'
        ? <div className="criteria-component-operation">
          <select aria-label="Component comparison" value={operation} onChange={event => {
            if (event.target.value === 'fields' && editableSpecs.length > 0) {
              editFields([initialCheck(editableSpecs[0])])
            } else {
              onChange({ component })
            }
          }}>
            <option value="present">Is present</option>
            {(editableSpecs.length > 0 || operation === 'fields') && <option value="fields">
              {enchantments ? 'Check levels' : 'Check fields'}
            </option>}
            {operation === 'existing' && <option value="existing">Existing comparison</option>}
          </select>
          {[...documentation].map(([url, label]) => <a key={url} className="criteria-component-docs" href={url}
            target="_blank" rel="noopener noreferrer">{label}</a>)}
        </div>
        : <span className="criteria-presence">Is present</span>)}
    </div>
    {operation === 'existing' && <>
      {value.remaining_percent && <RangeFields value={value.remaining_percent} bounds={{ min: 0, max: 100 }}
        onChange={remaining_percent => onChange({ component, remaining_percent })} />}
      {value.range && <RangeFields value={value.range}
        onChange={range => onChange({ component, range })} />}
      {Object.hasOwn(value, 'equals') && (enchantments ? <ValueSummary value={value.equals} />
        : <ItemComponentValue component={component} value={value.equals} catalog={catalog}
          onChange={equals => onChange({ component, equals })} />)}
    </>}
    {operation === 'fields' && <div className="criteria-component-checks">
      {checks.map((check, index) => {
        const key = componentFieldPathKey(check.path)
        const spec = specs.find(entry => componentFieldPathKey(entry.path) === key)
        const editable = spec && spec.editable !== false
        const fieldChoices = editable ? editableSpecs.filter(entry => entry === spec || available.includes(entry)) : available
        const edit = (next: ComponentFieldCheck) => editFields(checks.map((entry, position) => index === position ? next : entry))
        const label = spec?.label ?? (check.path.join('.') || 'Value')
        return <div key={index} className="criteria-component-check">
          <div className="criteria-component-check-header">
            <select aria-label={enchantments ? 'Enchantment' : 'Component field'} value={key} onChange={event => {
              const next = fieldChoices.find(entry => componentFieldPathKey(entry.path) === event.target.value)
              if (next) {
                edit(initialCheck(next))
              }
            }}>
              {!editable && <option value={key}>{label}</option>}
              {fieldChoices.map(field => <option key={componentFieldPathKey(field.path)} value={componentFieldPathKey(field.path)}>{field.label}</option>)}
            </select>
            {(spec?.supportsRange || check.range) && <select aria-label={enchantments ? 'Level comparison' : label + ' comparison'}
              value={check.range ? 'range' : 'equals'} disabled={!editable} onChange={event => {
                if (editable) {
                  edit(event.target.value === 'range' ? { path: check.path, range: {} } : initialCheck(spec))
                }
              }}>
              <option value="equals">Equals</option>
              <option value="range">In range</option>
            </select>}
            <button type="button" className="mc-button mc-button--red mc-button--icon mc-button--small"
              aria-label={'Remove ' + label + ' check'} onClick={() => editFields(checks.filter((_, position) => position !== index))}>
              <ButtonSymbol symbol="close" />
            </button>
          </div>
          {check.range ? <RangeFields value={check.range} bounds={spec} onChange={range => edit({ path: check.path, range })} />
            : editable ? <ValueEditor key={key} value={check.equals} label={enchantments ? 'Level' : label} fixedType
              numberBounds={spec} numberStep={spec.wholeNumbers ? 1 : undefined} onChange={equals => edit({ path: check.path, equals })} />
              : <ValueSummary value={check.equals} />}
        </div>
      })}
      {available.length > 0 && <button type="button" className="mc-button mc-button--green mc-button--small"
        title={enchantments ? 'Every listed enchantment level must match' : 'Every field check must match'}
        onClick={() => editFields([...checks, initialCheck(available[0])])}>
        <ButtonSymbol symbol="plus" /> {enchantments ? 'Add enchantment' : 'Add field check'}
      </button>}
    </div>}
  </>
}
