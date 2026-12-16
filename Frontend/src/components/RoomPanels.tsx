import type { GameView, VisibleEntity } from '../api/types';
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

export function RoomPanels({ view }: { view: GameView }) {
    return (
        <aside className="ta-room-panels">
            <Roster title={uiText.panels.players} members={view.players} empty={uiText.playerList.empty} />
            <Roster title={uiText.room.npcs} members={view.npcs} empty={uiText.room.noNpcs} />
            <section aria-label={uiText.room.interactions}>
                <h2>{uiText.room.interactions}</h2>
                <div className="ta-panel-body" tabIndex={0}>
                    {view.interactions?.length ? (
                        <ol>{view.interactions.map((action) => <li key={action}>{action}</li>)}</ol>
                    ) : <p>{view.interactions ? uiText.panels.noActions : uiText.panels.unavailable}</p>}
                </div>
            </section>
        </aside>
    );
}
