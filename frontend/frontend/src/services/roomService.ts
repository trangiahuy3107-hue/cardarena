
import type { Room, RoomPlayer } from '../types/game'

const API_BASE = (
  (import.meta as any).env?.VITE_API_BASE_URL || ''
).replace(/\/$/, '')

async function request<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...options.headers,
    },
  })

  const data = await response.json().catch(() => null)

  if (!response.ok) {
    throw new Error(
      data?.error || data?.message || `Lỗi máy chủ: ${response.status}`
    )
  }

  return data as T
}

export const roomService = {
  create(roomName: string, username: string) {
    return request<Room>('/api/rooms', {
      method: 'POST',
      body: JSON.stringify({ roomName, username }),
    })
  },

  list() {
    return request<Room[]>('/api/rooms')
  },

  get(roomCode: string) {
    return request<Room>(
      `/api/rooms/${encodeURIComponent(roomCode.trim().toUpperCase())}`
    )
  },

  join(roomCode: string, username: string) {
    return request<RoomPlayer>(
      `/api/rooms/${encodeURIComponent(roomCode.trim().toUpperCase())}/join`,
      {
        method: 'POST',
        body: JSON.stringify({ username }),
      }
    )
  },

  leave(roomId: string, playerId: string) {
    return request<void>(
      `/api/rooms/${encodeURIComponent(roomId)}/leave`,
      {
        method: 'POST',
        body: JSON.stringify({ playerId }),
      }
    )
  },

  ready(roomId: string, playerId: string, ready: boolean) {
    return request<void>(
      `/api/rooms/${encodeURIComponent(roomId)}/ready`,
      {
        method: 'POST',
        body: JSON.stringify({ playerId, ready }),
      }
    )
  },

  start(roomId: string, playerId: string) {
    return request<void>(
      `/api/rooms/${encodeURIComponent(roomId)}/start`,
      {
        method: 'POST',
        body: JSON.stringify({ playerId }),
      }
    )
  },

  async listWaitingRooms() {
    const rooms = await this.list()

    return rooms.filter(room =>
      room.status === 'WAITING' &&
      room.playerCount < room.maxPlayers
    )
  },
}
