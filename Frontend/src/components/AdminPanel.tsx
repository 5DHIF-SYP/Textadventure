import { useState } from 'react';
import { getPlayerSessionToken } from '../api/session';
import { uiText } from './uiText';

const text = uiText.admin;
const errors: Record<number, string> = {
    401: text.denied,
    403: text.denied,
    409: text.busy,
    422: text.invalid,
    503: text.unavailable,
};

export function AdminPanel({ onReload, onReset }: { onReload(): void; onReset(): void }) {
    const [confirming, setConfirming] = useState(false);
    const [confirmation, setConfirmation] = useState('');
    const [pending, setPending] = useState(false);
    const [message, setMessage] = useState('');

    async function refresh(action: 'reload' | 'reset') {
        if (pending || (action === 'reset' && confirmation !== 'RESET')) return;
        const token = getPlayerSessionToken();
        if (!token) {
            setMessage(text.denied);
            return;
        }

        setPending(true);
        setMessage(text.working);
        try {
            const response = await fetch(`/api/admin/world/${action}`, {
                method: 'POST',
                headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
                body: action === 'reset' ? JSON.stringify({ confirmation }) : undefined,
                cache: 'no-store',
            });
            if (!response.ok) {
                setMessage(errors[response.status] ?? text.error);
            } else if (action === 'reset') {
                onReset();
            } else {
                setMessage(text.reloaded);
                onReload();
            }
        } catch {
            setMessage(text.error);
        } finally {
            setPending(false);
        }
    }

    return (
        <details className="ta-admin">
            <summary>{text.title}</summary>
            <div className="ta-admin-actions">
                <button type="button" disabled={pending} onClick={() => void refresh('reload')}>{text.reload}</button>
                <button type="button" disabled={pending || confirming} onClick={() => setConfirming(true)}>{text.reset}</button>
            </div>
            {confirming && (
                <form onSubmit={(event) => {
                    event.preventDefault();
                    void refresh('reset');
                }}>
                    <label htmlFor="ta-reset-confirmation">{text.confirm}</label>
                    <input id="ta-reset-confirmation" autoComplete="off" disabled={pending} value={confirmation}
                        onChange={(event) => setConfirmation(event.target.value)} />
                    <div className="ta-admin-actions">
                        <button type="submit" disabled={pending || confirmation !== 'RESET'}>{text.confirmReset}</button>
                        <button type="button" disabled={pending} onClick={() => {
                            setConfirming(false);
                            setConfirmation('');
                        }}>{text.cancel}</button>
                    </div>
                </form>
            )}
            {message && <p role="status">{message}</p>}
        </details>
    );
}
