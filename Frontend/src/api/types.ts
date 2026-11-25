import type { GameTime } from '../game/gameTime';
import type { Inventory } from '../game/inventory';
import type { Quest } from '../game/quests';

export interface GameView {
    location: { name: string; description: string };
    directions: { north: string; east: string; south: string; west: string };
    gameTime: { day: number; time: string };
}

export interface CommandRequest {
    text: string;
}

export const maxCommandLength = 1000;

export type CommandDetails =
    | { kind: 'inventory'; inventory: Inventory }
    | { kind: 'active-quests'; quests: Quest[] }
    | { kind: 'game-time'; gameTime: GameTime };

export type CommandResult =
    | { status: 'ok'; message: string; view: GameView; result?: CommandDetails }
    | { status: 'rejected'; code: string; message: string };

export interface GameApi {
    getView(signal?: AbortSignal): Promise<GameView>;
    sendCommand(request: CommandRequest, signal?: AbortSignal): Promise<CommandResult>;
}
