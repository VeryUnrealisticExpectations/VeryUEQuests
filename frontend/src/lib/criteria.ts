import type { Catalog, ComponentFieldCatalog, ComponentFieldSpec, CriteriaTarget, Criterion, NumericBounds } from '../types.ts'
import { isResourceId } from './registryPicker.ts'
import { isValueRecord } from './value.ts'

export const MAX_CRITERIA_DEPTH = 16

const targetByObjective: Readonly<Partial<Record<string, CriteriaTarget>>> = {
  'vuequests:collect_item': 'item',
  'vuequests:submit_item': 'item',
  'vuequests:entity': 'entity',
  'vuequests:travel_biome': 'biome',
  'vuequests:travel_structure': 'structure',
  'vuequests:advancement': 'advancement',
  'vuequests:travel_dimension': 'dimension',
  'vuequests:travel_coordinates': 'dimension',
  'vuequests:statistic': 'statistic',
}

export const criterionLabels: Readonly<Record<string, string>> = {
  exact: 'Exact ID',
  namespace: 'Namespace',
  tag: 'Tags',
  durability: 'Durability remaining',
  data_component: 'Data component',
  enchantment_tag: 'Enchantment tag',
  and: 'All of',
  or: 'Any of',
  not: 'None of',
}

export type ComponentFieldCheck = { path: string[] } & ({ equals: unknown; range?: never } | { range: DoubleRange; equals?: never })
export interface ComponentCondition {
  component: string
  fields?: ComponentFieldCheck[]
  equals?: unknown
  range?: DoubleRange
  remaining_percent?: DoubleRange
}
export interface DoubleRange extends NumericBounds { min_inclusive?: boolean; max_inclusive?: boolean }

export function componentFieldPathKey(path: string[]): string {
  return JSON.stringify(path)
}

export function criteriaTarget(type: string): CriteriaTarget | undefined {
  return targetByObjective[type]
}

export function criterionName(type: string): string {
  return type.replace(/^vuequests:/, '')
}

export function isGroup(type: string): boolean {
  return type === 'and' || type === 'or' || type === 'not'
}

export function allowedCriteria(target: CriteriaTarget, depth = 1): string[] {
  if (target === 'dimension' || target === 'statistic') {
    return ['exact']
  }
  const types = ['exact', 'namespace']
  if (target !== 'advancement') {
    types.push('tag')
  }
  if (target === 'item') {
    types.push('data_component', 'enchantment_tag')
  }
  if (depth < MAX_CRITERIA_DEPTH) {
    types.push('and', 'or', 'not')
  }
  return types
}

export function exactCriterion(id: string): Criterion {
  return { type: 'exact', value: id }
}

export function exactId(criterion?: Criterion): string | undefined {
  return criterion && criterionName(criterion.type) === 'exact' && typeof criterion.value === 'string' ? criterion.value : undefined
}

export function describeCriterion(criterion?: Criterion): string {
  if (!criterion) {
    return 'Choose a criterion'
  }
  const type = criterionName(criterion.type)
  const value = criterion.value
  if (isGroup(type) && Array.isArray(value)) {
    return `${criterionLabels[type]} (${value.length ? describeCriterion(value[0] as Criterion) : 'Choose a condition'})`
  }
  if (type === 'data_component' && isValueRecord(value)) {
    const name = typeof value.component === 'string' && value.component ? value.component : 'Data component'
    if (Array.isArray(value.fields)) {
      const [check] = value.fields
      if (value.fields.length === 1 && Array.isArray(check?.path)) {
        const field = check.path[0] === 'levels' && check.path.length === 2
          ? check.path[1] : check.path.join('.').replaceAll('_', ' ') || 'value'
        const durability = value.component === 'minecraft:damage' && check.path[0] === 'remaining_percent'
        const comparison = isValueRecord(check.range) ? rangeText(check.range, durability ? '%' : '', durability ? 'durability remaining' : field)
          : typeof check.equals === 'object' ? 'equals value' : '= ' + String(check.equals)
        return isValueRecord(check.range) ? comparison : name + ' · ' + field + ' ' + comparison
      }
      return name + ' · ' + value.fields.length + ' field checks'
    }
    if (isValueRecord(value.remaining_percent)) {
      return rangeText(value.remaining_percent, '%', 'durability remaining')
    }
    if (isValueRecord(value.range)) {
      return rangeText(value.range, '', name)
    }
    if (Object.hasOwn(value, 'equals')) {
      return name + ' · ' + (typeof value.equals === 'object' ? 'Equals value' : '= ' + String(value.equals))
    }
    return name
  }
  if (type === 'durability' && isValueRecord(value)) {
    return rangeText(value, '%', 'durability remaining')
  }
  return typeof value === 'string' && value ? value : criterionLabels[type] ?? type
}

