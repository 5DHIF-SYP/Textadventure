import type { GameTime } from '../game/gameTime';
import type { InventoryView } from '../game/inventory';
import type { Quest } from '../game/quests';

export interface GameView {
    location: { name: string; description: string; roomKey?: string; position?: MapPosition };
    directions?: Partial<Record<'north' | 'east' | 'south' | 'west', string>>;
    gameTime?: { day: number; date?: string; time: string };
    /** Optional view extensions; the current server contract may send visible items in command text instead. */
    objects?: VisibleEntity[];
    npcs?: VisibleEntity[];
    interactions?: string[];
    players?: VisiblePlayer[];
}

/** The player's own tile: x/y on the floor grid, z = floor level (0 = EG, 1 = OG). */
export interface MapPosition {
    x: number;
    y: number;
    z: number;
}

export interface VisibleEntity {
    name: string;
    description?: string;
    ascii?: string;
}

export interface VisiblePlayer {
    name: string;
    description?: string;
}

export interface CommandRequest {
    text: string;
}

export const maxCommandLength = 1000;

export type CommandDetails =
    | { kind: 'active-quests'; quests: Quest[] }
    | { kind: 'game-time'; gameTime: GameTime };

export type CommandResult =
    | { status: 'ok'; message: string; view: GameView; inventory?: InventoryView; result?: CommandDetails }
    | { status: 'rejected'; code: string; message: string };

/** The session player's own saved tile, from GET /api/debug/location (diagnostics only). */
export interface DebugLocation {
    worldKey: string;
    roomKey: string;
    roomName?: string;
    tileKey: string;
    x: number;
    y: number;
    z: number;
}

export interface GameApi {
    getView(signal?: AbortSignal): Promise<GameView>;
    sendCommand(request: CommandRequest, signal?: AbortSignal): Promise<CommandResult>;
    getDebugLocation?(signal?: AbortSignal): Promise<DebugLocation>;
}
