export const helpText = {
    guide: [
        'Type a command and press Enter to send it.',
        'Use “look” to describe your surroundings.',
        'To move one tile, try “go north”, “go east”, “go south”, or “go west”.',
    ].join('\n'),
    demo: [
        'Type a command and press Enter to send it.',
        'Use “look” to describe your surroundings.',
        'In the demo, “go north” leads from the entrance to the corridor and “go south” leads back.',
    ].join('\n'),
    unavailable: 'Could not load help from the game server.',
} as const;
