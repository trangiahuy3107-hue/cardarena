
export type CardColor = 'red' | 'blue' | 'green' | 'yellow' | 'wild'

export type CardValue =
  | '0' | '1' | '2' | '3' | '4' | '5' | '6' | '7' | '8' | '9'
  | 'skip' | 'reverse' | 'draw2' | 'wild' | 'wild4'

export interface Card {
  id: string
  color: CardColor
  value: CardValue
}

export interface Player {
  id: string
  name: string
  avatar: string
  cards: Card[]
  isYou?: boolean
  ready?: boolean
  connected?: boolean
  active?: boolean
}

export type RoomStatus = 'WAITING' | 'PLAYING' | 'FINISHED'

export interface RoomPlayer {
  playerId: string
  username: string
  ready: boolean
  connected: boolean
  active: boolean
}

export interface Room {
  roomId: string
  roomCode: string
  roomName: string
  hostPlayerId: string
  minPlayers: number
  maxPlayers: number
  status: RoomStatus
  players: RoomPlayer[]
  playerCount: number
  createdAt?: string
}

export interface GameView {
  status: string
  topCard: BackendCard | null
  currentColor: string
  currentPlayerId: string
  clockwise: boolean
  drawPileSize: number
  handCounts: Record<string, number>
  yourHand: BackendCard[]
  playableCardIds: number[]
  canPass: boolean
  winnerId: string | null
  lastEvent: string | null
}

export interface BackendCard {
  id: number
  color: string
  type: string
  number: number | null
}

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
  currentPlayerId?: string
  playableCardIds?: string[]
  canPass?: boolean
  winnerId?: string | null
  isOnline?: boolean
}
