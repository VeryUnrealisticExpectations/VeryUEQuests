import type { ComponentTextContext, Position, Quest, Section, Task } from '../types.ts'
import { plainComponentText } from './components.ts'
import { exactCriterion } from './criteria.ts'

export const DEFAULT_QUEST_BACKGROUND = 'vuequests:quest_backgrounds/background_icon_square'

export const allQuests = (sections: Section[]) => sections.flatMap(section => section.quests)
export const labelFor = (id: string) => id.split(':').at(-1)!.replaceAll('_', ' ').replaceAll('/', ' / ')

export function newSection(): Section {
  return { section_id: crypto.randomUUID(), name: 'New section', icon: 'minecraft:book', disabled: false, modLoaded: '', priority: 0, quests: [] }
}

export function sortSections(sections: Section[], textContext: ComponentTextContext): Section[] {
  return [...sections].sort((a, b) => (a.priority ?? 0) - (b.priority ?? 0)
    || plainComponentText(a.name, textContext).localeCompare(plainComponentText(b.name, textContext), undefined, { sensitivity: 'accent' })
    || a.section_id.localeCompare(b.section_id))
}

export function moveSection(sections: Section[], id: string, targetId: string, position: 'before' | 'after', textContext: ComponentTextContext): Section[] {
  const ordered = sortSections(sections, textContext)
  const index = ordered.findIndex(section => section.section_id === id)
  const anchor = ordered.findIndex(section => section.section_id === targetId)
  if (index < 0 || anchor < 0 || id === targetId) {
    return sections
  }
  const insertion = anchor + (position === 'after' ? 1 : 0)
  const target = insertion - (index < insertion ? 1 : 0)
  if (index === target) {
    return sections
  }
  const [moved] = ordered.splice(index, 1)
  ordered.splice(target, 0, moved)
  return ordered.map((section, priority) => ({ ...section, priority }))
}

export function newQuest(sectionId: string, position: Position): Quest {
  return {
    quest_id: crypto.randomUUID(), section_id: sectionId, position,
    display: { title: 'New quest', subtitle: '', description: '', icon: 'minecraft:book', tooltip: '' },
    objectives: [], rewards: [], dependencies: [],
  }
}

export function newTask(kind: 'objective' | 'reward', type: string, id: string = crypto.randomUUID()): Task {
  const identity = kind === 'objective' ? { objective_id: id } : { reward_id: id }
  if (type === 'vuequests:collect_item' || type === 'vuequests:submit_item') {
    return { ...identity, type, criteria: exactCriterion('minecraft:cobblestone'), count: 1 }
  }
  if (type === 'vuequests:entity') {
    return { ...identity, type, criteria: exactCriterion('minecraft:zombie'), count: 1 }
  }
  if (type === 'vuequests:advancement') {
    return kind === 'objective' ? { ...identity, type, criteria: exactCriterion('') } : { ...identity, type, advancement: '' }
  }
  if (type === 'vuequests:item') {
    return { ...identity, type, item: { id: 'minecraft:diamond', count: 1 } }
  }
  if (type === 'vuequests:experience') {
    return { ...identity, type, experience: 1 }
  }
  if (type === 'vuequests:experience_levels') {
    return { ...identity, type, levels: 1 }
  }
  if (type === 'vuequests:loot_table') {
    return { ...identity, type, loot_table: '' }
  }
  if (type === 'vuequests:command') {
    return { ...identity, type, command: '' }
  }
  if (type === 'vuequests:attribute') {
    return { ...identity, type, attribute: '', amount: 1 }
  }
  if (type === 'vuequests:travel_dimension' || type === 'vuequests:travel_biome' || type === 'vuequests:travel_structure') {
    return { ...identity, type, criteria: exactCriterion('') }
  }
  if (type === 'vuequests:travel_coordinates') {
    return { ...identity, type, criteria: exactCriterion('minecraft:overworld'), min_x: 0, min_y: 0, min_z: 0, max_x: 0, max_y: 0, max_z: 0 }
  }
  if (type === 'vuequests:statistic') {
    return { ...identity, type, stat_type: 'minecraft:custom', criteria: exactCriterion(''), count: 1 }
  }
  return { ...identity, type }
}

