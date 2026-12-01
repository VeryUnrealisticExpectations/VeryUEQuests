import type { Catalog, ChatComponent } from '../types.ts'
import { isChatComponent } from '../lib/components.ts'
import { ComponentEditor } from './ComponentEditor.tsx'
import { ValueEditor, valueFields } from './ValueEditor.tsx'
import { idEntries, PickerField } from './ValuePicker.tsx'
import type { OpenPicker } from './ValuePicker.tsx'

const textComponents = new Set(['minecraft:custom_name', 'minecraft:item_name'])
const numberComponents = new Set([
  'minecraft:damage', 'minecraft:max_damage', 'minecraft:max_stack_size', 'minecraft:repair_cost',
  'minecraft:custom_model_data', 'minecraft:map_id', 'minecraft:ominous_bottle_amplifier',
])

const defaults: Record<string, unknown> = {
  'minecraft:custom_name': '""',
  'minecraft:item_name': '""',
  'minecraft:rarity': 'common',
  'minecraft:lore': [],
  'minecraft:enchantment_glint_override': true,
  'minecraft:unbreakable': { show_in_tooltip: true },
  'minecraft:max_damage': 1,
  'minecraft:max_stack_size': 64,
}

export function componentDefault(component: string, catalog?: Catalog): unknown {
  return structuredClone(defaults[component] ?? catalog?.criteria?.componentExamples?.[component]
    ?? (numberComponents.has(component) ? 0 : ''))
}

export function numericComponent(component: string, catalog?: Catalog) {
  return catalog?.criteria?.numericComponents?.includes(component) ?? false
}

function textComponent(value: unknown): ChatComponent {
  if (typeof value === 'string') {
    try {
      const parsed: unknown = JSON.parse(value)
      return isChatComponent(parsed) ? parsed : value
    } catch {
      return value
    }
  }
  return isChatComponent(value) ? value : ''
}

export function ItemComponentValue({ component, value, catalog, onChange }: {
  component: string; value: unknown; catalog?: Catalog; onChange: (value: unknown) => void
}) {
  if (textComponents.has(component)) {
    return <ComponentEditor label="Text" value={textComponent(value)} catalog={catalog}
      onChange={text => onChange(JSON.stringify(text))} />
  }
  if (component === 'minecraft:lore' && Array.isArray(value)) {
    return <div className="value-editor">
      {value.map((line, index) => <div className="value-entry" key={index}>
        <ComponentEditor label="Lore line" value={textComponent(line)} catalog={catalog}
          onChange={text => onChange(value.map((entry, position) => position === index ? JSON.stringify(text) : entry))} />
        <button type="button" className="mc-button mc-button--red mc-button--icon mc-button--small"
          aria-label="Remove lore line" onClick={() => onChange(value.filter((_, position) => position !== index))}>×</button>
      </div>)}
      <button type="button" className="mc-button mc-button--small" onClick={() => onChange([...value, '""'])}>Add lore line</button>
    </div>
  }
  if (component === 'minecraft:rarity') {
    return <select aria-label="Rarity" value={String(value)} onChange={event => onChange(event.target.value)}>
      {['common', 'uncommon', 'rare', 'epic'].map(rarity => <option key={rarity}>{rarity}</option>)}
    </select>
  }
  const fixedType = numberComponents.has(component) || component === 'minecraft:enchantment_glint_override'
  return <ValueEditor value={value} fixedType={fixedType} label={component} onChange={onChange} />
}

export function ItemComponentFields({ value, catalog, open, onChange }: {
  value: unknown; catalog?: Catalog; open?: OpenPicker; onChange: (fields: Record<string, unknown>) => void
}) {
  const fields = valueFields(value)
  const entries = Object.keys(catalog?.criteria?.components ?? {})
    .filter(id => catalog?.criteria?.components[id] && !Object.hasOwn(fields, id))
  if (!open) {
    return <ValueEditor label="Item components" value={fields} fixedType fieldNames={entries}
      onChange={next => onChange(valueFields(next))} />
  }
  const add = (id: string) => onChange({ ...fields, [id]: componentDefault(id, catalog) })
  return <div className="value-editor">
    {Object.entries(fields).map(([id, entry]) => <div className="value-entry value-entry--field" key={id}>
      <span>{id}</span>
      <button type="button" className="mc-button mc-button--red mc-button--icon mc-button--small"
        aria-label={'Remove ' + id} onClick={() => onChange(Object.fromEntries(Object.entries(fields).filter(([name]) => name !== id)))}>×</button>
      <ItemComponentValue component={id} value={entry} catalog={catalog} onChange={next => onChange({ ...fields, [id]: next })} />
    </div>)}
    <PickerField title="Add item component" kind="data components" value="" entries={idEntries(entries)}
      open={open} onChoose={add} />
  </div>
}
