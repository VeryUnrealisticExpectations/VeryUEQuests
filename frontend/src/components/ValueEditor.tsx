import { ButtonSymbol } from './ButtonSymbol.tsx'
import { useState } from 'react'
import type { ReactNode } from 'react'
import type { NumericBounds } from '../types.ts'
import { isValueRecord, valueFields } from '../lib/value.ts'

const types = ['Text', 'Number', 'True or false', 'List', 'Fields', 'Empty'] as const
type ValueType = typeof types[number]

function valueType(value: unknown): ValueType {
  if (Array.isArray(value)) return 'List'
  if (value === null) return 'Empty'
  if (typeof value === 'object') return 'Fields'
  if (typeof value === 'number') return 'Number'
  if (typeof value === 'boolean') return 'True or false'
  return 'Text'
}

function emptyValue(type: ValueType) {
  if (type === 'List') return []
  if (type === 'Fields') return {}
  if (type === 'Number') return 0
  if (type === 'True or false') return false
  if (type === 'Empty') return null
  return ''
}

interface ValueEditorProps {
  value: unknown
  onChange: (value: unknown) => void
  label?: string
  fixedType?: boolean
  numberBounds?: NumericBounds
  numberStep?: number
  fieldNames?: string[]
  addField?: ReactNode
}

export function ValueEditor({ value, onChange, label = 'Value', fixedType = false, fieldNames, addField,
  numberBounds, numberStep }: ValueEditorProps) {
  const type = valueType(value)
  const fields = valueFields(value)
  const entries = Object.entries(fields)
  const add = (name: string) => {
    if (!Object.hasOwn(fields, name)) {
      onChange({ ...fields, [name]: '' })
    }
  }
  return <div className="value-editor">
    {!fixedType && <select aria-label={label + ' type'} value={type} onChange={event => onChange(emptyValue(event.target.value as ValueType))}>
      {types.map(option => <option key={option}>{option}</option>)}
    </select>}
    {type === 'Text' && <input aria-label={label} value={String(value ?? '')} spellCheck={false}
      onChange={event => onChange(event.target.value)} />}
    {type === 'Number' && <NumberValue label={label} value={value as number} bounds={numberBounds} step={numberStep} onChange={onChange} />}
    {type === 'True or false' && <select aria-label={label} value={String(value)}
      onChange={event => onChange(event.target.value === 'true')}>
      <option value="true">True</option><option value="false">False</option>
    </select>}
    {Array.isArray(value) && <>
      {value.map((entry, index) => <div key={index} className="value-entry">
        <ValueEditor key={valueType(entry)} value={entry} label={label + ' entry'}
          onChange={next => onChange(value.map((previous, position) => position === index ? next : previous))} />
        <RemoveValue label="Remove entry" onRemove={() => onChange(value.filter((_, position) => position !== index))} />
      </div>)}
      <button type="button" className="mc-button mc-button--small" onClick={() => onChange([...value, ''])}><ButtonSymbol symbol="plus" /> Add entry</button>
    </>}
    {type === 'Fields' && <>
      {entries.map(([name, entry]) => <div key={name} className="value-entry value-entry--field">
        <input aria-label="Field name" defaultValue={name} spellCheck={false} onBlur={event => {
          const next = event.target.value.trim()
          if (!next || Object.hasOwn(fields, next)) {
            event.target.value = name
          } else {
            onChange(Object.fromEntries(entries.map(([key, item]) => [key === name ? next : key, item])))
          }
        }} />
        <RemoveValue label={'Remove ' + name} onRemove={() => onChange(Object.fromEntries(entries.filter(([key]) => key !== name)))} />
        <ValueEditor key={valueType(entry)} value={entry} label={name} onChange={next => onChange({ ...fields, [name]: next })} />
      </div>)}
      {addField ?? <div className="value-add">
        {fieldNames?.some(name => !Object.hasOwn(fields, name)) && <select aria-label="Add known field" value=""
          onChange={event => add(event.target.value)}>
          <option value="" disabled>Add known field</option>
          {fieldNames.filter(name => !Object.hasOwn(fields, name)).map(name => <option key={name}>{name}</option>)}
        </select>}
        <button type="button" className="mc-button mc-button--small" onClick={() => {
          let index = 1
          while (Object.hasOwn(fields, 'field' + index)) {
            index++
          }
          add('field' + index)
        }}><ButtonSymbol symbol="plus" /> Add field</button>
      </div>}
    </>}
  </div>
}

function NumberValue({ label, value, bounds, step, onChange }:
  { label: string; value: number; bounds?: NumericBounds; step?: number; onChange: (value: number) => void }) {
  const [draft, setDraft] = useState<string>()
  return <input aria-label={label} type="number" min={bounds?.min} max={bounds?.max} step={step ?? 'any'} value={draft ?? String(value)}
    onBlur={() => setDraft(undefined)} onChange={event => {
      setDraft(event.target.value)
      if (Number.isFinite(event.target.valueAsNumber)) {
        onChange(event.target.valueAsNumber)
      }
    }} />
}

function RemoveValue({ label, onRemove }: { label: string; onRemove: () => void }) {
  return <button type="button" className="mc-button mc-button--red mc-button--icon mc-button--small"
    aria-label={label} onClick={onRemove}><ButtonSymbol symbol="close" /></button>
}

export function ValueSummary({ value }: { value: unknown }) {
  if (Array.isArray(value)) {
    return <ul className="value-summary">{value.map((entry, index) => <li key={index}><ValueSummary value={entry} /></li>)}</ul>
  }
  if (isValueRecord(value)) {
    return <dl className="value-summary">{Object.entries(value).map(([key, entry]) => <div key={key}>
      <dt>{key}</dt><dd><ValueSummary value={entry} /></dd>
    </div>)}</dl>
  }
  return <>{value == null || value === '' ? 'Empty' : String(value)}</>
}
