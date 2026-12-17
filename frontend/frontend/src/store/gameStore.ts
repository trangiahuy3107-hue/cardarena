
import { create } from 'zustand'
import type {
  BackendCard,
  Card,
  CardColor,
  GameState,
  Room,
  RoomPlayer,
} from '../types/game'
import { roomService } from '../services/roomService'
import { GameSocket, type ServerMessage } from '../services/gameSocket'

interface GameStore {
  game: GameState
  room: Room | null
  playerId: string | null
  username: string
  winnerUsername: string | null
  connected: boolean
  error: string
  pendingUno: boolean
  pendingColor: Exclude<CardColor, 'wild'> | null
  turnDeadline: number | null

  createRoom: (roomName: string, username: string) => Promise<void>
  joinRoom: (roomCode: string, username: string) => Promise<void>
  quickJoin: (username: string) => Promise<void>
  refreshRooms: () => Promise<Room[]>
  setReady: (ready: boolean) => void
  startGame: () => void
  playCard: (cardId: string) => void
  drawCard: () => void
  passTurn: () => void
  callUno: () => void
  chooseColor: (color: Exclude<CardColor, 'wild'>) => void
  leaveRoom: () => void
  clearError: () => void
}

let socket: GameSocket | null = null

const emptyGame: GameState = {
  roomCode: '',
  players: [],
  discard: [],
  drawCount: 0,
  currentPlayer: -1,
  direction: 1,
  currentColor: 'red',
  message: 'Đang chờ bắt đầu ván chơi...',
  finished: false,
  isOnline: true,
}

function normalizeColor(color: string): CardColor {
  const value = color.toLowerCase()

  if (
    value === 'red' ||
    value === 'blue' ||
    value === 'green' ||
    value === 'yellow'
  ) {
    return value
  }

  return 'wild'
}

function convertCard(card: BackendCard): Card {
  const color = normalizeColor(card.color)
  const type = card.type.toUpperCase()

  let value: Card['value']

  switch (type) {
    case 'SKIP':
      value = 'skip'
      break

    case 'REVERSE':
      value = 'reverse'
      break

    case 'DRAW_TWO':
      value = 'draw2'
      break

    case 'WILD':
      value = 'wild'
      break

    case 'WILD_DRAW_FOUR':
      value = 'wild4'
      break

    default:
      value = String(card.number ?? 0) as Card['value']
  }

  return {
    id: String(card.id),
    color,
    value,
  }
}

function makePlayers(
  players: RoomPlayer[],
  handCounts: Record<string, number>,
  playerId: string
) {
  return players
    .filter(player => player.active !== false)
    .map(player => ({
      id: player.playerId,
      name: player.username,
      avatar: '🎮',
      cards: Array.from(
        {
          length: handCounts[player.playerId] ?? 0,
        },
        (_, index) => ({
          id: `hidden-${player.playerId}-${index}`,
          color: 'wild' as const,
          value: 'wild' as const,
        })
      ),
      isYou: player.playerId === playerId,
      ready: player.ready,
      connected: player.connected,
      active: player.active,
    }))
}

