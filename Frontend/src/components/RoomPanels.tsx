import type { GameView, VisibleEntity } from '../api/types';
import type { HistoryEntry } from '../game/useGame';
import { uiText } from './uiText';
import './RoomPanels.css';

function Roster({ title, members, empty }: {
    title: string;
    members?: VisibleEntity[];
    empty: string;
}) {
    return (
        <section aria-label={title}>
            <h2>{title}{members && <span>{members.length}</span>}</h2>
            <div className="ta-panel-body" tabIndex={0}>
                {members?.length ? (
                    <ul>{members.map(({ name, description, ascii }, index) => (
                        <li key={index}>
                            <strong>{name}</strong>
                            {description && <p>{description}</p>}
                            {ascii && <pre>{ascii}</pre>}
                        </li>
                    ))}</ul>
                ) : <p>{members ? empty : uiText.panels.unavailable}</p>}
            </div>
        </section>
    );
}

export function RoomPanels({ view, activity }: { view?: GameView; activity: HistoryEntry[] }) {
    return (
        <aside className="ta-room-panels">
            <Roster title={uiText.panels.players} members={view?.players} empty={uiText.playerList.empty} />
            <Roster title={uiText.room.npcs} members={view?.npcs} empty={uiText.room.noNpcs} />
            <section aria-label={uiText.panels.activity}>
                <h2>{uiText.panels.activity}</h2>
                <div className="ta-panel-body" aria-live="polite" tabIndex={0}>
                    {activity.length ? (
                        <ol>{activity.toReversed().map((entry) => entry.kind === 'event' &&
                            <li key={entry.id}>{entry.text}</li>)}</ol>
                    ) : <p>{uiText.panels.quiet}</p>}
                </div>
            </section>
        </aside>
    );
}
