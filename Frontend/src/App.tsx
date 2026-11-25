import { useEffect, useState } from 'react'
import { fetchHello } from './api/client'
import CommandHistory from './game/CommandHistory'

type Status = 'loading' | 'ok' | 'error'

function App() {
  const [status, setStatus] = useState<Status>('loading')
  const [message, setMessage] = useState('')

  useEffect(() => {
    fetchHello()
      .then((res) => {
        setMessage(res.message)
        setStatus('ok')
      })
      .catch((err: unknown) => {
        setMessage(err instanceof Error ? err.message : String(err))
        setStatus('error')
      })
  }, [])

  return (
    <main className="terminal">
      <pre className="banner">{`+------------------------------------+
|           TEXTADVENTURE            |
+------------------------------------+`}</pre>

      {status === 'loading' && <p>&gt; Connecting to backend...</p>}
      {status === 'ok' && <p>&gt; Backend says: {message}</p>}
      {status === 'error' && (
        <p className="error">&gt; Backend not reachable: {message}</p>
      )}
      <CommandHistory />
    </main>
  )
}

export default App
