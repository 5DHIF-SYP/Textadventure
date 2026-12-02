import { describe, expect, it } from 'vitest';
import { createMockGameApi } from '../src/mocks/mockGameApi';

describe('Local demo command flow (E01-01, E02-05, E13-01)', () => {
    it('returns the canonical inventory only in response to an inventory command (E05-02)', async () => {
        const api = createMockGameApi();
        const view = await api.getView();
        expect(view).not.toHaveProperty('inventory');
        await expect(api.sendCommand({ text: 'look' })).resolves.not.toHaveProperty('inventory');

        await expect(api.sendCommand({ text: 'show backpack' })).resolves.toEqual({
            status: 'ok', message: '', view,
            inventory: {
                items: [{ key: 'flashlight', name: 'Flashlight', amount: 1, weightKg: 1 }],
                weightKg: 1, capacityKg: 20,
            },
        });
    });

    it('returns the start view for look and the new view after movement', async () => {
        const api = createMockGameApi();
        const start = await api.getView();

        expect(start.location.name).toBe('Entrance Hall');
        await expect(api.sendCommand({ text: '  LOOK  ' })).resolves.toMatchObject({
            status: 'ok',
            view: start,
        });
        await expect(api.sendCommand({ text: 'go north' })).resolves.toMatchObject({
            status: 'ok',
            view: { location: { name: 'Main Corridor' } },
        });
        await expect(api.sendCommand({ text: 'go south' })).resolves.toMatchObject({
            status: 'ok',
            view: start,
        });
    });

    it('leaves the current view in place after rejecting a movement or unknown command', async () => {
        const api = createMockGameApi();
        const start = await api.getView();

        await expect(api.sendCommand({ text: 'go east' })).resolves.toMatchObject({
            status: 'rejected',
            code: 'MOVE_BLOCKED',
        });
        await expect(api.sendCommand({ text: 'fly to the moon' })).resolves.toMatchObject({
            status: 'rejected',
            code: 'UNKNOWN_COMMAND',
        });
        await expect(api.getView()).resolves.toEqual(start);
    });

    it('restores the demo location when recreated with the same session storage', async () => {
        const entries = new Map<string, string>();
        const storage = {
            getItem: (key: string) => entries.get(key) ?? null,
            setItem: (key: string, value: string) => { entries.set(key, value); },
        };
        const api = createMockGameApi(storage);

        await api.sendCommand({ text: 'go north' });

        await expect(createMockGameApi(storage).getView()).resolves.toMatchObject({
            location: { name: 'Main Corridor' },
        });
    });

    it('starts the demo when session storage cannot be read', async () => {
        const api = createMockGameApi({
            getItem: () => { throw new Error('Storage denied'); },
            setItem: () => undefined,
        });

        await expect(api.getView()).resolves.toMatchObject({
            location: { name: 'Entrance Hall' },
        });
    });

    it('returns successful movement and keeps the location when storage cannot be written', async () => {
        const api = createMockGameApi({
            getItem: () => null,
            setItem: () => { throw new Error('Storage quota exceeded'); },
        });

        await expect(api.sendCommand({ text: 'go north' })).resolves.toMatchObject({
            status: 'ok',
            view: { location: { name: 'Main Corridor' } },
        });
        await expect(api.getView()).resolves.toMatchObject({
            location: { name: 'Main Corridor' },
        });
    });

    it('leaves the location unchanged when a command is aborted', async () => {
        const api = createMockGameApi();
        const start = await api.getView();
        const signal = AbortSignal.abort();

        await expect(api.sendCommand({ text: 'go north' }, signal)).rejects.toMatchObject({
            name: 'AbortError',
        });
        await expect(api.getView()).resolves.toEqual(start);
    });
});
