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
    return (
        <>
            {view.objects && <EntityList title={uiText.room.visible} emptyText={uiText.room.noObjects} entities={view.objects} />}
            {view.npcs && <EntityList title={uiText.room.npcs} emptyText={uiText.room.noNpcs} entities={view.npcs} />}
            {(view.players?.length ?? 0) > 0 && (
                <section className="ta-room-section">
                    <h3>{uiText.room.players}</h3>
                    <ul>{view.players?.map((player) => <li key={player.name}>
                        <strong>{player.name}</strong>{player.description && <span> — {player.description}</span>}
                    </li>)}</ul>
                </section>
            )}
            {(view.interactions?.length ?? 0) > 0 && (
                <section className="ta-room-section">
                    <h3>{uiText.room.interactions}</h3>
                    <ul>{view.interactions?.map((interaction) => <li key={interaction}>{interaction}</li>)}</ul>
                </section>
            )}
        </>
    );
}
