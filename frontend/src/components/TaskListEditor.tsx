import type { Catalog, Task } from '../types.ts'
import { labelFor } from '../lib/quests.ts'
import { customTaskFields, taskDisplayIcon, updateCustomTaskFields } from '../lib/taskEditor.ts'
import type { TaskKind } from '../lib/taskEditor.ts'
import { attributeAmountInput, integerInput, taskInputId, taskQuantity } from '../lib/questWizard.ts'
import type { InputDrafts, TaskRow } from '../lib/questWizard.ts'
import { ButtonSymbol } from './ButtonSymbol.tsx'
import { CriteriaSummary } from './CriteriaSummary.tsx'
import { CriterionPreview } from './CriterionPreview.tsx'
import { ItemIcon } from './ItemIcon.tsx'
import { ItemComponentFields } from './ItemComponentFields.tsx'
import { ValueEditor, ValueSummary } from './ValueEditor.tsx'
import { valueFields } from '../lib/value.ts'
import type { OpenPicker } from './ValuePicker.tsx'
import { criteriaTarget, criterionName, describeCriterion, exactId, isGroup } from '../lib/criteria.ts'

interface TaskListEditorProps {
  kind: TaskKind
  rows: TaskRow[]
  inputs: InputDrafts
  catalog: Catalog
  epoch: number
  activeTrigger?: string
  onInput: (id: string, text: string) => void
  onChange: (key: string, task: Task) => void
  onRemove: (key: string) => void
  onPick: (key: string) => void
  onOpenPicker: OpenPicker
  onChooseType: (key?: string) => void
}

export function TaskListEditor({ kind, rows, inputs, catalog, epoch, activeTrigger, onInput, onChange, onRemove,
  onPick, onOpenPicker, onChooseType }: TaskListEditorProps) {
  const addId = 'quest-add-' + kind
  const types = kind === 'objective' ? catalog.objectiveTypes : catalog.rewardTypes
  return <>
    <div className="wizard-task-list">
      {rows.map(({ key, task }, index) => {
        const targetId = taskInputId(key, 'target')
        const typeId = taskInputId(key, 'type')
        const componentsId = taskInputId(key, 'components')
        const quantity = taskQuantity(task)
        const quantityId = quantity && taskInputId(key, quantity.field)
        const amountId = taskInputId(key, 'amount')
        const amountText = inputs[amountId] ?? String(task.amount ?? '')
        const isItem = task.type === 'vuequests:item'
        const inlineOnly = task.type === 'vuequests:experience' || task.type === 'vuequests:experience_levels' || task.type === 'vuequests:acknowledgement'
        const pickerTask = kind === 'reward' && ['vuequests:item', 'vuequests:advancement', 'vuequests:loot_table', 'vuequests:attribute'].includes(task.type)
        const target = taskTarget(kind, task, catalog)
        const label = taskTypeLabel(kind, task.type)
        const changeQuantity = (text: string) => {
          if (!quantity || !quantityId) {
            return
          }
          onInput(quantityId, text)
          const value = integerInput(text, quantity.min, quantity.max)
          if (value === undefined) {
            return
          }
          if (quantity.field === 'itemCount') {
            onChange(key, { ...task, item: { ...task.item, id: task.item?.id ?? '', count: value } })
          } else {
            onChange(key, { ...task, [quantity.field]: value })
          }
        }
        return <div key={key} className="wizard-task" data-active={activeTrigger === targetId || activeTrigger === typeId || undefined}>
          <div className="wizard-task-row">
            <button type="button" id={targetId} className="wizard-task-target" aria-label={'Edit ' + kind + ' ' + (index + 1) + ': ' + label}
              aria-expanded={inlineOnly ? undefined : activeTrigger === targetId}
              aria-controls={inlineOnly ? undefined : pickerTask ? 'quest-wizard-picker' : 'quest-wizard-panel'} onClick={() => onPick(key)}>
              {kind === 'objective' && task.criteria && isGroup(criterionName(task.criteria.type))
                ? <CriterionPreview criterion={task.criteria} catalog={catalog} epoch={epoch}
                    iconFallback={taskDisplayIcon(kind, task)} subtitle={label}/>
                : <><ItemIcon id={taskDisplayIcon(kind, task)} epoch={epoch} />
                  <span><strong>{target || label}</strong>{target && <small>{label}</small>}</span></>}
            </button>
            {quantity && quantityId && <label className="field wizard-task-quantity">{quantity.label}
              <input id={quantityId} type="text" inputMode="numeric" value={inputs[quantityId] ?? String(quantity.value)}
                aria-invalid={integerInput(inputs[quantityId] ?? String(quantity.value), quantity.min, quantity.max) === undefined}
                onChange={event => changeQuantity(event.target.value)} />
            </label>}
            {task.type === 'vuequests:attribute' && <label className="field wizard-task-quantity">Amount
              <input id={amountId} type="text" inputMode="decimal" value={amountText}
                aria-invalid={attributeAmountInput(amountText) === undefined} onChange={event => {
                  const text = event.target.value
                  onInput(amountId, text)
                  const amount = attributeAmountInput(text)
                  if (amount !== undefined) {
                    onChange(key, { ...task, amount })
                  }
                }} />
            </label>}
            <button type="button" className="mc-button mc-button--icon mc-button--small mc-button--red"
              aria-label={'Remove ' + kind + ' ' + (index + 1)} onClick={() => onRemove(key)}><ButtonSymbol symbol="close" /></button>
          </div>
          <div className="wizard-task-actions">
            <button type="button" id={typeId} className="mc-button mc-button--small" aria-expanded={activeTrigger === typeId}
              aria-controls="quest-wizard-picker" onClick={() => onChooseType(key)}>Change type</button>
            {isItem && <details className="advanced-fields">
              <summary>Item components</summary>
              <div id={componentsId}><ItemComponentFields value={task.item?.components} catalog={catalog} open={onOpenPicker}
                onChange={components => onChange(key, { ...task, item: { ...task.item, id: task.item?.id ?? '', components } })} /></div>
            </details>}
          </div>
        </div>
      })}
    </div>
    {!rows.length && <p className="muted">No {kind === 'objective' ? 'objectives' : 'rewards'} yet.</p>}
    <button type="button" id={addId} className={'mc-button wizard-add' + (activeTrigger === addId ? ' mc-button--green' : '')}
      disabled={!types.length} aria-expanded={activeTrigger === addId} aria-controls="quest-wizard-picker" onClick={() => onChooseType()}>
      <ButtonSymbol symbol="plus" /> Add {kind}
    </button>
  </>
}

