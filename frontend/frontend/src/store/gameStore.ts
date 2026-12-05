import { create } from 'zustand'
import type { CardColor, GameState } from '../types/game'
import { changeWildColor, createInitialGame, drawMockCard, nextMockTurn, playMockCard } from '../services/mockGameService'

interface GameStore {
  game: GameState
  playCard: (id: string) => void
  drawCard: () => void
  callUno: () => void
  chooseColor: (color: Exclude<CardColor, 'wild'>) => void
  reset: () => void
}
export const useGameStore = create<GameStore>((set, get) => ({
  game: createInitialGame(),
  playCard: (id) => {
    const current = get().game
    const updated = playMockCard(current, id)
    set({ game: updated })
    if (updated.currentPlayer === 1 && !updated.finished && updated !== current) {
      window.setTimeout(() => set(s => ({ game: nextMockTurn(s.game) })), 1300)
    }
  },
  drawCard: () => {
    const current = get().game
    const updated = drawMockCard(current)
    set({ game: updated })
    if (updated.currentPlayer === 1 && updated !== current) {
      window.setTimeout(() => set(s => ({ game: nextMockTurn(s.game) })), 1300)
    }
  },
  callUno: () => set(s => ({ game: { ...s.game, message: 'UNO! Bạn đã gọi UNO.' } })),
  chooseColor: (color) => set(s => ({ game: changeWildColor(s.game, color) })),
  reset: () => set({ game: createInitialGame() }),
}))