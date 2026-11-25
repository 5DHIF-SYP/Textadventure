import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { createServer } from 'vite';

let vite;
let GameScreen;
let createMockGameApi;

before(async () => {
  vite = await createServer({
    configFile: 'vite.config.ts',
    server: { middlewareMode: true },
    appType: 'custom',
  });
  ({ GameScreen } = await vite.ssrLoadModule('/src/components/GameScreen.tsx'));
  ({ createMockGameApi } = await vite.ssrLoadModule('/src/mocks/mockGameApi.ts'));
});

after(async () => {
  await vite?.close();
});

const emptyRoom = {
  location: { name: 'Quiet Hall', description: 'An empty hallway.' },
  directions: { north: 'A door.', east: 'A wall.', south: 'The entrance.', west: 'A window.' },
  gameTime: { day: 1, time: '08:15' },
  objects: [],
  npcs: [],
  interactions: [],
  players: [],
};

function renderView(view) {
  return renderToStaticMarkup(React.createElement(GameScreen, {
    view,
    entries: [{ id: 1, kind: 'view', view }],
    phase: 'ready',
    fixtureMode: false,
    onCommand: () => true,
    onRetry: () => {},
  }));
}

test('renders a room with empty object and player lists', () => {
  const markup = renderView(emptyRoom);

  assert.match(markup, /Quiet Hall/);
  assert.match(markup, /North/);
  assert.match(markup, /A door\./);
  assert.match(markup, /A wall\./);
  assert.match(markup, /The entrance\./);
  assert.match(markup, /A window\./);
  assert.match(markup, /You can see/);
  assert.match(markup, /No visible objects\./);
  assert.doesNotMatch(markup, /<h3>Players<\/h3>/);
});

test('renders objects, NPCs, interactions, and visible players', () => {
  const markup = renderView({
    ...emptyRoom,
    objects: [{ name: 'Noticeboard', description: 'Covered in announcements.', ascii: '+--+' }],
    npcs: [{ name: 'Hall Monitor', description: 'Watching the hall.' }],
    interactions: ['Read the Noticeboard'],
    players: [{ name: 'Alex', description: 'Looking around.' }],
  });

  for (const visibleText of ['You can see', 'Noticeboard', 'Covered in announcements.', '+--+', 'Hall Monitor', 'Read the Noticeboard', 'Alex']) {
    assert.ok(markup.includes(visibleText), `expected room output to contain ${visibleText}`);
  }
});

test('renders an object-specific command response', () => {
  const markup = renderToStaticMarkup(React.createElement(GameScreen, {
    view: emptyRoom,
    entries: [{
      id: 2,
      kind: 'message',
      text: 'You examine it.',
      presentation: { type: 'object', object: { name: 'Key', description: 'A brass key.', ascii: '[=]' } },
    }],
    phase: 'ready',
    fixtureMode: false,
    onCommand: () => true,
    onRetry: () => {},
  }));

  assert.match(markup, /A brass key\./);
  assert.match(markup, /\[=\]/);
});

test('renders a reusable ASCII animation from command history', () => {
  const markup = renderToStaticMarkup(React.createElement(GameScreen, {
    view: emptyRoom,
    entries: [{ id: 3, kind: 'message', text: 'The door opens.', presentation: { type: 'animation', animation: 'door_open' } }],
    phase: 'ready',
    fixtureMode: false,
    onCommand: () => true,
    onRetry: () => {},
  }));

  assert.match(markup, /class="ta-animation"/);
  assert.match(markup, /______|\[door_open\]/);
});

test('renders plain text and AI responses in the history', () => {
  const markup = renderToStaticMarkup(React.createElement(GameScreen, {
    view: emptyRoom,
    entries: [
      { id: 4, kind: 'message', text: 'A room description.' },
      { id: 5, kind: 'message', text: 'The AI understood your request.', presentation: { type: 'ai', text: 'A helpful answer.' } },
    ],
    phase: 'ready',
    fixtureMode: false,
    onCommand: () => true,
    onRetry: () => {},
  }));

  assert.match(markup, /A room description\./);
  assert.match(markup, /A helpful answer\./);
  assert.match(markup, /ta-ai-response/);
});

test('shows the destination tile returned after a valid move', async () => {
  const api = createMockGameApi({ getItem: () => null, setItem: () => {} });
  const result = await api.sendCommand({ text: 'go north' });

  assert.equal(result.status, 'ok');
  if (result.status !== 'ok') return;
  assert.match(renderView(result.view), /Main Corridor/);
});

test('a rejected move does not return a replacement room view', async () => {
  const api = createMockGameApi({ getItem: () => null, setItem: () => {} });
  const result = await api.sendCommand({ text: 'go east' });

  assert.equal(result.status, 'rejected');
  assert.equal('view' in result, false);
});
