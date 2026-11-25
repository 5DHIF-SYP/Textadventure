import { useState } from 'react'
import type { FormEvent } from 'react'
import HistoryReply from './HistoryReply.tsx'
import { commandHistoryEntry } from './history.ts'
import type { HistoryEntry } from './history.ts'

interface CommandTurn {
  command: string
  reply: HistoryEntry
}

export default function CommandHistory() {
  const [input, setInput] = useState('')
  const [pending, setPending] = useState(false)
  const [turns, setTurns] = useState<CommandTurn[]>([])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const command = input.trim()
    if (!command || pending) return

    setInput('')
    setPending(true)
    const reply = await commandHistoryEntry(command)
    setTurns((history) => [...history, { command, reply }])
    setPending(false)
  }

  return (
    <section aria-label="Game commands">
      <div role="log" aria-label="Command history">
        {turns.map(({ command, reply }, index) => (
          <div key={index}>
            <p>&gt; {command}</p>
            <HistoryReply entry={reply} />
          </div>
        ))}
      </div>
      <form onSubmit={submit}>
        <label htmlFor="game-command">Command </label>
        <input
          id="game-command"
          value={input}
          maxLength={1000}
          onChange={(event) => setInput(event.target.value)}
        />
        {' '}
        <button type="submit" disabled={pending || !input.trim()}>Send</button>
      </form>
    </section>
  )
}
