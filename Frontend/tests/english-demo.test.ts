import { expect, it } from 'vitest';
import { createMockGameApi } from '../src/mocks/mockGameApi';

it('E13-02 returns English demo messages for successful and rejected commands', async () => {
    const api = createMockGameApi();

    await expect(api.sendCommand({ text: 'look' })).resolves.toMatchObject({
        status: 'ok',
        message: 'You look around.',
    });
    await expect(api.sendCommand({ text: 'go north' })).resolves.toMatchObject({
        status: 'ok',
        message: 'You walk north.',
    });
    await expect(api.sendCommand({ text: 'go east' })).resolves.toMatchObject({
        status: 'rejected',
        code: 'MOVE_BLOCKED',
        message: "You can't go that way.",
    });
    await expect(api.sendCommand({ text: 'go south' })).resolves.toMatchObject({
        status: 'ok',
        message: 'You walk south.',
    });
    await expect(api.sendCommand({ text: 'chalk' })).resolves.toMatchObject({
        status: 'rejected',
        code: 'UNKNOWN_COMMAND',
        message: "I don't understand that command.",
    });
});
