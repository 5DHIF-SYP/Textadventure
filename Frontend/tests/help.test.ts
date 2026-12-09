import { afterEach, describe, expect, it, vi } from 'vitest';
import { readHelp } from '../src/api/help';
import { helpText } from '../src/content/help.en';

afterEach(() => vi.unstubAllGlobals());

describe('player help (E13-02, E13-11)', () => {
    it.each([
        { demo: false, guide: helpText.guide },
        { demo: true, guide: helpText.demo },
    ])('provides local instructions without a network request (demo: $demo)', async ({ demo, guide }) => {
        const request = vi.fn<typeof fetch>().mockRejectedValue(new Error('Server unavailable'));
        vi.stubGlobal('fetch', request);

        await expect(readHelp(demo, new AbortController().signal)).resolves.toBe(guide);

        expect(request).not.toHaveBeenCalled();
        expect(guide).not.toMatch(/\/api\/|Authorization|Bearer|GET |POST /);
    });

    it('explains the supported gameplay commands and console controls', async () => {
        const guide = await readHelp(false, new AbortController().signal);

        for (const instruction of [
            'look', 'go north', 'go east', 'go south', 'go west', 'look at <object>',
            'take <item>', 'drop <item>', 'inventory', 'carrying limit', 'use <item>',
            'combine <item> with <item>', 'talk to <character>', 'show quests', 'time',
            'open <object>', 'give <item> to <character>',
            'answer <number> to <character>',
            'pet <animal>', 'interact with <object>', 'take <amount> <item>',
            'buy <amount> <item> from <character>', 'exchange <amount> <item> for <currency> with <character>',
            'Up/Down', 'Escape', 'Jump to latest',
        ]) {
            expect(guide).toContain(instruction);
        }
    });

    it.each([false, true])('honors cancellation (demo: %s)', async (demo) => {
        const controller = new AbortController();
        controller.abort();

        await expect(readHelp(demo, controller.signal)).rejects.toMatchObject({ name: 'AbortError' });
    });
});
