// Alle Backend-Aufrufe laufen über relative Pfade (/api/...).
// Lokal leitet der Vite-Dev-Server sie an das Backend weiter (siehe vite.config.ts),
// im Docker-Setup übernimmt das später nginx.

export interface HelloResponse {
  message: string
}

export async function fetchHello(): Promise<HelloResponse> {
  const res = await fetch('/api/hello')
  if (!res.ok) {
    throw new Error(`HTTP ${res.status}`)
  }
  return res.json() as Promise<HelloResponse>
}