export function TaskSummary({ kind, rows, catalog, epoch }: Pick<TaskListEditorProps, 'kind' | 'rows' | 'catalog' | 'epoch'>) {
  if (!rows.length) {
    return <p className="muted">None</p>
  }
  return <ul className="wizard-summary-tasks" data-kind={kind}>
    {rows.map(({ key, task }) => {
      const quantity = taskQuantity(task)
      const criterion = kind === 'objective' ? task.criteria : undefined
      const target = taskTarget(kind, task, catalog)
      const criteriaDetails = criterion && (criterionName(criterion.type) !== 'exact' || !target) ? criterion : undefined
      const components = task.item?.components
      const fields = !criterion && (!target && !quantity ? customTaskFields(kind, task) : components)
      return <li key={key}>
        <div className="wizard-summary-task-row">
          <ItemIcon id={taskDisplayIcon(kind, task)} epoch={epoch} />
          <span className="wizard-summary-task-label"><strong>{taskTypeLabel(kind, task.type)}</strong>
            {target && !criteriaDetails && <small title={criterion && exactId(criterion)}>{target}</small>}</span>
          {quantity && <span>{quantity.value}</span>}
          {task.type === 'vuequests:attribute' && task.amount !== undefined && <span>+{task.amount}</span>}
        </div>
        {criteriaDetails && <CriteriaSummary criterion={criteriaDetails} profiles={catalog.criteria?.componentFields} catalog={catalog} />}
        {fields && Object.keys(fields).length > 0 && <details className="advanced-fields">
          <summary>{components ? 'Item components' : 'Custom fields'}</summary>
          <ValueSummary value={fields} />
        </details>}
      </li>
    })}
  </ul>
}

export function CustomTaskEditor({ kind, row, catalog, onChange }:
  Pick<TaskListEditorProps, 'kind' | 'catalog' | 'onChange'> & { row: TaskRow }) {
  const { key, task } = row
  const id = taskInputId(key, 'fields')
  const types = kind === 'objective' ? catalog.objectiveTypes : catalog.rewardTypes
  const fields = types.find(type => type.id === task.type)?.fields
  return <div id={id} tabIndex={-1}><ValueEditor label="Custom fields" value={customTaskFields(kind, task)}
    fixedType fieldNames={fields} onChange={value => onChange(key, updateCustomTaskFields(kind, task, valueFields(value)))} /></div>
}

function taskTarget(kind: TaskKind, task: Task, catalog: Catalog): string | undefined {
  const target = kind === 'objective' ? criteriaTarget(task.type) : undefined
  const id = exactId(task.criteria)
  if (task.type === 'vuequests:travel_coordinates') {
    return `${id || 'Choose dimension'}: (${task.min_x}, ${task.min_y}, ${task.min_z}) to (${task.max_x}, ${task.max_y}, ${task.max_z})`
  }
  if (task.type === 'vuequests:statistic') {
    return id ? `${task.stat_type} / ${id}` : 'Choose statistic'
  }
  if (target === 'item' && id) {
    return catalog.items.find(entry => entry.id === id)?.name ?? id
  }
  if (target === 'entity' && id) {
    return catalog.entities.find(entry => entry.id === id)?.name ?? id
  }
  if (target) {
    return describeCriterion(task.criteria)
  }
  if (task.type === 'vuequests:item') {
    return catalog.items.find(entry => entry.id === task.item?.id)?.name ?? task.item?.id
  }
  if (task.type === 'vuequests:advancement') {
    return task.advancement || 'Choose advancement'
  }
  if (task.type === 'vuequests:loot_table') {
    return task.loot_table || 'Choose loot table'
  }
  if (task.type === 'vuequests:command') {
    return task.command || 'Enter command'
  }
  if (task.type === 'vuequests:acknowledgement') {
    return 'Click to acknowledge'
  }
  if (task.type === 'vuequests:attribute') {
    return catalog.attributes?.find(entry => entry.id === task.attribute)?.name ?? (task.attribute || 'Choose attribute')
  }
}

