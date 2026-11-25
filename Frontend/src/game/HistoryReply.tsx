import type { HistoryEntry } from './history.ts'

export default function HistoryReply({ entry }: { entry: HistoryEntry }) {
  return (
    <>
      {entry.message && (
        <p className={entry.rejected ? 'command-reply error' : 'command-reply'}>
          {entry.message}
        </p>
      )}
      {entry.inventory && <pre className="inventory-frame">{entry.inventory}</pre>}
    </>
  )
}
