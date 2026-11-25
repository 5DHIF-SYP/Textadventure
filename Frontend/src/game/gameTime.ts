import { uiText } from '../content/en.ts'

export interface GameTime {
  date: string
  time: string
}

export function formatGameTime(gameTime: GameTime): string {
  return uiText.gameTimeReply(gameTime.date, gameTime.time)
}
