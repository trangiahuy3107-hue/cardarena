export type CardColor = 'red' | 'blue' | 'green' | 'yellow' | 'wild'
export type CardValue = '0'|'1'|'2'|'3'|'4'|'5'|'6'|'7'|'8'|'9'|'skip'|'reverse'|'draw2'|'wild'|'wild4'
export interface Card { id: string; color: CardColor; value: CardValue }
export interface Player { id: string; name: string; avatar: string; cards: Card[]; isYou?: boolean }
export interface GameState {
  roomCode: string
  players: Player[]
  discard: Card[]
  drawCount: number
  currentPlayer: number
  direction: 1 | -1
  currentColor: Exclude<CardColor, 'wild'>
  message: string
  finished: boolean
}