export function rangeText(range: { min?: unknown; max?: unknown; min_inclusive?: unknown; max_inclusive?: unknown }, unit = '', subject = 'value') {
  if (range.min !== undefined && range.max !== undefined) {
    return `${range.min}${unit} ${range.min_inclusive === false ? '<' : '≤'} ${subject} ${range.max_inclusive === false ? '<' : '≤'} ${range.max}${unit}`
  }
  if (range.min !== undefined) {
    return `${subject} ${range.min_inclusive === false ? '>' : '≥'} ${range.min}${unit}`
  }
  if (range.max !== undefined) {
    return `${subject} ${range.max_inclusive === false ? '<' : '≤'} ${range.max}${unit}`
  }
  return 'Choose bounds'
}

export interface CriterionFrame { label: string; itemId?: string }

export function criterionFrames(criterion: Criterion, catalog?: Catalog): CriterionFrame[] {
  const type = criterionName(criterion.type)
  if (isGroup(type) && Array.isArray(criterion.value) && criterion.value.length) {
    return (criterion.value as Criterion[]).flatMap(child => criterionFrames(child, catalog)
      .map(frame => ({...frame, label: `${criterionLabels[type]} (${frame.label})`})))
  }
  const id = exactId(criterion)
  const item = id ? catalog?.items.find(entry => entry.id === id) : undefined
  const entity = id ? catalog?.entities.find(entry => entry.id === id) : undefined
  return [{label: item?.name ?? entity?.name ?? describeCriterion(criterion), itemId: item?.id}]
}

