import { useEffect, useState } from 'react';
import type { DebugLocation } from '../api/types';
import type { DiagnosticIssue, GamePhase } from '../game/useGame';
import { uiText } from './uiText';

interface Props {
    phase: GamePhase;
    fixtureMode: boolean;
    sessionActive: boolean;
    connected: boolean;
    entryCount: number;
    location?: string;
    issue?: DiagnosticIssue;
    /** Reads GET /api/debug/location; omitted in demo mode. */
    loadLocation?(signal: AbortSignal): Promise<DebugLocation>;
}

function SavedPosition({ loadLocation }: Required<Pick<Props, 'loadLocation'>>) {
    const labels = uiText.debug;
    const [position, setPosition] = useState<DebugLocation>();

    useEffect(() => {
        const controller = new AbortController();
        loadLocation(controller.signal).then(
            (current) => { if (!controller.signal.aborted) setPosition(current); },
            () => { if (!controller.signal.aborted) setPosition(undefined); },
        );
        return () => controller.abort();
    }, [loadLocation]);

    return position && (
        <>
            <span className="ta-debug-position">{labels.room(position.roomName, position.roomKey)}</span>
            <span className="ta-debug-position">{labels.tilePosition(position.tileKey, position.x, position.y, position.z)}</span>
        </>
    );
}

export function DebugWindow({ phase, fixtureMode, sessionActive, connected, entryCount, location, issue, loadLocation }: Props) {
    const labels = uiText.debug;

    return (
        <section className="ta-debug-panel" aria-label={labels.title} tabIndex={0}>
            <h2>{labels.title}</h2>
            <dl>
                <div><dt>{labels.mode}</dt><dd>{fixtureMode ? labels.demo : labels.server}</dd></div>
                <div><dt>{labels.phase}</dt><dd>{labels.phases[phase]}</dd></div>
                <div><dt>{labels.session}</dt><dd>{sessionActive ? labels.active : labels.inactive}</dd></div>
                <div><dt>{labels.realtime}</dt><dd>{fixtureMode ? labels.unavailable : connected ? labels.connected : labels.disconnected}</dd></div>
                <div>
                    <dt>{labels.location}</dt>
                    <dd>
                        {location ?? labels.unavailable}
                        {sessionActive && loadLocation && (
                            <SavedPosition key={`${entryCount}:${location}`} loadLocation={loadLocation} />
                        )}
                    </dd>
                </div>
                <div><dt>{labels.entries}</dt><dd>{entryCount}</dd></div>
                <div>
                    <dt>{labels.issue}</dt>
                    <dd>{issue ? (
                        <>
                            {issue.resolved ? labels.resolvedIssue : labels.activeIssue}
                            {' · '}{labels.operations[issue.operation]} · {labels.reasons[issue.reason]}
                            {issue.httpStatus !== undefined && ` · HTTP ${issue.httpStatus}`}
                        </>
                    ) : labels.noIssue}</dd>
                </div>
                {issue?.code && <div><dt>{labels.errorCode}</dt><dd>{issue.code}</dd></div>}
                {issue?.message && <div><dt>{labels.errorMessage}</dt><dd className="ta-debug-message">{issue.message}</dd></div>}
            </dl>
        </section>
    );
}
