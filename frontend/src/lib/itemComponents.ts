import type { Catalog } from '../types.ts'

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

export function isNumericComponent(component: string): boolean {
  return numberComponents.has(component)
}

export function componentDefault(component: string, catalog?: Catalog): unknown {
  return structuredClone(defaults[component] ?? catalog?.criteria?.componentExamples?.[component]
    ?? (isNumericComponent(component) ? 0 : ''))
}