export function dependencyProblem(sections: Section[]): string | null {
  const quests = allQuests(sections)
  const index = new Map(quests.map(quest => [quest.quest_id, quest]))
  if (index.size !== quests.length) {
    return 'Quest IDs must be unique.'
  }
  const complete = new Set<string>()
  const visiting = new Set<string>()
  function visit(id: string): string | null {
    if (visiting.has(id)) {
      return 'This dependency would create a cycle.'
    }
    if (complete.has(id)) {
      return null
    }
    const quest = index.get(id)
    if (!quest) {
      return 'A prerequisite quest is missing.'
    }
    visiting.add(id)
    for (const dependency of quest.dependencies) {
      const problem = visit(dependency)
      if (problem) {
        return problem
      }
    }
    visiting.delete(id)
    complete.add(id)
    return null
  }
  for (const quest of quests) {
    const problem = visit(quest.quest_id)
    if (problem) {
      return problem
    }
  }
  return null
}

export function updateQuest(sections: Section[], id: string, update: (quest: Quest) => Quest): Section[] {
  return sections.map(section => ({ ...section, quests: section.quests.map(quest => quest.quest_id === id ? update(quest) : quest) }))
}

export function connectQuests(sections: Section[], prerequisite: string, dependent: string): Section[] {
  return changeQuestDependency(sections, prerequisite, dependent, 'connect')
}

export function toggleQuestDependency(sections: Section[], prerequisite: string, dependent: string): Section[] {
  return changeQuestDependency(sections, prerequisite, dependent, 'toggle')
}

export function setPrerequisite(dependencies: string[], id: string, included: boolean): string[] {
  return included ? [...new Set([...dependencies, id])] : dependencies.filter(entry => entry !== id)
}

function changeQuestDependency(sections: Section[], prerequisite: string, dependent: string, action: 'connect' | 'toggle'): Section[] {
  if (prerequisite === dependent) {
    throw new Error('A quest cannot depend on itself.')
  }
  const quests = allQuests(sections)
  if (!quests.some(quest => quest.quest_id === prerequisite)) {
    throw new Error('The prerequisite quest is missing.')
  }
  const to = quests.find(quest => quest.quest_id === dependent)
  if (!to) {
    throw new Error('The dependent quest is missing.')
  }
  const remove = action === 'toggle' && to.dependencies.includes(prerequisite)
  const clearReverse = action === 'toggle' && !remove
  const updated = sections.map(section => ({ ...section, quests: section.quests.map(quest => {
    if (quest.quest_id === dependent) {
      return { ...quest, dependencies: setPrerequisite(quest.dependencies, prerequisite, !remove) }
    }
    if (clearReverse && quest.quest_id === prerequisite) {
      return { ...quest, dependencies: setPrerequisite(quest.dependencies, dependent, false) }
    }
    return quest
  }) }))
  const problem = dependencyProblem(updated)
  if (problem) {
    throw new Error(problem)
  }
  return updated
}

export const GRID_SNAP_STEPS = [0, 1, 2, 5, 10, 12, 16, 20, 25, 32] as const

export function snapQuestPosition(position: Position, modifiers: { ctrlKey?: boolean; shiftKey?: boolean } = {}, increment?: number): Position {
  const step = increment === undefined ? (modifiers.ctrlKey ? 5 : 1) : Math.max(1, increment)
  return { x: Math.round(position.x / step) * step || 0, y: Math.round(position.y / step) * step || 0 }
}

export function removeQuests(sections: Section[], ids: Set<string>): Section[] {
  return sections.map(section => ({ ...section, quests: section.quests.filter(quest => !ids.has(quest.quest_id))
    .map(quest => ({ ...quest, dependencies: quest.dependencies.filter(id => !ids.has(id)) })) }))
}

export function normalizeSections(sections: Section[]): Section[] {
  return sections.map(section => ({ ...section, modLoaded: section.modLoaded ?? '', disabled: section.disabled ?? false, priority: section.priority ?? 0,
    quests: (section.quests ?? []).map(quest => ({ ...quest, objectives: quest.objectives ?? [], rewards: quest.rewards ?? [], dependencies: quest.dependencies ?? [] })) }))
}
