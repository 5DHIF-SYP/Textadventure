import { uiText } from '../content/en.ts'

export interface GameTime {
  date: string
  time: string
}

const minutesPerGameDay = 24 * 60
// Match world.yaml and the backend default (GAME_CLOCK_REAL_DAY_DURATION=PT20M).
export const realMsPerGameMinute = 20 * 60 * 1000 / minutesPerGameDay

export function advanceGameClock(clock: { day: number; time: string }, elapsedMs: number) {
  const [hour, minute] = clock.time.split(':').map(Number)
  const total = hour * 60 + minute + Math.floor(Math.max(0, elapsedMs) / realMsPerGameMinute)
  const minuteOfDay = total % minutesPerGameDay

  return {
    day: clock.day + Math.floor(total / minutesPerGameDay),
    time: [Math.floor(minuteOfDay / 60), minuteOfDay % 60]
      .map((part) => String(part).padStart(2, '0')).join(':'),
  }
}

export function formatGameTime(gameTime: GameTime): string {
  return uiText.gameTimeReply(gameTime.date, gameTime.time)
}
