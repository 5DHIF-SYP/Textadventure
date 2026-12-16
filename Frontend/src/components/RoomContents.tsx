import type { GameView, VisibleEntity } from '../api/types';
import { uiText } from './uiText';

interface Props {
    view: GameView;
}

function EntityList({ title, emptyText, entities }: {
    title: string;
    emptyText: string;
    entities: VisibleEntity[];
}) {
    return (
        <section className="ta-room-section">
            <h3>{title}</h3>
            {entities.length === 0 ? <p>{emptyText}</p> : (
                <ul>{entities.map((entity) => <li key={entity.name}>
                    <strong>{entity.name}</strong>
                    {entity.description && <span> — {entity.description}</span>}
                    {entity.ascii && <pre className="ta-object-art">{entity.ascii}</pre>}
                </li>)}</ul>
            )}
        </section>
    );
}

export function RoomContents({ view }: Props) {
    return view.objects
        ? <EntityList title={uiText.room.visible} emptyText={uiText.room.noObjects} entities={view.objects} />
        : null;
}
