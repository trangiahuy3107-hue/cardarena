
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
  connected: boolean
  error: string
  pendingUno: boolean
  pendingColor: Exclude<CardColor, 'wild'> | null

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
  ) return value
  return 'wild'
}

function convertCard(card: BackendCard): Card {
  const color = normalizeColor(card.color)
  const type = card.type.toUpperCase()

  let value: Card['value']

  switch (type) {
    case 'SKIP': value = 'skip'; break
    case 'REVERSE': value = 'reverse'; break
    case 'DRAW_TWO': value = 'draw2'; break
    case 'WILD': value = 'wild'; break
    case 'WILD_DRAW_FOUR': value = 'wild4'; break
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
        { length: handCounts[player.playerId] ?? 0 },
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
  const state = useGameStore.getState()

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
    useGameStore.setState({ connected: true })
    return
  }

  if (message.type === 'ROOM_STATE' && state.room) {
    const players = (message.players || state.room.players) as RoomPlayer[]

    useGameStore.setState({
      room: {
        ...state.room,
        roomCode: message.roomCode || state.room.roomCode,
        roomName: message.roomName || state.room.roomName,
        status: message.status || state.room.status,
        playerCount: message.playerCount ?? players.length,
        maxPlayers: message.maxPlayers ?? state.room.maxPlayers,
        players,
      },
    })
    return
  }

  if (message.type === 'GAME_STARTED') {
    useGameStore.setState({
      game: {
        ...emptyGame,
        roomCode: state.room?.roomCode || '',
        message: 'Ván UNO đã bắt đầu!',
      },
    })
    return
  }

  if (message.type === 'GAME_STATE') {
    const data = message.data
    if (!data) return

    const room = useGameStore.getState().room
    const playerId = useGameStore.getState().playerId
    if (!room || !playerId) return

    const topCard = data.topCard
      ? convertCard(data.topCard)
      : null

    const yourHand = (data.yourHand || []).map(convertCard)
    const handCounts = data.handCounts || {}

    const players = makePlayers(
      room.players,
      handCounts,
      playerId
    )

    const currentIndex = players.findIndex(
      player => player.id === data.currentPlayerId
    )

    const game: GameState = {
      roomCode: room.roomCode,
      players,
      discard: topCard ? [topCard] : [],
      drawCount: data.drawPileSize ?? 0,
      currentPlayer: currentIndex,
      direction: data.clockwise === false ? -1 : 1,
      currentColor: normalizeColor(data.currentColor) === 'wild'
        ? 'red'
        : normalizeColor(data.currentColor),
      message: data.lastEvent || 'Đang diễn ra lượt chơi.',
      finished: data.status === 'FINISHED' || !!data.winnerId,
      currentPlayerId: data.currentPlayerId,
      playableCardIds: (data.playableCardIds || []).map(String),
      canPass: !!data.canPass,
      winnerId: data.winnerId,
      isOnline: true,
    }

    game.players = players.map(player =>
      player.id === playerId
        ? { ...player, cards: yourHand }
        : player
    )

    useGameStore.setState({ game })
    return
  }

  if (message.type === 'GAME_FINISHED') {
    useGameStore.setState(state => ({
      game: {
        ...state.game,
        finished: true,
        message: message.message || 'Ván chơi đã kết thúc!',
      },
    }))
  }
}

async function connectToRoom(room: Room, playerId: string) {
  if (socket) socket.disconnect()

  socket = new GameSocket(handleServerMessage)
  await socket.connect(room.roomCode, playerId)

  useGameStore.setState({
    room,
    playerId,
    connected: true,
    error: '',
    game: {
      ...emptyGame,
      roomCode: room.roomCode,
    },
  })
}

export const useGameStore = create<GameStore>((set, get) => ({
  game: emptyGame,
  room: null,
  playerId: null,
  username: '',
  connected: false,
  error: '',
  pendingUno: false,
  pendingColor: null,

  createRoom: async (roomName, username) => {
    try {
      set({ error: '' })
      const room = await roomService.create(roomName, username)
      const host = room.players.find(
        player => player.playerId === room.hostPlayerId
      ) || room.players[0]

      if (!host) throw new Error('Không tìm thấy người tạo phòng.')

      await connectToRoom(room, host.playerId)
      set({ username })
    } catch (error) {
      set({ error: error instanceof Error ? error.message : 'Không tạo được phòng.' })
      throw error
    }
  },

  joinRoom: async (roomCode, username) => {
    try {
      set({ error: '' })
      const player = await roomService.join(roomCode, username)
      const room = await roomService.get(roomCode)
      await connectToRoom(room, player.playerId)
      set({ username })
    } catch (error) {
      set({ error: error instanceof Error ? error.message : 'Không tham gia được phòng.' })
      throw error
    }
  },

  quickJoin: async username => {
    const rooms = await roomService.listWaitingRooms()
    const room = rooms.find(item =>
      item.playerCount < item.maxPlayers
    )

    if (!room) {
      throw new Error('Hiện chưa có phòng trống. Hãy tạo phòng mới!')
    }

    await get().joinRoom(room.roomCode, username)
  },

  refreshRooms: () => roomService.listWaitingRooms(),

  setReady: ready => {
    socket?.setReady(ready)
  },

  startGame: () => {
    socket?.startGame()
  },

  playCard: cardId => {
    const state = get()
    if (!socket) return

    const color = state.pendingColor
    socket.playCard(
      Number(cardId),
      color ? color.toUpperCase() : undefined,
      state.pendingUno
    )

    set({ pendingUno: false, pendingColor: null })
  },

  drawCard: () => socket?.drawCard(),

  passTurn: () => socket?.passTurn(),

  callUno: () => {
    set({ pendingUno: true })
  },

  chooseColor: color => {
    set({ pendingColor: color })
  },

  leaveRoom: () => {
    socket?.leave()
    socket = null
    set({
      game: emptyGame,
      room: null,
      playerId: null,
      connected: false,
      pendingUno: false,
      pendingColor: null,
    })
  },

  clearError: () => set({ error: '' }),
}))
