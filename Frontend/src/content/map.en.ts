/** Floor-grid diagrams copied from Story/map/grid_map_sketch.md. */
export const asciiMapFloors = {
    eg: "        N\r\n        ▲\r\n   W ◄  ┼  ► O\r\n        ▼\r\n        S\r\n\r\n      00 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39 40 41 42 43 44 45 46 47\r\n                                                                                                           ┏━━┓  ┏━━┯━━┯━━┯━━┯━━┯━━┯━━┓  ┏━━━━━┓\r\n  0                                                                                                        ┃  ┃  ┃  │  │  │  │  │  │  ┃  ┃     ┃\r\n                                                                                                        ┏━━┛  ┣━━╃──┼──┼──┼──┼──┼──╆##┫  ┃     ┃\r\n  1                                                                                                     ┃ U01 ┃  │  │  │  │  │  │  #03┃  ┃ U04 ┃\r\n                                                                                                        ┣##┓  ┠──╆━━╈##╈##╈##╈━━┷##╋##┫  ┃     ┃\r\n  2                                                                                                     ┃  #  #  ┃  ┃05┃06┃07┃ U08 ┃09┃  ┃     ┃\r\n                                                                                                        ┠──╊━━┻##┛  ┗━━┻━━┻━━┻━━━━━┻━━┻━━┻##━━━┫\r\n  3                                                                                                     ┃  #                                   ┃\r\n                                                                                                        ┠──┨                                   ┃\r\n  4                                                                                                     ┃  ┃                                   ┃\r\n                                                                                                        ┠──┨                                ┏━━┛\r\n  5                                                                                                     ┃  ┃            Turnsaal            ┃\r\n                                                                                                        ┠──┨                                ┃\r\n  6                                                                                                     ┃  ┃                                ┃\r\n                                                                                                        ┠──┨                                ┗━━┓\r\n  7                                                                                                     ┃  ┃                                   ┃\r\n                                                                                                        ┠──┨           ┏━━┳━━┯━━┯━━┯━━┯━━┯━━┳━━┛\r\n  8                                                                                                     ┃  ┃           ┃V5#  │  │  │  │  │  ┃\r\n                                            ┏━━┓     ┏━━━━━┓              ┏━━━━━┓     ┏━━┓              ┠──╊━━┳━━┳━━┳━━╋━━╋━━╈━━┷━━╈━━╅──╆━━┛\r\n  9                                         ┃  ┃     ┃     ┃              ┃     ┃     ┃  ┃              ┃  ┃Az┃V1┃V2┃V3┃V4┃V6┃ Gym ┃  ┃  ┃\r\n              ┏━━┓                          ┠──╄━━┯━━┫     ┃              ┃     ┣━━┯━━╃──╄━━┓           ┠──╄##╇##╇##╇##╇##╇##╇━━┯##╇━━╃──╄━━┯━━┓\r\n 10           ┃  ┃                          ┃  │  │  #EP28 ┃              ┃EP17 #  │  │  │  ┃           ┃  │  │  │  │  │  │  │  │  │  │  │  │  ┃\r\n              ┠──╄━━┯━━┳━━━━━┓              ┣##┷━━╅──┨     ┃              ┃     ┠──╆━━┷━━╈━━┛           ┣━━┷━━┷━━╅──┼──╆━━╈##╈━━┷━━┷━━╈##╈━━┷━━┛\r\n 11           ┃  │  │  ┃     ┃              ┃     ┃  ┃     ┃              ┃     ┃  #     ┃              ┃        ┃  │  ┃  ┃11┃        ┃10┃\r\n              ┣##┷━━╅──┨     ┃              ┃     ┠──╊━━━━━┫              ┣━━━━━╉──┨     ┃              ┃        ┠──┼──┨  ┗━━┛        ┗━━┛\r\n 12           ┃     ┃  ┃EP36 ┃              ┃EP25 ┃  #     ┃              ┃     #  ┃EP16 ┃              ┃        ┃  │  ┃\r\n              ┃EP35 ┠──┨     ┃              ┃     ┠──┨EP26 ┃              ┃EP15 ┠──┨     ┃              ┃        ┠──╆##┻━━┓\r\n 13           ┃     #  #     ┃              ┃     ┃  ┃     ┃              ┃     ┃  ┃     ┃              ┃        ┃  #     ┃\r\n              ┣━━━━━╉──╊━━━━━┫              ┣━━━━━╉──╊━━━━━┫              ┣━━━━━╉──╊━━━━━┫              ┃        ┠──┨Wass ┃\r\n 14           ┃     #  ┃     ┃              ┃     ┃  #     ┃              ┃     ┃  #     ┃              ┃        ┃  ┃     ┃\r\n              ┃EP33 ┠──┨EP34 ┃              ┃EP23 ┠──┨     ┃              ┃     ┠──┨     ┃              ┃  CAD   ┠──╊━━━━━┫\r\n 15           ┃     ┃  #     ┃              ┃     #  ┃EP24 ┃              ┃EP13 ┃  ┃EP14 ┃              ┃        ┃  #Lager┃\r\n              ┣━━━━━╉──╊━━━━━┫              ┣━━━━━╉──╊━━┓  ┃              ┃     ┠──┨     ┃              ┃        ┠──┨  ┏━━┛\r\n 16           ┃     #  ┃     ┃              ┃     ┃  ┃  ┃  ┃              ┃     #  ┃     ┃              ┃        ┃  ┃  ┃\r\n              ┃     ┠──┨EP32 ┃              ┃     ┠──┨  ┗━━┫              ┣━━━━━╉──╊━━━━━┫              ┃        ┠──╊━━┛\r\n 17           ┃EP31 ┃  #     ┃              ┃EP21 #  #EP22 ┃              ┃EP11 #  #EP12 ┃              ┃        ┃  ┃\r\n           ┏━━╋━━━━━╉──╄━━┯━━╇━━┳━━┳━━━━━┓  ┣━━━━━╉──╄━━┯━━╇━━┳━━━━━┳━━┓  ┣━━━━━╉──╄━━┯━━╃──┳━━━━━━━━┳──╄━━┯━━╃──┼──╄━━┳━━┳━━┳━━┳━━┳━━┳━━━━━┳━━┓\r\n 18        ┃  ┃WC_W3#  │  │  │  |La┃L_W3b┃  ┃WC_W2#  │  │  │  #L_LR ┃HU┃  ┃WC_W1┃  │  │  │  ┃  Cafe  ┃  │  │  │  │  │T1┃T2┃E1┃E2┃Se┃Ko┃Besp ┃GG┃\r\n        ┏━━╃──╄━━┯##╃──┼──┼──┼──╄##╇━━┯##╇━━╇━━┯##╃──┼──┼──┼──╄━━┯━━╇##╇━━╇━━┯##╃──┼──┼──┼──╄━━┯━━┯##╃──┼──┼──┼──┼──┼##╄##╇##╇##╇##╇##╇━━┯##╇##┫\r\n 19     ┃  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  |  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  ┃\r\n        ┣##╈━━┷##╈##╈━━╅──╆━━┷━━┷━━╈##╈##┷━━╈━━┷##┷━━╅──╆━━┷##┷━━╈##┷━━┷━━┣##╈##╈──┼──┼──┼──┼──┼──┼──╆━━┷━━┷━━┷━━╈##╅──┼##╆##╈##╈##╈##╈━━┷━━┷━━┛\r\n 20     ┃X1┃EG37 ┃S1┃KU#  #  PRR   ┃29┃ MT  ┃  ROB   ┃  ┃  EDV2  ┃  EDV1  ┃Ps┃12┃  │  │  │  │  │==│  #  Konfsaal ┃S2|  │WU|Ad┃L ┃Ar┃LB┃\r\n        ┗━━┻━━━━━┻━━┻━━┻━━┻━━━━━━━━┻━━┻━━━━━┻━━━━━━━━┻━━┻━━━━━━━━┻━━━━━━━━┻━━┻━━┼──╆━━┷##╈━━┷━━┛━━┻━━┻━━━━━━━━━━━┻━━┻━━┷━━┻━━┻━━┻━━┻━━┛\r\n 21                                                                             ┃@ ┃ U13 ┃\r\n                                                                          ┏━━┯━━╃──┨  ┏━━┛\r\n 22                                                                       ┃  │  │  #  ┃\r\n                                            ┏━━━━━┳━━━━━┳━━━━━┳━━┳━━┳━━┳━━╃──┼──╆##┻━━┫\r\n 23                                         ┃ U14 ┃ U15 ┃ U16 ┃17┃19┃18┃  │  │  ┃ U20 ┃\r\n                                            ┗━━┳##╇##┯━━╇##┯━━╇##╇##╇##╃──╆━━╅──╄━━┓  ┣━━┓\r\n 24                                            ┃  │  │  │  │  │  │  │  │  #21┃  │  ┃  #23┃\r\n                                         ┏━━━━━┻━━╅──╆##┷━━┷━━┷━━╈━━╈##╈##╋━━┻##╅──╄##╋━━┻━━┓\r\n 25                                      ┃        ┃  #           ┃  ┃22┃  ┃     ┃  │  ┃ U24 ┃\r\n                                         ┃  U25   ┠──╊━━┓ U26 ┏━━┛  ┗━━┻━━┫ U27 ┣##╅──╄##┳━━┻━━┓\r\n 26                                      ┃        #  #U9┃     ┃           ┃     ┃  ┃  │  # U28 ┃\r\n                                         ┣━━━━━━━━╉──╊━━┻━━┳━━┛           ┗━━┳━━┛  ┣##╅──╄##┳━━┻━━┓\r\n 27                                      ┃        ┃  ┃     ┃                 ┃ U30 ┃  ┃  │  ┃ U32 ┃\r\n                                         ┃  U31   ┠──┨ U33 ┃                 ┗━━┳━━┛  ┣##╅──╄##┓  ┗━━┓\r\n 28                                      ┃        #  #     ┃                    ┃ U34 ┃  #  │  ┃     ┃\r\n                                         ┣━━━━━━━━╉──╊━━━━━┫                    ┗━━┳━━┛  ┣━━╅──╄━━┳━━┛\r\n 29                                      ┃        ┃  ┃     ┃                       ┃ U35 ┃  ┃  │  ┃\r\n                                         ┃        ┠──┨     ┃                       ┗━━┳━━┛  ┗##╈━━┛\r\n 30                                      ┃        #  ┃ U36 ┃                          ┃  U37   ┃\r\n                                         ┃        ┠──┨     ┃                          ┗━━┓  ┏━━┛\r\n 31                                      ┃  U38   ┃  #     ┃                             ┃  ┃\r\n                                         ┃        ┠──╊━━━━━┫                             ┗━━┛\r\n 32                                      ┃        ┃  ┃     ┃\r\n                                         ┃     ┏━━╃──┨ U39 ┃\r\n 33                                      ┃     ┃  │  #     ┃\r\n                                         ┣━━━━━╉──╆##┻━━━━━┫\r\n 34                                      ┃     #  ┃        ┃\r\n                                         ┃ U41 ┣━━┻━━┓ U40 ┃\r\n 35                                      ┃     ┃     ┃     ┃\r\n                                         ┗━━━━━┛     ┗━━━━━┛\r\n 36",
    og: "        N\r\n        ▲\r\n   W ◄  ┼  ► O\r\n        ▼\r\n        S\r\n\r\n      00 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31 32 33 34 35 36 37 38 39 40 41 42 43 44 45 46\r\n              ┏━━━━━┓  ┏━━┓  ┏━━━━━┳━━━━━━━━┳━━━━━┳━━┯━━┳━━━━━━━━┳━━━━━━━━┳━━━━━━━━┳━━┯━━┳━━━━━┳━━━━━━━━┳━━━━━┓                 ┏━━┓\r\n  0           ┃     ┃  ┃  ┃  ┃OG32 ┃        ┃     ┃  │  ┃        ┃        ┃        ┃  │  ┃     ┃        ┃     ┃                 ┃CL┃\r\n              ┃OG36 ┗━━╉──╊━━┛  ┏━━┛  OG30  ┃OG28 ┠──┼──┨  EDV5  ┃  OG22  ┃  OG20  ┠──┼──┨OG16 ┃  OG14  ┃OG12 ┗━━┳━━┳━━━━━┳━━━━━┻##╋━━━━━━━━━━━┓\r\n  1           ┃        ┃  ┃     ┃           ┃     #  │  ┃        ┃        ┃        #  │  #     ┃        ┃        ┃N1┃ ChS ┃Chem_Lab┃ NSCS_Lab  ┃\r\n        ┏━━┯━━╇##┯━━┯━━╃──╄##┯━━╇━━┯##┯━━┯━━╇━━┯##╃──┼──╄━━┯##┯━━╇##┯━━┯━━╇##┯━━┯━━╃──┼──╄━━┯##╇##┯━━┯━━╇##┯━━┯━━╇##╇━━┯##╇━━┯##┯━━╇━━┯━━┯##┳━━┛\r\n  2     ┃  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │  │==│@ │  │  │  │  │  │  │  │  │  │  │  │  ┃\r\n     ┏━━┻##╈━━┷##╅──┼──┼──╆##┷━━╈━━┷##┷━━┷━━╈##╅──┼──┼──╆##┷━━┷━━╈##┷━━┷━━╅──┼──┼──┼──┼──╆━━┷##┷━━╈━━┷━━┷━━┷##╈##╈##╅──╆##╈━━┷##┷━━┷━━╈━━┷━━┛\r\n  3  ┃L_S3 ┃     ┃  │  │  #     ┃           ┃  #  │  │  ┃        ┃        ┃  │  │  │  │  ┃        ┃           ┃T1┃  ┃  #01┃           ┃\r\n     ┗━━┓  ┃L_S4 ┣##╈━━┷━━┫CABS ┃   OG29    ┃Sv┣##╈##╈##┫  EDV4  ┃  EDV3  ┣##╈##╈━━╅──╆━━┛        ┃    Bib    ┗━━┫T2┠──╊━━┫  Physik   ┃\r\n  4     ┃  ┃     ┃35┃     ┃     ┃           ┃  ┃04┃02┃05┃        ┃        ┃GS┃03┃  ┃  ┃           ┃              ┃  #  #06┃           ┃\r\n        ┗━━┻━━━━━┻━━┛     ┗━━━━━┻━━━━━━━━━━━┻━━┻━━┻━━┻━━┻━━━━━━━━┻━━━━━━━━┻━━┻━━┛  ┣━━┛  U07   ┏━━┻━━━━━━━━━━━━━━┻━━┻━━┻━━┻━━━━━━━━━━━┛\r\n  5                                                                                ┃           ┃\r\n                                                                                   ┗━━┓     ┏━━┛\r\n  6                                                                                   ┃     ┃\r\n                                                                                      ┗━━━━━┛\r\n  7",
} as const;