function handleServerMessage(message: ServerMessage) {
  if (message.type === 'ERROR') {
    useGameStore.setState({
      error: message.message || message.error || 'Máy chủ báo lỗi.',
    })
    return
  }

  if (message.type === 'CONNECTION_CLOSED') {
    useGameStore.setState({
      connected: false,
      error: 'Mất kết nối máy chủ. Hãy tải lại hoặc kết nối lại.',
    })
    return
  }

  if (message.type === 'JOINED_ROOM') {
    useGameStore.setState({
      connected: true,
      error: '',
    })
    return
  }

  if (message.type === 'TURN_TIMER') {
    useGameStore.setState({
      turnDeadline:
        typeof message.remainingMs === 'number'
          ? Date.now() + message.remainingMs
          : null,
    })
    return
  }

  if (message.type === 'PLAYER_TIMEOUT') {
    useGameStore.setState({
      game: {
        ...useGameStore.getState().game,
        message: message.message || 'Một người chơi đã hết thời gian!',
      },
    })
    return
  }

  if (message.type === 'ROOM_STATE') {
    const currentRoom = useGameStore.getState().room

    if (!currentRoom) return

    const players = (message.players || currentRoom.players) as RoomPlayer[]

    useGameStore.setState({
      room: {
        ...currentRoom,
        roomCode: message.roomCode || currentRoom.roomCode,
        roomName: message.roomName || currentRoom.roomName,
        status: message.status || currentRoom.status,
        playerCount: message.playerCount ?? players.length,
        maxPlayers: message.maxPlayers ?? currentRoom.maxPlayers,
        players,
      },
    })

    return
  }

  if (message.type === 'GAME_STARTED') {
    const currentRoom = useGameStore.getState().room

    useGameStore.setState({
      game: {
        ...emptyGame,
        roomCode: currentRoom?.roomCode || '',
        message: 'Ván UNO đã bắt đầu!',
      },
      winnerUsername: null,
      turnDeadline: null,
    })

    return
  }

  if (message.type === 'GAME_STATE') {
    const data = message.data

    if (!data) return

    const currentState = useGameStore.getState()
    const currentRoom = currentState.room
    const currentPlayerId = currentState.playerId

    if (!currentRoom || !currentPlayerId) return

    const topCard = data.topCard
      ? convertCard(data.topCard)
      : null

    const yourHand = (data.yourHand || []).map(convertCard)
    const handCounts = data.handCounts || {}

    const players = makePlayers(
      currentRoom.players,
      handCounts,
      currentPlayerId
    )

    const currentIndex = players.findIndex(
      player => player.id === data.currentPlayerId
    )

    const normalizedCurrentColor = normalizeColor(data.currentColor)

    const currentColor: Exclude<CardColor, 'wild'> =
      normalizedCurrentColor === 'wild'
        ? 'red'
        : normalizedCurrentColor

    const game: GameState = {
      roomCode: currentRoom.roomCode,
      players,
      discard: topCard ? [topCard] : [],
      drawCount: data.drawPileSize ?? 0,
      currentPlayer: currentIndex,
      direction: data.clockwise === false ? -1 : 1,
      currentColor,
      message: data.lastEvent || 'Đang diễn ra lượt chơi.',
      finished: data.status === 'FINISHED' || !!data.winnerId,
      currentPlayerId: data.currentPlayerId,
      playableCardIds: (data.playableCardIds || []).map(String),
      canPass: !!data.canPass,
      winnerId: data.winnerId,
      isOnline: true,
    }

    game.players = players.map(player =>
      player.id === currentPlayerId
        ? {
            ...player,
            cards: yourHand,
          }
        : player
    )

    useGameStore.setState({
      game,
      ...(game.finished ? { turnDeadline: null } : {}),
    })

    return
  }

  if (message.type === 'GAME_FINISHED') {
    const currentState = useGameStore.getState()

    const winnerId =
      message.winnerId || currentState.game.winnerId || null

    const winnerUsername =
      message.winnerUsername ||
      currentState.room?.players.find(
        player => player.playerId === winnerId
      )?.username ||
      currentState.game.players.find(
        player => player.id === winnerId
      )?.name ||
      null

    useGameStore.setState({
      game: {
        ...currentState.game,
        finished: true,
        winnerId,
        message: winnerUsername
          ? `${winnerUsername} đã chiến thắng!`
          : 'Ván chơi đã kết thúc!',
      },
      winnerUsername,
      turnDeadline: null,
    })
  }
}

/**
 * Kết nối WebSocket với phòng.
 *
 * Lưu room và playerId trước khi mở kết nối để không bỏ lỡ
 * ROOM_STATE hoặc GAME_STATE mà máy chủ gửi ngay sau khi kết nối.
 */