function taskTypeLabel(kind: TaskKind, type: string): string {
  if (kind === 'objective' && type === 'vuequests:experience_levels') {
    return 'Reach experience level'
  }
  if (kind === 'reward' && type === 'vuequests:advancement') {
    return 'Advancement reward'
  }
  return taskTypeNames[type] ?? labelFor(type)
}

const taskTypeNames: Record<string, string> = {
  'vuequests:collect_item': 'Collect item',
  'vuequests:entity': 'Slay entity',
  'vuequests:submit_item': 'Submit item',
  'vuequests:travel_dimension': 'Visit dimension',
  'vuequests:travel_biome': 'Visit biome',
  'vuequests:travel_coordinates': 'Visit coordinates',
  'vuequests:travel_structure': 'Visit structure',
  'vuequests:statistic': 'Achieve statistic',
  'vuequests:acknowledgement': 'Acknowledgement',
  'vuequests:advancement': 'Get advancement',
  'vuequests:item': 'Item reward',
  'vuequests:experience': 'Experience',
  'vuequests:experience_levels': 'Experience levels',
  'vuequests:loot_table': 'Loot table',
  'vuequests:command': 'Command',
  'vuequests:attribute': 'Attribute boost',
}

const typeHints: Record<string, { icon: string; description: string }> = {
  'vuequests:collect_item': { icon: 'minecraft:cobblestone', description: 'Require a quantity of an item.' },
  'vuequests:entity': { icon: 'minecraft:iron_sword', description: 'Require kills of an entity type.' },
  'vuequests:submit_item': { icon: 'minecraft:hopper', description: 'Take matching items when the player clicks the objective.' },
  'vuequests:travel_dimension': { icon: 'minecraft:obsidian', description: 'Visit a loaded dimension.' },
  'vuequests:travel_biome': { icon: 'minecraft:grass_block', description: 'Visit a loaded biome.' },
  'vuequests:travel_coordinates': { icon: 'minecraft:compass', description: 'Reach an inclusive box of block coordinates in a dimension.' },
  'vuequests:travel_structure': { icon: 'minecraft:stone_bricks', description: 'Visit a structure piece.' },
  'vuequests:statistic': { icon: 'minecraft:writable_book', description: 'Reach a target in a Minecraft statistic.' },
  'vuequests:acknowledgement': { icon: 'minecraft:paper', description: 'Click the objective to acknowledge it.' },
  'vuequests:advancement': { icon: 'minecraft:enchanted_book', description: 'Require a Minecraft advancement.' },
  'vuequests:item': { icon: 'minecraft:chest', description: 'Give the player an item stack.' },
  'vuequests:experience': { icon: 'minecraft:experience_bottle', description: 'Give the player experience.' },
  'vuequests:experience_levels': { icon: 'minecraft:experience_bottle', description: 'Give the player whole experience levels.' },
  'vuequests:loot_table': { icon: 'minecraft:chest', description: 'Roll a loaded loot table for the player.' },
  'vuequests:command': { icon: 'minecraft:command_block', description: 'Run a command as the claiming player.' },
  'vuequests:attribute': { icon: 'minecraft:golden_apple', description: 'Apply an additive player attribute modifier.' },
}

const advancementRewardHint = { icon: 'minecraft:enchanted_book', description: 'Grant a Minecraft advancement.' }

export function TaskTypePicker({ kind, catalog, epoch, value, onChoose }:
  { kind: TaskKind; catalog: Catalog; epoch: number; value?: string; onChoose: (type: string) => void }) {
  const types = kind === 'objective' ? catalog.objectiveTypes : catalog.rewardTypes
  const order = Object.keys(typeHints)
  const rank = (id: string) => id in typeHints ? order.indexOf(id) : order.length
  const choices = [...types].sort((a, b) => rank(a.id) - rank(b.id))
  return <div className="wizard-type-choices">
    {value && !choices.some(type => type.id === value) && <p className="muted">{value} is currently unavailable.</p>}
    {choices.map(({ id }) => {
      const hint = kind === 'reward' && id === 'vuequests:advancement' ? advancementRewardHint
        : kind === 'objective' && id === 'vuequests:experience_levels' ? { icon: 'minecraft:experience_bottle', description: 'Reach an experience level without spending XP.' } : typeHints[id]
      return <button key={id} type="button" className="mc-button wizard-type-choice"
        aria-pressed={value ? value === id : undefined} onClick={() => onChoose(id)}>
        <ItemIcon id={hint?.icon ?? (kind === 'objective' ? 'minecraft:book' : 'minecraft:chest')} epoch={epoch} />
        <span><strong>{taskTypeLabel(kind, id)}</strong><small>{hint?.description ?? id}</small></span>
        <span aria-hidden="true">›</span>
      </button>
    })}
  </div>
}