export type MapFloor = keyof typeof asciiMapFloors;

export const asciiMapFloorLabels: Record<MapFloor, string> = {
    eg: 'Ground floor (EG)',
    og: 'Upper floor (OG)',
};

/** Single-column marker drawn over the player's own tile. */
export const playerMarker = '●';

/** Authored tile z level to the floor diagram that shows it. */
export function floorForLevel(z: number | undefined): MapFloor | undefined {
    if (z === 0) return 'eg';
    if (z === 1) return 'og';
    return undefined;
}

export interface PlayerMarkerSplit {
    before: string;
    after: string;
}

const maxGridCoordinate = 999;

/**
 * Finds the drawing cell for grid coordinate x/y and splits the diagram around its first character,
 * so the caller can render the marker there. The header row ("00 01 02 …") defines column zero and
 * each x field is three characters wide; interior rows are labelled with their y number.
 * Returns undefined when the coordinate is not part of the diagram.
 */
export function splitAtPlayer(content: string, x: number, y: number): PlayerMarkerSplit | undefined {
    if (!Number.isInteger(x) || !Number.isInteger(y) || x < 0 || y < 0 ||
        x > maxGridCoordinate || y > maxGridCoordinate) return undefined;
    const parts = content.split(/(\r?\n)/);
    const lines = parts.filter((_, index) => index % 2 === 0);
    const header = lines.find((line) => /^ *00(?: \d\d)+ *$/.test(line));
    if (header === undefined) return undefined;
    const origin = header.indexOf('00');
    const columns = header.trim().split(/ +/).length;
    if (x >= columns) return undefined;

    const rowIndex = lines.findIndex((line) => {
        const label = /^( *)(\d+)(?= |$)/.exec(line);
        return label !== null && label[1].length + label[2].length <= origin - 1 && Number(label[2]) === y;
    });
    if (rowIndex < 0) return undefined;

    const cells = Array.from(lines[rowIndex]);
    const column = origin + x * 3;
    while (cells.length <= column) cells.push(' ');
    const partIndex = rowIndex * 2;
    return {
        before: parts.slice(0, partIndex).join('') + cells.slice(0, column).join(''),
        after: cells.slice(column + 1).join('') + parts.slice(partIndex + 1).join(''),
    };
}

export type MapCommand =
    | { action: 'show'; floor?: MapFloor }
    | { action: 'hide' };

export function parseMapCommand(command: string): MapCommand | undefined {
    const normalized = command.trim().toLowerCase().replace(/\s+/g, ' ');
    if (['hide map', 'close map'].includes(normalized)) return { action: 'hide' };

    const match = /^(?:map|show map|open map|display map|show me the map)(?: (eg|og|ground floor|upper floor))?$/.exec(normalized);
    if (!match) return undefined;

    const floor = match[1];
    if (floor === 'eg' || floor === 'ground floor') return { action: 'show', floor: 'eg' };
    if (floor === 'og' || floor === 'upper floor') return { action: 'show', floor: 'og' };
    return { action: 'show' };
}
