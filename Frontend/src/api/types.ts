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
    | { status: 'ok'; message: string; view: GameView; presentation?: CommandPresentation }
    | { status: 'rejected'; code: string; message: string };

export type CommandPresentation =
    | { type: 'text' | 'ai'; text: string }
    | { type: 'object'; object: VisibleEntity }
    | { type: 'animation'; animation: string };

export interface GameApi {
    getView(signal?: AbortSignal): Promise<GameView>;
    sendCommand(request: CommandRequest, signal?: AbortSignal): Promise<CommandResult>;
}
