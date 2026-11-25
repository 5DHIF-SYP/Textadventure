import type { GameTime } from '../game/gameTime.ts'
import type { Inventory } from '../game/inventory.ts'
import type { Quest } from '../game/quests.ts'

export type CommandResult =
  | { kind: 'inventory'; inventory: Inventory }
  | { kind: 'active-quests'; quests: Quest[] }
  | { kind: 'game-time'; gameTime: GameTime }

interface CommandResponse {
  message: string
  result?: CommandResult
}

export async function submitCommand(command: string): Promise<CommandResponse> {
  const response = await fetch('/api/commands', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ text: command }),
  })
  const body = await response.json().catch(() => null) as CommandResponse | null
  const message = typeof body?.message === 'string' ? body.message : ''

  if (!response.ok) {
    throw new Error(message || `Command failed (HTTP ${response.status}).`)
  }
  if (!body || typeof body.message !== 'string') {
    throw new Error('The server returned an invalid command response.')
  }

  return body
}
