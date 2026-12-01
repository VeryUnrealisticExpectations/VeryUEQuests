import { useId, useMemo } from 'react'
import type { Catalog, CriteriaTarget, Criterion, Task } from '../types.ts'
import { allowedCriteria, criterionLabels, criterionName, exactCriterion, exactIds, isGroup, parseCriteriaJson } from '../lib/criteria.ts'
import type { ComponentCondition, DoubleRange } from '../lib/criteria.ts'
import type { InputDrafts } from '../lib/questWizard.ts'
import { taskInputId } from '../lib/questWizard.ts'
import { RegistryPicker } from './RegistryPicker.tsx'

interface CriteriaBuilderProps {
  task: Task
  target: CriteriaTarget
  catalog: Catalog
  epoch: number
  rowKey: string
  inputs: InputDrafts
  onInput: (id: string, text: string) => void
  clearInputs: (prefix: string) => void
  onChange: (criterion: Criterion) => void
}

export function CriteriaBuilder({ task, target, catalog, epoch, rowKey, inputs, onInput, clearInputs, onChange }: CriteriaBuilderProps) {
  const ids = useMemo(() => exactIds(target, catalog, task.stat_type), [target, catalog, task.stat_type])
  const namespaces = useMemo(() => [...new Set(ids.map(id => id.split(':')[0]))].sort(), [ids])
  return <CriterionEditor
    node={task.criteria ?? exactCriterion('')} target={target} depth={1} path={taskInputId(rowKey, 'criteria-root')}
    ids={ids} namespaces={namespaces} catalog={catalog} epoch={epoch} inputs={inputs} onInput={onInput}
    clearInputs={clearInputs} onChange={onChange} />
}

interface CriterionEditorProps {
  node: Criterion
  target: CriteriaTarget
  depth: number
  path: string
  ids: string[]
  namespaces: string[]
  catalog: Catalog
  epoch: number
  inputs: InputDrafts
  onInput: (id: string, text: string) => void
  clearInputs: (prefix: string) => void
  onChange: (criterion: Criterion) => void
}

function CriterionEditor(props: CriterionEditorProps) {
  const { node, target, depth, path, ids, namespaces, catalog, epoch, inputs, onInput, clearInputs, onChange } = props
  const type = criterionName(node.type)
  const choices = allowedCriteria(target, depth)
  const known = choices.includes(type)
  const children = Array.isArray(node.value) ? node.value as Criterion[] : []
  const textValue = typeof node.value === 'string' ? node.value : ''
  const setValue = (value: unknown) => onChange({ ...node, value })
  const changeType = (next: string) => {
    if (next === type) {
      return
    }
    if (isGroup(next) && isGroup(type)) {
      onChange({ type: next, value: children })
      return
    }
    clearInputs(path + '-')
    if (isGroup(next)) {
      const child = textValue || typeof node.value === 'object' ? node : exactCriterion('')
      onChange({ type: next, value: [child] })
    } else if (next === 'data_component') {
      onChange({ type: next, value: { component: '' } })
    } else if (next === 'durability') {
      onChange({ type: next, value: {} })
    } else {
      onChange({ type: next, value: '' })
    }
  }

  return <div className="criteria-node">
    {(choices.length > 1 || !known) && <label className="field">Match
      <select data-panel-focus={depth === 1 || undefined} value={type} onChange={event => changeType(event.target.value)}>
        {!known && <option value={type}>{type}</option>}
        {choices.map(choice => <option key={choice} value={choice}>{criterionLabels[choice]}</option>)}
      </select>
    </label>}
    {known && isGroup(type) && <>
      <ol className="criteria-children">
        {children.map((child, index) => <li key={index}>
          <fieldset>
            <legend>Condition {index + 1}</legend>
            <CriterionEditor {...props} node={child} depth={depth + 1} path={`${path}-${index}`}
              onChange={updated => setValue(children.map((entry, position) => position === index ? updated : entry))} />
            {children.length > 1 && <button className="mc-button mc-button--small" type="button" onClick={() => {
              for (let position = index; position < children.length; position++) {
                clearInputs(`${path}-${position}-`)
              }
              for (let position = index + 1; position < children.length; position++) {
                const prefix = `${path}-${position}-`
                for (const [key, raw] of Object.entries(inputs)) {
                  if (key.startsWith(prefix)) {
                    onInput(`${path}-${position - 1}-${key.slice(prefix.length)}`, raw)
                  }
                }
              }
              setValue(children.filter((_, position) => position !== index))
            }}>Remove condition</button>}
          </fieldset>
        </li>)}
      </ol>
      <button className="mc-button mc-button--small" type="button" onClick={() => setValue([...children, exactCriterion('')])}>
        Add condition
      </button>
    </>}
    {known && type === 'exact' && <CriteriaAutocomplete label="Registry ID" value={textValue} entries={ids} onChange={setValue}
      focus={depth === 1 && choices.length === 1} />}
    {known && type === 'exact' && depth === 1 && (target === 'item' || target === 'entity') &&
      <RegistryPicker label={target === 'item' ? 'Browse items' : 'Browse entities'} value={textValue} catalog={catalog}
        epoch={epoch} kind={target === 'item' ? 'items' : 'entities'} onChange={setValue} />}
    {known && type === 'namespace' && <CriteriaAutocomplete label="Namespace" value={textValue} entries={namespaces} onChange={setValue} />}
    {known && (type === 'tag' || type === 'enchantment_tag') && <CriteriaAutocomplete label={criterionLabels[type]}
      value={textValue} entries={catalog.criteria?.tags[type === 'enchantment_tag' ? 'enchantment' : target] ?? []}
      onChange={setValue} />}
    {known && type === 'durability' && <DurabilityFields value={node.value as DoubleRange} onChange={setValue} />}
    {known && type === 'data_component' && <ComponentFields
      value={node.value as ComponentCondition} components={catalog.criteria?.components ?? {}} path={path} inputs={inputs}
      onInput={onInput} clearInputs={clearInputs} onChange={setValue} />}
    {!known && <CriteriaJsonInput id={path + '-value'} value={node.value} inputs={inputs} onInput={onInput} onChange={setValue} />}
  </div>
}

