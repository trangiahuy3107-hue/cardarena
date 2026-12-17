const API_BASE = (
  (import.meta as any).env?.VITE_API_BASE_URL || ''
).replace(/\/$/, '')

const SOCKET_URL = API_BASE
  ? API_BASE.replace(/^http/, 'ws') + '/ws/game'
  : `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws/game`

export type ServerMessage = {
  type: string
  [key: string]: any
}

type MessageHandler = (message: ServerMessage) => void

export class GameSocket {
  private socket: WebSocket | null = null
  private handler: MessageHandler
  private closedManually = false

  constructor(handler: MessageHandler) {
    this.handler = handler
  }

  connect(roomCode: string, playerId: string): Promise<void> {
    return new Promise((resolve, reject) => {
      this.closedManually = false
      this.socket = new WebSocket(SOCKET_URL)

      const socket = this.socket

      socket.onopen = () => {
        this.send('JOIN_ROOM', { roomCode, playerId })
        resolve()
      }

      socket.onmessage = event => {
        try {
          const message = JSON.parse(event.data) as ServerMessage
          this.handler(message)
        } catch {
          console.error('Không đọc được dữ liệu WebSocket:', event.data)
        }
      }

      socket.onerror = () => {
        reject(new Error('Không thể kết nối máy chủ trò chơi.'))
      }

      socket.onclose = () => {
        if (!this.closedManually) {
          this.handler({ type: 'CONNECTION_CLOSED' })
        }
      }
    })
  }

  send(type: string, data: Record<string, unknown> = {}) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) {
      throw new Error('Chưa kết nối máy chủ trò chơi.')
    }

    this.socket.send(JSON.stringify({ type, ...data }))
  }

  startGame() {
    this.send('START_GAME')
  }

  setReady(ready: boolean) {
    this.send('PLAYER_READY', { ready })
  }

  playCard(cardId: number, color?: string, calledUno = false) {
    this.send('PLAY_CARD', {
      cardId,
      ...(color ? { color: color.toUpperCase() } : {}),
      calledUno,
    })
  }

  drawCard() {
    this.send('DRAW_CARD')
  }

  passTurn() {
    this.send('PASS_TURN')
  }

  getGameState() {
    this.send('GET_GAME_STATE')
  }

  // Yêu cầu Backend reset ván hiện tại để chơi lại trong cùng phòng.
  resetGame() {
    this.send('RESET_GAME')
  }

  chat(content: string) {
    this.send('CHAT', { content })
  }

  leave() {
    if (this.socket?.readyState === WebSocket.OPEN) {
      this.send('LEAVE_ROOM')
    }

    this.closedManually = true
    this.socket?.close()
    this.socket = null
  }

  disconnect() {
    this.closedManually = true
    this.socket?.close()
    this.socket = null
  }

  isConnected() {
    return this.socket?.readyState === WebSocket.OPEN
  }
}
