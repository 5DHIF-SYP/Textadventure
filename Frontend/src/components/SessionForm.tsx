import { useState } from 'react';
import type { FormEvent } from 'react';
import type { SchoolCredentials } from '../api/session';
import { uiText } from './uiText';

export type StartSession = (name: string, school?: SchoolCredentials) => Promise<boolean | 'name-required'>;

export function SessionForm({ schoolSignIn, busy, error, start }: {
    schoolSignIn: boolean;
    busy: boolean;
    error?: string;
    start: StartSession;
}) {
    const [school, setSchool] = useState(false);
    const [chooseName, setChooseName] = useState(false);
    const [playerName, setPlayerName] = useState('');
    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');
    const [dismissError, setDismissError] = useState(false);
    const text = uiText.signIn;
    const needsName = !school || chooseName;
    const disabled = busy || (needsName && !playerName.trim()) || (school && (!username.trim() || !password));

    function selectSchool(value: boolean) {
        setSchool(value);
        setChooseName(false);
        setPassword('');
        setDismissError(true);
    }

    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (disabled) return;
        setDismissError(false);
        const result = school
            ? await start(chooseName ? playerName : '', { username, password })
            : await start(playerName);
        if (result === 'name-required') setChooseName(true);
    }

    const message = error && !dismissError
        ? Object.entries(text.errors).find(([code]) => code === error)?.[1] ?? (school ? text.genericError : uiText.login.failed)
        : undefined;
    const submitLabel = school
        ? (chooseName ? text.finish : text.submit)
        : (schoolSignIn ? text.guest : uiText.startGame);

    return (
        <form className="ta-form ta-session-form" onSubmit={(event) => void submit(event)}>
            {schoolSignIn && (
                <div className="ta-session-modes">
                    <button type="button" disabled={busy} aria-pressed={!school} onClick={() => selectSchool(false)}>{text.guestMode}</button>
                    <button type="button" disabled={busy} aria-pressed={school} onClick={() => selectSchool(true)}>{text.schoolMode}</button>
                </div>
            )}
            {school && (
                <>
                    <label htmlFor="ta-school-username">{text.username}</label>
                    <input id="ta-school-username" name="username" value={username}
                        onChange={(event) => setUsername(event.target.value)} maxLength={64} autoComplete="username" spellCheck={false} />
                    <label htmlFor="ta-school-password">{text.password}</label>
                    <input id="ta-school-password" type="password" name="password" value={password}
                        onChange={(event) => setPassword(event.target.value)} maxLength={1024} autoComplete="current-password" />
                </>
            )}
            {school && chooseName && <p>{text.chooseName}</p>}
            {needsName && (
                <>
                    <label htmlFor="ta-player-name">{uiText.playerName}</label>
                    <input id="ta-player-name" value={playerName} onChange={(event) => setPlayerName(event.target.value)}
                        maxLength={64} autoComplete="nickname" autoFocus />
                </>
            )}
            {!school && schoolSignIn && <p>{text.guestNote}</p>}
            <button disabled={disabled} type="submit">
                {busy ? uiText.login.submitting : submitLabel}
            </button>
            {message && <p className="ta-command-error" role="alert">{message}</p>}
        </form>
    );
}
