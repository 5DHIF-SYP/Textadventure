import { expect, test, vi } from 'vitest'
import { commandHistoryEntry, questUpdateEntry } from '../src/game/history.ts'
import { createHttpGameApi } from '../src/api/client.ts'
import type { CommandResult } from '../src/api/types.ts'
import views from '../src/mocks/views.json'

type Reply = Omit<Extract<CommandResult, { status: 'ok' }>, 'status' | 'view'> |
  Extract<CommandResult, { status: 'rejected' }>

function serverReply(command: string, body: Reply) {
  const payload = { status: 'ok', view: views.start, ...body }
  const fetch = vi.fn<typeof globalThis.fetch>().mockResolvedValue(Response.json(payload))

  return createHttpGameApi(fetch).sendCommand({ text: command }).then((response) => {
    expect(fetch).toHaveBeenCalledTimes(1)
    const [url, request] = fetch.mock.calls[0]
    expect(url).toBe('/api/game/commands')
    expect(request?.method).toBe('POST')
    expect(request?.body).toBe(JSON.stringify({ text: command }))
    return commandHistoryEntry(response)
  })
}

test('E05-02, E05-09, E13-06: empty inventory after a command', async () => {
  const entry = await serverReply('show inventory', {
    message: '',
    inventory: { items: [], weightKg: 0, capacityKg: 20 },
  })
  expect(entry.inventory).toBe([
    '+-------------------+',
    '| Inventory         |',
    '| (empty)           |',
    '| Weight: 0 / 20 kg |',
    '+-------------------+',
  ].join('\n'))
})

test('E05-04, E13-06: filled inventory uses server weight and keeps its ASCII frame', async () => {
  const entry = await serverReply('inventory', {
    message: '',
    inventory: {
      items: [
        { key: 'battery', name: 'Battery', amount: 2, weightKg: 2 },
        { key: 'flashlight', name: 'Flashlight', amount: 1, weightKg: 4 },
      ],
      weightKg: 8,
      capacityKg: 20,
    },
  })
  const rows = (entry.inventory ?? '').split('\n')
  expect(rows[0]).toBe(rows.at(-1))
  expect(rows.every((row) => row.length === rows[0].length)).toBe(true)
  expect(entry.inventory).toContain('- Flashlight × 1')
  expect(entry.inventory).toContain('- Battery × 2')
  expect(entry.inventory).toContain('Weight: 8 / 20 kg')
})

test('E05-04, E13-06: weight is rounded for display from the server totals', async () => {
  const entry = await serverReply('inventory', {
    message: '',
    inventory: {
      items: [{ key: 'chalk', name: 'Chalk', amount: 3, weightKg: 0.1 }],
      weightKg: 0.30500000000000005,
      capacityKg: 19.875,
    },
  })
  expect(entry.inventory).toContain('Weight: 0.31 / 19.88 kg')
})

test('E05-04: an overweight pickup shows the server rejection in history', async () => {
  const message = 'You cannot carry this item. It exceeds your weight limit.'
  const entry = await serverReply('pick up toolbox', {
    status: 'rejected', code: 'TOO_HEAVY', message,
  })
  expect(entry).toEqual({ message, rejected: true })
})

test('E09-06: the quest command displays server titles and objectives', async () => {
  const entry = await serverReply('show quests', {
    message: '',
    result: {
      kind: 'active-quests',
      quests: [{ title: 'Find the key', objectives: ['Talk to Rosie', 'Check the office'] }],
    },
  })
  expect(entry.message).toBe('Active quests\n\nFind the key\n- Talk to Rosie\n- Check the office')
})

test('E09-06: an empty active quest list has a readable reply', async () => {
  const entry = await serverReply('show quests', {
    message: '',
    result: { kind: 'active-quests', quests: [] },
  })
  expect(entry.message).toBe('No active quests.')
})

test('E08-06: the time command renders the date and time exactly as supplied', async () => {
  const entry = await serverReply('time', {
    message: '',
    result: { kind: 'game-time', gameTime: { date: 'Day 12', time: '07:04' } },
  })
  expect(entry.message).toBe('Game time: Day 12, 07:04')
})

test('quest updates use the same objective format as quest command replies', () => {
  expect(questUpdateEntry({
    kind: 'quest-update',
    quest: { title: 'Find the key', objectives: ['Check the office'] },
  })).toEqual({ message: 'Quest update: Find the key\n- Check the office' })
})

test('a text-only command reply does not produce an inventory frame', async () => {
  const entry = await serverReply('look', { message: 'You are in the office.' })
  expect(entry).toEqual({ message: 'You are in the office.' })
})
