import { ButtonSymbol } from './ButtonSymbol.tsx'
import type { Catalog, ChatComponent } from '../types.ts'
import { isChatComponent } from '../lib/components.ts'
import { componentDefault, isNumericComponent } from '../lib/itemComponents.ts'
import { valueFields } from '../lib/value.ts'
import { registryEntries } from '../lib/registryPicker.ts'
import { ComponentEditor } from './ComponentEditor.tsx'
import { ValueEditor } from './ValueEditor.tsx'
import { PickerField } from './ValuePicker.tsx'
import type { OpenPicker } from './ValuePicker.tsx'

const textComponents = new Set(['minecraft:custom_name', 'minecraft:item_name'])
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
          aria-label="Remove lore line" onClick={() => onChange(value.filter((_, position) => position !== index))}><ButtonSymbol symbol="close" /></button>
      </div>)}
      <button type="button" className="mc-button mc-button--small" onClick={() => onChange([...value, '""'])}><ButtonSymbol symbol="plus" /> Add lore line</button>
    </div>
  }
  if (component === 'minecraft:rarity') {
    return <select aria-label="Rarity" value={String(value)} onChange={event => onChange(event.target.value)}>
      {['common', 'uncommon', 'rare', 'epic'].map(rarity => <option key={rarity}>{rarity}</option>)}
    </select>
  }
  const fixedType = isNumericComponent(component) || component === 'minecraft:enchantment_glint_override'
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
        aria-label={'Remove ' + id} onClick={() => onChange(Object.fromEntries(Object.entries(fields).filter(([name]) => name !== id)))}><ButtonSymbol symbol="close" /></button>
      <ItemComponentValue component={id} value={entry} catalog={catalog} onChange={next => onChange({ ...fields, [id]: next })} />
    </div>)}
    <PickerField title="Add item component" kind="data components" value="" entries={registryEntries(entries)} add
      open={open} onChoose={add} />
  </div>
}