async function connectToRoom(room: Room, playerId: string) {
  if (socket) {
    socket.disconnect()
    socket = null
  }

  const newSocket = new GameSocket(handleServerMessage)

  useGameStore.setState({
    room,
    playerId,
    connected: false,
    error: '',
    pendingUno: false,
    pendingColor: null,
    turnDeadline: null,
    winnerUsername: null,
    game: {
      ...emptyGame,
      roomCode: room.roomCode,
    },
  })

  socket = newSocket

  try {
    await newSocket.connect(room.roomCode, playerId)

    if (socket === newSocket) {
      useGameStore.setState({
        connected: true,
        error: '',
      })
    }
  } catch (error) {
    if (socket === newSocket) {
      socket = null
    }

    useGameStore.setState({
      connected: false,
      error:
        error instanceof Error
          ? error.message
          : 'Không thể kết nối máy chủ.',
    })

    throw error
  }
}

export const useGameStore = create<GameStore>((set, get) => ({
  game: emptyGame,
  room: null,
  playerId: null,
  username: '',
  winnerUsername: null,
  connected: false,
  error: '',
  pendingUno: false,
  pendingColor: null,
  turnDeadline: null,

  // TẠO PHÒNG
  createRoom: async (roomName, username) => {
    try {
      set({ error: '' })

      const room = await roomService.create(roomName, username)

      const host =
        room.players.find(
          player => player.playerId === room.hostPlayerId
        ) || room.players[0]

      if (!host) {
        throw new Error('Không tìm thấy người tạo phòng.')
      }

      set({ username })

      await connectToRoom(room, host.playerId)
    } catch (error) {
      set({
        error:
          error instanceof Error
            ? error.message
            : 'Không tạo được phòng.',
      })

      throw error
    }
  },

  // THAM GIA PHÒNG BẰNG MÃ
  joinRoom: async (roomCode, username) => {
    try {
      set({ error: '' })

      const normalizedCode = roomCode.trim().toUpperCase()

      const player = await roomService.join(
        normalizedCode,
        username
      )

      const room = await roomService.get(normalizedCode)

      set({ username })

      await connectToRoom(room, player.playerId)
    } catch (error) {
      set({
        error:
          error instanceof Error
            ? error.message
            : 'Không tham gia được phòng.',
      })

      throw error
    }
  },

  // THAM GIA NHANH
  quickJoin: async username => {
    try {
      set({ error: '' })

      const rooms = await roomService.listWaitingRooms()

      const room = rooms.find(
        item => item.playerCount < item.maxPlayers
      )

      if (!room) {
        throw new Error(
          'Hiện chưa có phòng trống. Hãy tạo phòng mới!'
        )
      }

      await get().joinRoom(room.roomCode, username)
    } catch (error) {
      set({
        error:
          error instanceof Error
            ? error.message
            : 'Không tìm được phòng.',
      })

      throw error
    }
  },

  // LẤY DANH SÁCH PHÒNG
  refreshRooms: async () => {
    return roomService.listWaitingRooms()
  },

  // SẴN SÀNG / HỦY SẴN SÀNG
  setReady: ready => {
    socket?.setReady(ready)
  },

  // CHỦ PHÒNG BẮT ĐẦU
  startGame: () => {
    socket?.startGame()
  },

  // ĐÁNH BÀI
  playCard: cardId => {
    const state = get()

    if (!socket || !state.connected) return

    const color = state.pendingColor

    socket.playCard(
      Number(cardId),
      color ? color.toUpperCase() : undefined,
      state.pendingUno
    )

    set({
      pendingUno: false,
      pendingColor: null,
    })
  },

  // RÚT BÀI
  drawCard: () => {
    if (!socket) return
    socket.drawCard()
  },

  // BỎ LƯỢT
  passTurn: () => {
    if (!socket) return
    socket.passTurn()
  },

  // GỌI UNO
  callUno: () => {
    set({ pendingUno: true })
  },

  // CHỌN MÀU WILD
  chooseColor: color => {
    set({ pendingColor: color })
  },

  // RỜI PHÒNG
  leaveRoom: () => {
    if (socket) {
      socket.leave()
      socket = null
    }

    set({
      game: emptyGame,
      room: null,
      playerId: null,
      username: '',
      winnerUsername: null,
      connected: false,
      error: '',
      pendingUno: false,
      pendingColor: null,
      turnDeadline: null,
    })
  },

  // XÓA LỖI
  clearError: () => {
    set({ error: '' })
  },
}))
