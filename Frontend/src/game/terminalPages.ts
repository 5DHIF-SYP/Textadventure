import type { HistoryEntry } from './useGame';

export interface TerminalPage {
    id: number;
    entries: HistoryEntry[];
}

function canAppendToPage(page: TerminalPage, entry: HistoryEntry): boolean {
    if (entry.kind === 'command' || entry.kind === 'welcome') return false;

    const firstEntry = page.entries[0];
    const alreadyHasView = page.entries.some((pageEntry) => pageEntry.kind === 'view');

    if (entry.kind === 'event') {
        return entry.eventType === 'message' && (alreadyHasView || firstEntry.kind === 'command');
    }

    if (entry.kind === 'view') {
        return (firstEntry.kind === 'command' || firstEntry.kind === 'event' ||
            firstEntry.kind === 'welcome') && !alreadyHasView;
    }

    return firstEntry.kind === 'command' || (firstEntry.kind === 'welcome' && entry.kind === 'message' && !alreadyHasView);
}

/** Group one command and its outputs together, while keeping events and standalone notices paged. */
export function buildTerminalPages(entries: HistoryEntry[]): TerminalPage[] {
    const pages: TerminalPage[] = [];

    for (const entry of entries) {
        const currentPage = pages.at(-1);
        if (currentPage && canAppendToPage(currentPage, entry)) {
            currentPage.entries.push(entry);
        } else {
            pages.push({ id: entry.id, entries: [entry] });
        }
    }

    return pages;
}
