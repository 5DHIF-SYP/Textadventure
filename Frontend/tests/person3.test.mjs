import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createServer } from 'vite'
import { commandHistoryEntry, questUpdateEntry } from '../src/game/history.ts'
import { createHttpGameApi } from '../src/api/client.ts'
import views from '../src/mocks/views.json' with { type: 'json' }

function serverReply(t, command, body) {
  const payload = { status: 'ok', view: views.start, ...body }
  const fetch = t.mock.fn(async () => Response.json(payload))

  return createHttpGameApi(fetch).sendCommand({ text: command }).then((response) => {
    assert.equal(fetch.mock.callCount(), 1)
    const [url, request] = fetch.mock.calls[0].arguments
    assert.equal(url, '/api/game/commands')
    assert.equal(request.method, 'POST')
    assert.deepEqual(JSON.parse(request.body), { text: command })
    return commandHistoryEntry(response)
  })
}

test('E05-02, E05-09, E13-06: empty inventory after a command', async (t) => {
  const entry = await serverReply(t, 'show inventory', {
    message: '',
    inventory: { items: [], weightKg: 0, capacityKg: 20 },
  })
  assert.equal(entry.inventory, [
    '+---------------------+',
    '| Inventory           |',
    '| (empty)             |',
    '| Weight: 0 / 20 kg   |',
    '+---------------------+',
  ].join('\n').replaceAll('   |', ' |').replaceAll('-----+', '---+'))
})

test('E05-04, E13-06: filled inventory uses server weight and keeps its ASCII frame', async (t) => {
  const entry = await serverReply(t, 'inventory', {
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
  const rows = entry.inventory.split('\n')
  assert.equal(rows[0], rows.at(-1))
  assert.ok(rows.every((row) => row.length === rows[0].length))
  assert.match(entry.inventory, /- Flashlight × 1/)
  assert.match(entry.inventory, /- Battery × 2/)
  assert.match(entry.inventory, /Weight: 8 \/ 20 kg/)
})

test('E05-04, E13-06: weight is rounded for display from the server totals', async (t) => {
  const entry = await serverReply(t, 'inventory', {
    message: '',
    inventory: {
      items: [{ key: 'chalk', name: 'Chalk', amount: 3, weightKg: 0.1 }],
      weightKg: 0.30500000000000005,
      capacityKg: 19.875,
    },
  })
  assert.match(entry.inventory, /Weight: 0\.31 \/ 19\.88 kg/)
})

test('E05-04: an overweight pickup shows the server rejection in history', async (t) => {
  const message = 'You cannot carry this item. It exceeds your weight limit.'
  const entry = await serverReply(t, 'pick up toolbox', {
    status: 'rejected', code: 'OVERWEIGHT', message,
  })
  assert.deepEqual(entry, { message, rejected: true })
})

test('E09-06: the quest command displays server titles and objectives', async (t) => {
  const entry = await serverReply(t, 'show quests', {
    message: '',
    result: {
      kind: 'active-quests',
      quests: [{ title: 'Find the key', objectives: ['Talk to Rosie', 'Check the office'] }],
    },
  })
  assert.equal(entry.message, 'Active quests\n\nFind the key\n- Talk to Rosie\n- Check the office')
})

test('E09-06: an empty active quest list has a readable reply', async (t) => {
  const entry = await serverReply(t, 'show quests', {
    message: '',
    result: { kind: 'active-quests', quests: [] },
  })
  assert.equal(entry.message, 'No active quests.')
})

test('E08-06: the time command renders the date and time exactly as supplied', async (t) => {
  const entry = await serverReply(t, 'time', {
    message: '',
    result: { kind: 'game-time', gameTime: { date: 'Day 12', time: '07:04' } },
  })
  assert.equal(entry.message, 'Game time: Day 12, 07:04')
})

test('quest updates use the same objective format as quest command replies', () => {
  assert.deepEqual(questUpdateEntry({
    kind: 'quest-update',
    quest: { title: 'Find the key', objectives: ['Check the office'] },
  }), { message: 'Quest update: Find the key\n- Check the office' })
})

test('a text-only command reply does not produce an inventory frame', async (t) => {
  const entry = await serverReply(t, 'look', { message: 'You are in the office.' })
  assert.deepEqual(entry, { message: 'You are in the office.' })
})

test('E05-02, E13-06: initial app has no inventory, while a reply uses preformatted markup', async () => {
  const server = await createServer({
    configFile: false,
    server: { middlewareMode: true, ws: false },
    oxc: { jsx: { runtime: 'automatic' } },
  })
  try {
    const { GameScreen } = await server.ssrLoadModule('/src/components/GameScreen.tsx')
    const props = { phase: 'ready', fixtureMode: false, onCommand: () => true, onRetry: () => {} }
    const initial = renderToStaticMarkup(createElement(GameScreen, {
      ...props, view: views.start, entries: [{ id: 1, kind: 'view', view: views.start }],
    }))
    assert.match(initial, /role="log"/)
    assert.doesNotMatch(initial, /inventory-frame/)

    const inventory = '+---------+\n| Battery |\n+---------+'
    const entries = [{ id: 1, kind: 'reply', reply: { message: '', inventory } }]
    const reply = renderToStaticMarkup(createElement(GameScreen, { ...props, entries }))
    assert.ok(reply.includes(`<pre class="inventory-frame">${inventory}</pre>`))
  } finally {
    await server.close()
  }
})
