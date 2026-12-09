import type { GameApi } from '../api/types';
import { demoLocationKey } from '../api/session';
import messages from './messages.en.json' with { type: 'json' };
import views from './views.json' with { type: 'json' };
export function createMockGameApi(
    storage?: Pick<Storage, 'getItem' | 'setItem'>,
): GameApi {
    let location: keyof typeof views = 'start';
    try {
        if (storage?.getItem(demoLocationKey) === 'corridor') location = 'corridor';
    } catch {
        // The demo can start normally when browser storage cannot be read.
    }

    const startedAt = Date.now();
    const [hour, minute] = views.start.gameTime.time.split(':').map(Number);
    const minutesPerDay = 24 * 60;
    const realMillisecondsPerDemoDay = 20 * 60 * 1000;

    function currentView() {
        const elapsed = Math.floor(Math.max(0, Date.now() - startedAt) * minutesPerDay / realMillisecondsPerDemoDay);
        const total = hour * 60 + minute + elapsed;
        const minuteOfDay = total % minutesPerDay;
        const time = [Math.floor(minuteOfDay / 60), minuteOfDay % 60]
            .map((part) => String(part).padStart(2, '0')).join(':');
        return { ...views[location], gameTime: { day: views.start.gameTime.day + Math.floor(total / minutesPerDay), time } };
    }

    return {
        async getView(signal) {
            signal?.throwIfAborted();
            return currentView();
        },
        async sendCommand({ text }, signal) {
            signal?.throwIfAborted();
            const command = text.trim().toLowerCase();
            const view = currentView();

            if (['inventory', 'inv', 'i', 'backpack', 'show inventory', 'show backpack'].includes(command)) {
                return {
                    status: 'ok', message: '', view,
                    inventory: {
                        items: [{ key: 'flashlight', name: 'Flashlight', amount: 1, weightKg: 1 }],
                        weightKg: 1,
                        capacityKg: 20,
                    },
                };
            }

            if (command === 'show quests' || command === 'quests') {
                return {
                    status: 'ok', message: '', view,
                    result: { kind: 'active-quests', quests: [
                        { title: 'Find the chalk', objectives: ['Look for chalk in the classroom'] },
                    ] },
                };
            }

            if (command === 'time') {
                return {
                    status: 'ok', message: '', view,
                    result: { kind: 'game-time', gameTime: {
                        date: `Day ${view.gameTime.day}`, time: view.gameTime.time,
                    } },
                };
            }

            if (command === 'look') {
                return { status: 'ok', message: messages.look, view };
            }

            const goingNorth = ['n', 'north', 'go north'].includes(command);
            const goingSouth = ['s', 'south', 'go south'].includes(command);
            if ((goingNorth && location === 'start') || (goingSouth && location === 'corridor')) {
                location = goingNorth ? 'corridor' : 'start';
                try {
                    storage?.setItem(demoLocationKey, location);
                } catch {
                    // Keep the current demo location in memory if storage is unavailable.
                }
                return {
                    status: 'ok',
                    message: goingNorth ? messages.moveNorth : messages.moveSouth,
                    view: currentView(),
                };
            }

            if (/^(?:go )?(?:n|north|e|east|s|south|w|west)$/.test(command)) {
                return { status: 'rejected', code: 'MOVE_BLOCKED', message: messages.moveBlocked };
            }

            return { status: 'rejected', code: 'UNKNOWN_COMMAND', message: messages.unknownCommand };
        },
    };
}
