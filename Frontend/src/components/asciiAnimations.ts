export interface AsciiAnimation {
    frames: string[];
    intervalMs: number;
}

export const asciiAnimations: Record<string, AsciiAnimation> = {
    door_open: {
        intervalMs: 450,
        frames: [
            '  ______  \n |      | \n |  []  | \n |______|',
            '  ______  \n |    / | \n |   /  | \n |__/___|',
        ],
    },
    use_item: {
        intervalMs: 350,
        frames: ['    .-.    \n   (   )   \n    `-\'    ', '     *     \n    /_\\    \n     |     '],
    },
    event: {
        intervalMs: 300,
        frames: ['     !     \n    /|\\    \n     |     ', '    \\|/    \n   --*--   \n    /|\\    '],
    },
    joke: {
        intervalMs: 500,
        frames: ['  (•_•)    \n  <)  )╯   \n   /  \\', '  ( •_•)>  \n  <(  (    \n   /  \\'],
    },
};
