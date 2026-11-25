export interface GameTime {
  date: string
  time: string
}

export function formatGameTime(gameTime: GameTime): string {
  return `Game time: ${gameTime.date}, ${gameTime.time}`
}
