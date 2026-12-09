import { uiText } from '../content/en.ts'

export interface Quest {
  title: string
  objectives: string[]
}

function formatQuest(quest: Quest): string {
  return [quest.title, ...quest.objectives.map((objective) => `- ${objective}`)].join('\n')
}

export function formatActiveQuests(quests: Quest[]): string {
  return quests.length === 0
    ? uiText.quests.empty
    : [uiText.quests.active, ...quests.map(formatQuest)].join('\n\n')
}

export function formatQuestUpdate(quest: Quest): string {
  return uiText.quests.update(formatQuest(quest))
}
