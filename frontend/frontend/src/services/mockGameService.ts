import type { Card, CardColor, CardValue, GameState, Player } from '../types/game'

const colors: Exclude<CardColor, 'wild'>[] = ['red', 'blue', 'green', 'yellow']
const values: CardValue[] = ['0','1','2','3','4','5','6','7','8','9','skip','reverse','draw2']
let id = 0
const card = (color: CardColor, value: CardValue): Card => ({ id: `card-${++id}`, color, value })
const randomCard = (): Card => {
  const color = colors[Math.floor(Math.random() * colors.length)]
  const value = values[Math.floor(Math.random() * values.length)]
  return card(color, value)
}
const hand = (count: number) => Array.from({ length: count }, randomCard)

export function createInitialGame(): GameState {
  const players: Player[] = [
    { id: 'you', name: 'Bạn', avatar: '🧑‍🚀', cards: hand(7), isYou: true },
    { id: 'p2', name: 'Minh Anh', avatar: '🦊', cards: hand(7) },
    { id: 'p3', name: 'Hoàng', avatar: '🐼', cards: hand(7) },
    { id: 'p4', name: 'Linh', avatar: '🐸', cards: hand(7) },
  ]
  const first = randomCard()
  return { roomCode: 'AR7K2', players, discard: [first], drawCount: 64, currentPlayer: 0, direction: 1, currentColor: first.color as Exclude<CardColor,'wild'>, message: 'Đến lượt của bạn — hãy chọn một lá bài', finished: false }
}

export function isPlayable(cardToPlay: Card, top: Card, currentColor: CardColor): boolean {
  return cardToPlay.color === 'wild' || cardToPlay.color === currentColor || cardToPlay.value === top.value
}
export function playMockCard(state: GameState, cardId: string): GameState {
  if (state.finished || state.currentPlayer !== 0) return state
  const player = state.players[0]
  const selected = player.cards.find(c => c.id === cardId)
  const top = state.discard[state.discard.length - 1]
  if (!selected || !isPlayable(selected, top, state.currentColor)) return { ...state, message: 'Lá bài này chưa thể đánh. Hãy chọn lá cùng màu, cùng số hoặc lá Wild.' }
  const players = state.players.map((p, i) => i === 0 ? { ...p, cards: p.cards.filter(c => c.id !== cardId) } : p)
  const discard = [...state.discard, selected]
  const finished = players[0].cards.length === 0
  const next = { ...state, players, discard, currentColor: selected.color === 'wild' ? state.currentColor : selected.color, currentPlayer: 1, finished, message: finished ? 'Bạn đã chiến thắng!' : 'Bạn đã đánh bài. Đối thủ đang suy nghĩ...' }
  return next
}
export function drawMockCard(state: GameState): GameState {
  if (state.finished || state.currentPlayer !== 0) return state
  const players = state.players.map((p, i) => i === 0 ? { ...p, cards: [...p.cards, randomCard()] } : p)
  return { ...state, players, drawCount: Math.max(0, state.drawCount - 1), currentPlayer: 1, message: 'Bạn đã rút một lá bài. Đến lượt đối thủ.' }
}
export function nextMockTurn(state: GameState): GameState {
  if (state.finished) return state
  const players = state.players.map((p, i) => i === 1 ? { ...p, cards: p.cards.length > 1 ? p.cards.slice(0, -1) : p.cards } : p)
  const top = state.discard[state.discard.length - 1]
  const color = top.color === 'wild' ? state.currentColor : top.color
  return { ...state, players, currentPlayer: 0, currentColor: color, message: 'Đến lượt của bạn — hãy chọn một lá bài' }
}
export function changeWildColor(state: GameState, color: Exclude<CardColor,'wild'>): GameState {
  return { ...state, currentColor: color }
}