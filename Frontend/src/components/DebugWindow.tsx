import { useId, useState } from 'react';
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
}

export function DebugWindow({ phase, fixtureMode, sessionActive, connected, entryCount, location, issue }: Props) {
    const [open, setOpen] = useState(false);
    const panelId = useId();
    const labels = uiText.debug;

    return (
        <div className="ta-debug">
            <button type="button" aria-expanded={open} aria-controls={open ? panelId : undefined}
                onClick={() => setOpen((previous) => !previous)}>
                {open ? labels.close : labels.open}
            </button>
            {open && (
                <section id={panelId} className="ta-debug-panel" aria-label={labels.title} tabIndex={0}>
                    <dl>
                        <div><dt>{labels.mode}</dt><dd>{fixtureMode ? labels.demo : labels.server}</dd></div>
                        <div><dt>{labels.phase}</dt><dd>{labels.phases[phase]}</dd></div>
                        <div><dt>{labels.session}</dt><dd>{sessionActive ? labels.active : labels.inactive}</dd></div>
                        <div><dt>{labels.realtime}</dt><dd>{fixtureMode ? labels.unavailable : connected ? labels.connected : labels.disconnected}</dd></div>
                        <div><dt>{labels.location}</dt><dd>{location ?? labels.unavailable}</dd></div>
                        <div><dt>{labels.entries}</dt><dd>{entryCount}</dd></div>
                        <div>
                            <dt>{labels.lastIssue}</dt>
                            <dd>{issue ? (
                                <>
                                    {labels.operations[issue.operation]} · {labels.reasons[issue.reason]}
                                    {issue.httpStatus !== undefined && ` · HTTP ${issue.httpStatus}`}
                                    <br />
                                    <time dateTime={issue.time}>{issue.time}</time>
                                </>
                            ) : labels.noIssue}</dd>
                        </div>
                    </dl>
                </section>
            )}
        </div>
    );
}