function CriteriaAutocomplete({ label, value, entries, onChange, focus }: {
  label: string; value: string; entries: string[]; onChange: (value: string) => void; focus?: boolean
}) {
  const id = useId()
  const query = value.toLowerCase()
  const options = entries.filter(entry => entry.includes(query)).slice(0, 100)
  return <label className="field">{label}
    <input data-panel-focus={focus || undefined} type="text" value={value} list={id} spellCheck={false}
      onChange={event => onChange(event.target.value)} />
    <datalist id={id}>{options.map(entry => <option key={entry} value={entry} />)}</datalist>
  </label>
}

function DurabilityFields({ value, onChange }: { value: DoubleRange; onChange: (range: DoubleRange) => void }) {
  return <div className="criteria-range">
    {(['min', 'max'] as const).map(bound => {
      const inclusive = `${bound}_inclusive` as const
      return <div key={bound}>
        <label className="field">{bound === 'min' ? 'Minimum remaining %' : 'Maximum remaining %'}
          <input type="number" min={0} max={100} step="any" value={value[bound] ?? ''} onChange={event => {
            const number = event.target.valueAsNumber
            onChange({ ...value, [bound]: Number.isFinite(number) ? number : undefined })
          }} />
        </label>
        <label><input type="checkbox" checked={value[inclusive] !== false} disabled={value[bound] === undefined}
          onChange={event => onChange({ ...value, [inclusive]: event.target.checked })} /> Include boundary</label>
      </div>
    })}
  </div>
}

function ComponentFields({ value, components, path, inputs, onInput, clearInputs, onChange }: {
  value: ComponentCondition; components: Record<string, boolean>; path: string; inputs: InputDrafts
  onInput: (id: string, text: string) => void; clearInputs: (prefix: string) => void; onChange: (value: ComponentCondition) => void
}) {
  const id = path + '-value'
  const equality = Object.hasOwn(value, 'equals')
  const canCompare = components[value.component] !== false
  return <>
    <CriteriaAutocomplete label="Component ID" value={value.component} entries={Object.keys(components)}
      onChange={component => {
        if (components[component] === false) {
          clearInputs(id)
          onChange({ component })
        } else {
          onChange({ ...value, component })
        }
      }} />
    <label className="field">Check
      <select value={equality ? 'equals' : 'present'} onChange={event => {
        if (event.target.value === 'equals') {
          onInput(id, '')
          onChange({ ...value, equals: null })
        } else {
          clearInputs(id)
          onChange({ component: value.component })
        }
      }}>
        <option value="present">Is present</option>
        <option value="equals" disabled={!canCompare}>Equals value</option>
      </select>
    </label>
    {equality && <CriteriaJsonInput id={id} value={value.equals} inputs={inputs} onInput={onInput}
      onChange={equals => onChange({ ...value, equals })} />}
  </>
}

function CriteriaJsonInput({ id, value, inputs, onInput, onChange }: {
  id: string; value: unknown; inputs: InputDrafts; onInput: (id: string, text: string) => void; onChange: (value: unknown) => void
}) {
  const text = inputs[id] ?? JSON.stringify(value, null, 2) ?? ''
  const invalid = parseCriteriaJson(text) === undefined
  return <label className="field json-field">Value (JSON)
    <textarea id={id} spellCheck={false} value={text} aria-invalid={invalid} rows={4} onChange={event => {
      const next = event.target.value
      onInput(id, next)
      const parsed = parseCriteriaJson(next)
      if (parsed !== undefined) {
        onChange(parsed.value)
      }
    }} />
    {invalid && <small className="field-error">Enter a valid JSON value.</small>}
  </label>
}
