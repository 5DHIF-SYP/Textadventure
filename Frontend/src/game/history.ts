import type { CommandResult } from '../api/types.ts'
import { formatGameTime } from './gameTime.ts'
import { formatInventory } from './inventory.ts'
import { formatActiveQuests, formatQuestUpdate } from './quests.ts'
import type { Quest } from './quests.ts'

export interface HistoryEntry {
  message: string
  inventory?: string
  rejected?: boolean
}

export interface QuestUpdateEvent {
  kind: 'quest-update'
  quest: Quest
}

export function questUpdateEntry(event: QuestUpdateEvent): HistoryEntry {
  return { message: formatQuestUpdate(event.quest) }
}

export function commandHistoryEntry(response: CommandResult): HistoryEntry {
  const { message } = response
  if (response.status === 'rejected') return { message, rejected: true }

  const { result } = response
  switch (result?.kind) {
    case 'inventory':
      return { message, inventory: formatInventory(result.inventory) }
    case 'active-quests':
      return { message: [message, formatActiveQuests(result.quests)].filter(Boolean).join('\n') }
    case 'game-time':
      return { message: [message, formatGameTime(result.gameTime)].filter(Boolean).join('\n') }
    default:
      return { message }
  }
}
