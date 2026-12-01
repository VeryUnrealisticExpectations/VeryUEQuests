import { ButtonSymbol } from './ButtonSymbol.tsx'
import { useEffect, useRef, useState } from 'react'
import type { Catalog, ChatComponent, ComponentObject, ComponentTextContext } from '../types.ts'
import { isChatComponent, plainComponentText } from '../lib/components.ts'
import { validateComponent } from '../lib/componentPreview.ts'
import { ComponentEditor } from './ComponentEditor.tsx'
import { RegistryPicker } from './RegistryPicker.tsx'
import { TranslationKeyPicker } from './TranslationKeyPicker.tsx'
import { ComponentEditingScope } from './ComponentEditingScope.tsx'
import { ItemComponentFields } from './ItemComponentFields.tsx'
import { ResourceIdPicker } from './ResourceIdPicker.tsx'
import { ValueEditor } from './ValueEditor.tsx'

export type ComponentInspectorKind = 'translate' | 'keybind' | 'hover' | 'fields'
export function ComponentInspector({ kind, initial, textContext, catalog, epoch = 0, onApply, onClose }:
  { kind: ComponentInspectorKind; initial: ChatComponent; textContext?: ComponentTextContext; catalog?: Catalog; epoch?: number;
    onApply: (value: ChatComponent) => void; onClose: () => void }) {
  const [draft, setDraft] = useState<ChatComponent>(() => structuredClone(initial))
  const [advanced, setAdvanced] = useState<unknown>(() => structuredClone(initial))
  const [error, setError] = useState('')
  const [checking, setChecking] = useState(false)
  const panel = useRef<HTMLElement>(null)
  const validation = useRef<AbortController | undefined>(undefined)
  const version = useRef(0)
  useEffect(() => () => { validation.current?.abort(); validation.current = undefined }, [])
  const object: ComponentObject = typeof draft === 'object' && !Array.isArray(draft) ? draft : {}
  const changeDraft = (next: ChatComponent) => { version.current++; setDraft(next); setError('') }
  const update = (change: ComponentObject) => changeDraft({ ...object, ...change })
  const hover = object.hoverEvent && typeof object.hoverEvent === 'object' ? object.hoverEvent as Record<string, unknown> : { action: 'show_text', contents: '' }
  const action = String(hover.action ?? 'show_text')
  const contents = hover.contents ?? hover.value ?? ''
  const hoverObject = contents && typeof contents === 'object' && !Array.isArray(contents) ? contents as Record<string, unknown> : {}
  const updateHover = (next: unknown) => update({ hoverEvent: { ...hover, contents: next } })
  const submit = async () => {
    if (checking) {
      return
    }
    const invalid = panel.current?.querySelector<HTMLInputElement | HTMLTextAreaElement>('input:invalid,textarea:invalid,select:invalid')
    if (invalid) { invalid.reportValidity(); return }
    setChecking(true); setError('')
    const controller = new AbortController()
    validation.current?.abort(); validation.current = controller
    const submittedVersion = version.current
    try {
      const next: unknown = kind === 'fields' ? advanced : draft
      if (!isChatComponent(next)) {
        throw new Error('Enter a Minecraft text component.')
      }
      await validateComponent(next, controller.signal)
      if (controller.signal.aborted || validation.current !== controller) {
        return
      }
      if (version.current !== submittedVersion) {
        throw new Error('The component changed while it was being checked. Apply it again.')
      }
      onApply(next)
    } catch (failure) { if (!controller.signal.aborted && validation.current === controller) { setError(failure instanceof Error ? failure.message : 'The component is invalid.') } }
    finally { if (!controller.signal.aborted && validation.current === controller) { validation.current = undefined; setChecking(false) } }
  }
  const close = () => { validation.current?.abort(); validation.current = undefined; onClose() }
  return <ComponentEditingScope><section ref={panel} className="component-inspector" aria-label={`Edit ${kind}`} onKeyDown={event => {
    if (!event.defaultPrevented && event.key === 'Enter' && !event.nativeEvent.isComposing && (event.target instanceof HTMLInputElement || event.target instanceof HTMLSelectElement)) {
      event.preventDefault(); event.stopPropagation(); void submit()
    }
  }}>
    {kind === 'translate' && <>
      <TranslationKeyPicker value={object.translate ?? ''} onChange={translate => update({ translate })} textContext={textContext} />
      <label className="check-field"><input type="checkbox" checked={object.fallback !== undefined} onChange={event => {
        const next = { ...object }; if (event.target.checked) { next.fallback = ''; } else { delete next.fallback; } changeDraft(next)
      }} />Use fallback text when the translation is missing</label>
      {object.fallback !== undefined && <label className="field">Fallback text<input value={object.fallback} onChange={event => update({ fallback: event.target.value })} /></label>}
      <div className="component-arguments"><span>Arguments</span>{(object.with ?? []).map((argument, index) => <div key={index} className="component-argument">
        {isChatComponent(argument) ? <ComponentEditor label={`Argument ${index + 1}`} value={argument} onChange={next => update({ with: (object.with ?? []).map((entry, i) => i === index ? next : entry) })}
          textContext={textContext} catalog={catalog} epoch={epoch} multiline /> : <ValueEditor label={`Argument ${index + 1}`}
          value={argument} onChange={next => update({ with: (object.with ?? []).map((entry, i) => i === index ? next : entry) })} />}
        <button type="button" className="mc-button mc-button--red mc-button--small" onClick={() => update({ with: (object.with ?? []).filter((_, i) => i !== index) })}>Remove argument</button>
      </div>)}<button type="button" className="mc-button mc-button--green mc-button--small" onClick={() => update({ with: [...(object.with ?? []), ''] })}><ButtonSymbol symbol="plus" /> Add argument</button></div>
    </>}
    {kind === 'keybind' && <>
      <ResourceIdPicker kind="keybinds" value={object.keybind ?? ''}
        entries={textContext?.keybinds.map(entry => ({ id: entry.key, name: entry.label + ' · ' + entry.resolved })) ?? []}
        validId={value => value.length > 0 && !/\s/.test(value)} onChoose={keybind => update({ keybind })} />
      <small className="muted">Current key: {plainComponentText(object, textContext)}</small></>}
    {kind === 'hover' && <>
      <label className="field">Hover type<select value={action} onChange={event => update({ hoverEvent: { action: event.target.value,
        contents: event.target.value === 'show_text' ? '' : event.target.value === 'show_item' ? { id: 'minecraft:book', count: 1 }
          : { type: 'minecraft:pig', id: crypto.randomUUID() } } })}>
        <option value="show_text">Text</option><option value="show_item">Item</option><option value="show_entity">Entity</option>
      </select></label>
      {action === 'show_text' && <ComponentEditor label="Hover text" value={isChatComponent(contents) ? contents : ''} onChange={updateHover}
        textContext={textContext} catalog={catalog} epoch={epoch} multiline />}
      {action === 'show_item' && <>
        {catalog ? <RegistryPicker label="Hover item" value={String(hoverObject.id ?? 'minecraft:book')} onChange={id => updateHover({ ...hoverObject, id })}
          catalog={catalog} epoch={epoch} /> : <label className="field">Hover item<input value={String(hoverObject.id ?? 'minecraft:book')}
            onChange={event => updateHover({ ...hoverObject, id: event.target.value })} /></label>}
        <label className="field">Count<input type="number" min={1} step={1} value={Number(hoverObject.count ?? 1)} onChange={event => updateHover({ ...hoverObject, count: Number(event.target.value) })} /></label>
        <details><summary>Item components</summary><ItemComponentFields value={hoverObject.components} catalog={catalog}
          onChange={components => updateHover({ ...hoverObject, components })} /></details>
      </>}
      {action === 'show_entity' && <>
        {catalog ? <RegistryPicker label="Entity type" kind="entities" value={String(hoverObject.type ?? 'minecraft:pig')} onChange={type => updateHover({ ...hoverObject, type })}
          catalog={catalog} epoch={epoch} /> : <label className="field">Entity type<input value={String(hoverObject.type ?? 'minecraft:pig')}
            onChange={event => updateHover({ ...hoverObject, type: event.target.value })} /></label>}
        <label className="field">Entity UUID<input value={String(hoverObject.id ?? '')} onChange={event => updateHover({ ...hoverObject, id: event.target.value })} /></label>
        <label className="check-field"><input type="checkbox" checked={hoverObject.name !== undefined} onChange={event => {
          const next = { ...hoverObject }; if (event.target.checked) { next.name = ''; } else { delete next.name; } updateHover(next)
        }} />Include an entity name</label>
        {hoverObject.name !== undefined && <ComponentEditor label="Entity name" value={isChatComponent(hoverObject.name) ? hoverObject.name : ''}
          onChange={name => updateHover({ ...hoverObject, name })} textContext={textContext} catalog={catalog} epoch={epoch} />}
      </>}
      {!['show_text', 'show_item', 'show_entity'].includes(action) && <p className="muted">Use Fields to edit this hover event.</p>}
    </>}
    {kind === 'fields' && <ValueEditor label="Text component" value={advanced} onChange={next => {
      version.current++; setAdvanced(next); setError('')
    }} />}
    {error && <p className="field-error" role="alert">{error}</p>}
    <div className="component-inspector-actions"><button type="button" className="mc-button mc-button--small" onClick={close}>Cancel</button>
      <button type="button" className="mc-button mc-button--green mc-button--small" disabled={checking} onClick={() => void submit()}>{checking ? 'Checking…' : 'Apply'}</button></div>
  </section></ComponentEditingScope>
}
