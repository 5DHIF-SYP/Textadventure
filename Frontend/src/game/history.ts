import type { CommandResult } from '../api/types.ts'
import { uiText } from '../content/en.ts'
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
  if (response.status === 'rejected') {
    return {
      message: response.code === 'TOO_HEAVY' && !message.trim() ? uiText.inventory.tooHeavy : message,
      rejected: true,
    }
  }

  const { inventory, result } = response
  const entry = inventory ? { message, inventory: formatInventory(inventory) } : { message }
  switch (result?.kind) {
    case 'active-quests':
      return { ...entry, message: [message, formatActiveQuests(result.quests)].filter(Boolean).join('\n') }
    case 'game-time':
      return { ...entry, message: [message, formatGameTime(result.gameTime)].filter(Boolean).join('\n') }
    default:
      return entry
  }
}
