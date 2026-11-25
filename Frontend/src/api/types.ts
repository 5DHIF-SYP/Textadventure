export interface GameView {
    location: { name: string; description: string };
    directions: { north: string; east: string; south: string; west: string };
    gameTime: { day: number; time: string };
    objects?: VisibleEntity[];
    npcs?: VisibleEntity[];
    interactions?: string[];
    players?: VisiblePlayer[];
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

export type CommandResult =
    | { status: 'ok'; message: string; view: GameView }
    | { status: 'rejected'; code: string; message: string };

export interface GameApi {
    getView(signal?: AbortSignal): Promise<GameView>;
    sendCommand(request: CommandRequest, signal?: AbortSignal): Promise<CommandResult>;
}