export function criterionProblem(criterion: unknown, target: CriteriaTarget, depth = 1, profiles?: ComponentFieldCatalog): string | undefined {
  if (!isValueRecord(criterion) || typeof criterion.type !== 'string' || !('value' in criterion)) {
    return 'Choose a criterion.'
  }
  const type = criterionName(criterion.type)
  const value = criterion.value
  if (depth > MAX_CRITERIA_DEPTH || (depth === MAX_CRITERIA_DEPTH && isGroup(type))) {
    return 'Criteria may have at most 16 levels.'
  }
  if (!allowedCriteria(target, depth).includes(type) && !(target === 'item' && type === 'durability')) {
    return type.includes(':') && isResourceId(type) && target !== 'dimension' && target !== 'statistic'
      ? undefined : 'This filter is unavailable for the objective.'
  }
  if (isGroup(type)) {
    if (!Array.isArray(value) || !value.length) {
      return 'A group needs at least one criterion.'
    }
    for (const child of value) {
      const problem = criterionProblem(child, target, depth + 1, profiles)
      if (problem) {
        return problem
      }
    }
  } else if (type === 'exact' && !isResourceId(value)) {
    return 'Choose a valid registry ID.'
  } else if (type === 'namespace' && (typeof value !== 'string' || !/^[a-z0-9_.-]+$/.test(value))) {
    return 'Enter a valid namespace.'
  } else if ((type === 'tag' || type === 'enchantment_tag') && !isResourceId(typeof value === 'string' ? value.replace(/^#/, '') : value)) {
    return 'Choose a valid tag ID.'
  } else if (type === 'data_component' && (!isValueRecord(value) || !isResourceId(value.component))) {
    return 'Choose a data component.'
  } else if (type === 'data_component' && isValueRecord(value)) {
    const operators = ['fields', 'equals', 'range', 'remaining_percent'].filter(operator => Object.hasOwn(value, operator))
    if (operators.length > 1) {
      return 'Choose one component comparison.'
    }
    if (value.remaining_percent !== undefined && value.component !== 'minecraft:damage' && value.component !== 'damage') {
      return 'Remaining durability requires the damage component.'
    }
    if (value.range !== undefined || value.remaining_percent !== undefined) {
      const percent = value.remaining_percent !== undefined
      return rangeProblem(percent ? value.remaining_percent : value.range, percent ? { min: 0, max: 100 } : undefined)
    }
    if (Object.hasOwn(value, 'fields')) {
      const component = String(value.component).replace(/^:?([^:]+)$/, 'minecraft:$1')
      return componentFieldsProblem(value.fields, profiles ? profiles[component] ?? [] : undefined)
    }
  } else if (type === 'durability') {
    return rangeProblem(value, { min: 0, max: 100 })
  }
}

function componentFieldsProblem(fields: unknown, specs?: ComponentFieldSpec[]): string | undefined {
  if (!Array.isArray(fields) || fields.length === 0) {
    return 'Choose at least one component field.'
  }
  const paths = new Set<string>()
  for (const check of fields) {
    if (!isValueRecord(check) || !Array.isArray(check.path) || check.path.length > 16
        || check.path.some(part => typeof part !== 'string' || !part.trim())) {
      return 'Choose a valid component field.'
    }
    const path = componentFieldPathKey(check.path)
    if (paths.has(path)) {
      return 'Check each component field once.'
    }
    paths.add(path)
    const equals = Object.hasOwn(check, 'equals')
    if (equals === Object.hasOwn(check, 'range')) {
      return 'Choose one comparison per component field.'
    }
    const spec = specs?.find(field => componentFieldPathKey(field.path) === path)
    if (specs && !spec) {
      return 'Choose a registered component field.'
    }
    if (!equals) {
      if (spec && !spec.supportsRange) {
        return spec.label + ' does not support numeric ranges.'
      }
      const problem = rangeProblem(check.range, spec)
      if (problem) {
        return problem
      }
    } else if (!isPlainValue(check.equals)) {
      return 'Enter a plain value for the component field.'
    } else if (spec?.wholeNumbers && !Number.isInteger(check.equals)) {
      return 'Enter a whole number for ' + spec.label + '.'
    } else if (spec?.supportsRange && typeof check.equals === 'number' && !numberInBounds(check.equals, spec)) {
      return 'Enter a value within the bounds for ' + spec.label + '.'
    }
  }
}

function isPlainValue(value: unknown): boolean {
  if (Array.isArray(value)) {
    return value.every(isPlainValue)
  }
  if (isValueRecord(value)) {
    return Object.values(value).every(isPlainValue)
  }
  return typeof value === 'boolean' || typeof value === 'string' || (typeof value === 'number' && Number.isFinite(value))
}

function numberInBounds(value: unknown, bounds: NumericBounds): value is number {
  return typeof value === 'number' && Number.isFinite(value)
    && value >= (bounds.min ?? -Number.MAX_VALUE) && value <= (bounds.max ?? Number.MAX_VALUE)
}

function rangeProblem(value: unknown, bounds: NumericBounds & { wholeNumbers?: boolean } = {}): string | undefined {
  if (!isValueRecord(value) || (value.min === undefined && value.max === undefined)) {
    return 'Enter a minimum or maximum.'
  }
  const min = value.min ?? bounds.min ?? -Number.MAX_VALUE
  const max = value.max ?? bounds.max ?? Number.MAX_VALUE
  if (bounds.wholeNumbers && ((value.min !== undefined && !Number.isInteger(value.min))
      || (value.max !== undefined && !Number.isInteger(value.max)))) {
    return 'Enter whole numbers for the range bounds.'
  }
  if (!numberInBounds(min, bounds) || !numberInBounds(max, bounds) || min > max
      || (min === max && ((value.min !== undefined && value.min_inclusive === false) || (value.max !== undefined && value.max_inclusive === false)))) {
    return 'Enter a non-empty numeric range within the allowed bounds.'
  }
  if (bounds.wholeNumbers) {
    const first = value.min !== undefined && value.min_inclusive === false ? min + 1 : min
    const last = value.max !== undefined && value.max_inclusive === false ? max - 1 : max
    if (first > last) {
      return 'The range must contain a whole number.'
    }
  }
}

export function exactIds(target: CriteriaTarget, catalog: Catalog, statType?: string): string[] {
  switch (target) {
    case 'item': return catalog.items.map(item => item.id)
    case 'entity': return catalog.entities.map(entity => entity.id)
    case 'biome': return catalog.biomes ?? []
    case 'structure': return catalog.structures ?? []
    case 'advancement': return catalog.advancements
    case 'dimension': return catalog.dimensions ?? []
    case 'statistic': return catalog.statisticTypes?.find(type => type.id === statType)?.values ?? []
  }
}
