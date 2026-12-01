import type { Catalog, CriteriaTarget, Criterion } from '../types.ts'
import { isRegistryId } from './registryPicker.ts'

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
  tag: 'Registry tag',
  durability: 'Durability remaining',
  data_component: 'Data component',
  enchantment_tag: 'Enchantment tag',
  and: 'All of',
  or: 'Any of',
  not: 'None of',
}

export interface ComponentCondition { component: string; equals?: unknown }
export interface DoubleRange { min?: number; max?: number; min_inclusive?: boolean; max_inclusive?: boolean }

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
    types.push('durability', 'data_component', 'enchantment_tag')
  }
  if (depth < MAX_CRITERIA_DEPTH) {
    types.push('and', 'or', 'not')
  }
  return types
}

export function exactCriterion(id: string): Criterion {
  return { type: 'exact', value: id }
}

export function parseCriteriaJson(text: string): { value: unknown } | undefined {
  try {
    return { value: JSON.parse(text) }
  } catch {
    return
  }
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
    return `${criterionLabels[type]} (${value.length})`
  }
  if (type === 'data_component' && isObject(value)) {
    return typeof value.component === 'string' && value.component ? value.component : 'Data component'
  }
  if (type === 'durability' && isObject(value)) {
    const start = value.min === undefined ? '' : `${value.min_inclusive === false ? '>' : '≥'} ${value.min}%`
    const end = value.max === undefined ? '' : `${value.max_inclusive === false ? '<' : '≤'} ${value.max}%`
    return `Durability ${start} ${end}`.trim()
  }
  return typeof value === 'string' && value ? value : criterionLabels[type] ?? type
}

function isObject(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function isResourceId(value: unknown): value is string {
  return typeof value === 'string' && (isRegistryId(value) || isRegistryId('minecraft:' + value.replace(/^:/, '')))
}

export function criterionProblem(criterion: unknown, target: CriteriaTarget, depth = 1): string | undefined {
  if (!isObject(criterion) || typeof criterion.type !== 'string' || !('value' in criterion)) {
    return 'Choose a criterion.'
  }
  const type = criterionName(criterion.type)
  const value = criterion.value
  if (depth > MAX_CRITERIA_DEPTH || (depth === MAX_CRITERIA_DEPTH && isGroup(type))) {
    return 'Criteria may have at most 16 levels.'
  }
  if (!allowedCriteria(target, depth).includes(type)) {
    return type.includes(':') && isResourceId(type) && target !== 'dimension' && target !== 'statistic'
      ? undefined : 'This filter is unavailable for the objective.'
  }
  if (isGroup(type)) {
    if (!Array.isArray(value) || !value.length) {
      return 'A group needs at least one criterion.'
    }
    for (const child of value) {
      const problem = criterionProblem(child, target, depth + 1)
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
  } else if (type === 'data_component' && (!isObject(value) || !isResourceId(value.component))) {
    return 'Choose a data component.'
  } else if (type === 'durability') {
    if (!isObject(value) || (value.min === undefined && value.max === undefined)) {
      return 'Enter a minimum or maximum remaining durability.'
    }
    const min = value.min ?? 0
    const max = value.max ?? 100
    if (typeof min !== 'number' || typeof max !== 'number' || !Number.isFinite(min) || !Number.isFinite(max)
        || min < 0 || max > 100 || min > max
        || (min === max && ((value.min !== undefined && value.min_inclusive === false) || (value.max !== undefined && value.max_inclusive === false)))) {
      return 'Durability needs a non-empty range between 0 and 100 percent.'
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
