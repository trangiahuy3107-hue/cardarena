import { useEffect, useMemo, useState } from 'react'
import type { CSSProperties } from 'react'
import {
  ArrowLeft,
  Copy,
  Plus,
  Search,
  Users,
  Zap,
  Wifi,
  WifiOff,
  Check,
  RefreshCw,
  LogOut,
  Trophy,
} from 'lucide-react'

import BackgroundMusic from './components/BackgroundMusic'
import UnoCard from './components/UnoCard'
import Opponent from './components/Opponent'
import { useGameStore } from './store/gameStore'
import type { Room, Player } from './types/game'

const colorNames: Record<string, string> = {
  red: 'Đỏ',
  blue: 'Xanh dương',
  green: 'Xanh lá',
  yellow: 'Vàng',
  wild: 'Tự do',
}

type Page = 'home' | 'lobby' | 'game'

export default function App() {
  const {
    game,
    room,
    playerId,
    connected,
    error,
    pendingUno,
    turnDeadline,
    winnerUsername,
    createRoom,
    joinRoom,
    quickJoin,
    refreshRooms,
    setReady,
    startGame,
    playCard,
    drawCard,
    passTurn,
    callUno,
    chooseColor,
    leaveRoom,
    resetGame,
    clearError,
  } = useGameStore()

  const [page, setPage] = useState<Page>('home')
  const [nameInput, setNameInput] = useState('')
  const [roomName, setRoomName] = useState('Phòng UNO')
  const [roomCode, setRoomCode] = useState('')
  const [rooms, setRooms] = useState<Room[]>([])
  const [loading, setLoading] = useState(false)
  const [resetting, setResetting] = useState(false)
  const [showCreate, setShowCreate] = useState(false)
  const [showJoin, setShowJoin] = useState(false)
  const [showColors, setShowColors] = useState(false)
  const [selectedWildId, setSelectedWildId] = useState<string | null>(null)
  const [localError, setLocalError] = useState('')
  const [now, setNow] = useState(Date.now())

  useEffect(() => {
    const intervalId = window.setInterval(() => setNow(Date.now()), 250)
    return () => window.clearInterval(intervalId)
  }, [])

  const secondsRemaining = turnDeadline === null
    ? null
    : Math.max(0, Math.ceil((turnDeadline - now) / 1000))

  const currentRoom = room

  const myPlayer = currentRoom?.players.find(
    player => player.playerId === playerId
  )

  const isHost = currentRoom?.hostPlayerId === playerId

  const you = game.players.find(player => player.isYou)
  const top = game.discard[game.discard.length - 1]

  const playableIds = useMemo(
    () => new Set(game.playableCardIds || []),
    [game.playableCardIds]
  )

  // Tự chuyển giao diện dựa trên trạng thái thực tế nhận từ Backend.
  useEffect(() => {
    if (game.finished || currentRoom?.status === 'PLAYING') {
      setPage('game')
    } else if (currentRoom) {
      setPage('lobby')
    }
  }, [
    game.finished,
    currentRoom?.status,
    currentRoom?.roomId,
  ])

  useEffect(() => {
    if (page !== 'home') return

    refreshRooms()
      .then(setRooms)
      .catch(() => setRooms([]))
  }, [page, refreshRooms])

  async function loadRooms() {
    setLoading(true)
    setLocalError('')

    try {
      setRooms(await refreshRooms())
    } catch (err) {
      setLocalError(
        err instanceof Error
          ? err.message
          : 'Không tải được danh sách phòng.'
      )
    } finally {
      setLoading(false)
    }
  }

  async function handleCreate() {
    if (!nameInput.trim()) {
      setLocalError('Vui lòng nhập tên người chơi.')
      return
    }

    if (!roomName.trim()) {
      setLocalError('Vui lòng nhập tên phòng.')
      return
    }

    setLoading(true)
    setLocalError('')
    clearError()

    try {
      await createRoom(roomName.trim(), nameInput.trim())
      setShowCreate(false)
      setPage('lobby')
    } catch (err) {
      setLocalError(
        err instanceof Error ? err.message : 'Không tạo được phòng.'
      )
    } finally {
      setLoading(false)
    }
  }

  async function handleJoin(code: string) {
    if (!nameInput.trim()) {
      setLocalError('Vui lòng nhập tên người chơi.')
      return
    }

    if (!code.trim()) {
      setLocalError('Vui lòng nhập mã phòng.')
      return
    }

    setLoading(true)
    setLocalError('')
    clearError()

    try {
      await joinRoom(code.trim().toUpperCase(), nameInput.trim())
      setShowJoin(false)
      setPage('lobby')
    } catch (err) {
      setLocalError(
        err instanceof Error
          ? err.message
          : 'Không tham gia được phòng.'
      )
    } finally {
      setLoading(false)
    }
  }

  async function handleQuickJoin() {
    if (!nameInput.trim()) {
      setLocalError('Vui lòng nhập tên người chơi trước.')
      return
    }

    setLoading(true)
    setLocalError('')
    clearError()

    try {
      await quickJoin(nameInput.trim())
      setPage('lobby')
    } catch (err) {
      setLocalError(
        err instanceof Error
          ? err.message
          : 'Không tìm được phòng.'
      )
    } finally {
      setLoading(false)
    }
  }

  function handleLeave() {
    leaveRoom()
    setPage('home')
    setShowColors(false)
    setSelectedWildId(null)
    setResetting(false)
    setLocalError('')
    loadRooms()
  }

  function handleFinishGame() {
    if (resetting) return

    setResetting(true)
    setLocalError('')
    clearError()
    setShowColors(false)
    setSelectedWildId(null)

    try {
      resetGame()
    } catch (err) {
      setResetting(false)
      setLocalError(
        err instanceof Error
          ? err.message
          : 'Không gửi được yêu cầu chơi lại.'
      )
    }
  }

  // Khi Backend xác nhận GAME_RESET, game.finished sẽ trở thành false
  // và phòng chuyển về WAITING. Khi đó giao diện tự chuyển về lobby.
  useEffect(() => {
    if (
      resetting &&
      !game.finished &&
      currentRoom?.status === 'WAITING'
    ) {
      setResetting(false)
      setShowColors(false)
      setSelectedWildId(null)
      setPage('lobby')
    }
  }, [resetting, game.finished, currentRoom?.status])

  function copyRoomCode() {
    if (currentRoom?.roomCode) {
      navigator.clipboard?.writeText(currentRoom.roomCode)
    }
  }

  const roomPlayers: Player[] = (currentRoom?.players || [])
    .filter(player => player.active !== false)
    .map(player => ({
      id: player.playerId,
      name: player.username,
      avatar: '🎮',
      cards: Array.from(
        {
          length:
            game.players.find(p => p.id === player.playerId)?.cards.length ?? 7,
        },
        (_, index) => ({
          id: `room-${player.playerId}-${index}`,
          color: 'wild' as const,
          value: 'wild' as const,
        })
      ),
      isYou: player.playerId === playerId,
      ready: player.ready,
      connected: player.connected,
      active: player.active,
    }))

  const gamePlayers = game.players.length ? game.players : roomPlayers
  const opponents = gamePlayers.filter(player => !player.isYou)
  const currentTurnId = game.currentPlayerId

  if (page === 'home') {
    return (
      <main className="home-screen">
        <BackgroundMusic />

        <nav className="top-nav">
          <div className="brand-mark">C</div>
          <span className="brand">
            CARD<span>ARENA</span>
          </span>
          <span className="nav-pill">UNO MULTIPLAYER</span>

          <div className="nav-right">
            <span className="online-dot" />
            ONLINE CARD BATTLE
          </div>
        </nav>

        <section className="hero">
          <div className="hero-copy">
            <div className="eyebrow">
              <span />
              THE ULTIMATE UNO ARENA
            </div>

            <h1>
              PLAY YOUR
              <br />
              <em>CARDS.</em>
              <br />
              RULE THE ARENA.
            </h1>

            <p>
              Thách đấu bạn bè, tạo phòng riêng hoặc tham gia
              những trận UNO trực tuyến. Ai hết bài trước sẽ chiến thắng!
            </p>

            <div className="lobby-name">
              <label>TÊN NGƯỜI CHƠI</label>
              <input
                value={nameInput}
                onChange={event => setNameInput(event.target.value)}
                placeholder="Nhập tên của bạn..."
                maxLength={20}
              />
            </div>

            <div className="home-actions">
              <button
                className="primary-btn"
                onClick={() => {
                  setShowCreate(true)
                  setLocalError('')
                }}
              >
                <Plus size={18} /> TẠO PHÒNG
              </button>

              <button
                className="secondary-btn"
                onClick={handleQuickJoin}
                disabled={loading}
              >
                <Zap size={17} /> THAM GIA NGAY
              </button>
            </div>

            <div className="home-actions">
              <button
                className="secondary-btn"
                onClick={() => {
                  setShowJoin(true)
                  setLocalError('')
                }}
              >
                <Search size={17} /> NHẬP MÃ PHÒNG
              </button>

              <button
                className="secondary-btn"
                onClick={loadRooms}
                disabled={loading}
              >
                <RefreshCw size={16} /> TÌM PHÒNG
              </button>
            </div>

            {(localError || error) && (
              <p className="error-message">{localError || error}</p>
            )}

            {showCreate && (
              <div className="lobby-panel">
                <h3>TẠO PHÒNG UNO</h3>
                <label>TÊN PHÒNG</label>
                <input
                  value={roomName}
                  onChange={event => setRoomName(event.target.value)}
                  maxLength={30}
                  placeholder="Tên phòng..."
                />

                <div className="panel-actions">
                  <button
                    className="secondary-btn"
                    onClick={() => setShowCreate(false)}
                  >
                    HỦY
                  </button>

                  <button
                    className="primary-btn"
                    onClick={handleCreate}
                    disabled={loading}
                  >
                    {loading ? 'ĐANG TẠO...' : 'TẠO PHÒNG'}
                  </button>
                </div>
              </div>
            )}

            {showJoin && (
              <div className="lobby-panel">
                <h3>THAM GIA PHÒNG</h3>
                <label>MÃ PHÒNG</label>
                <input
                  value={roomCode}
                  onChange={event =>
                    setRoomCode(event.target.value.toUpperCase())
                  }
                  maxLength={6}
                  placeholder="VD: A1B2C3"
                />

                <div className="panel-actions">
                  <button
                    className="secondary-btn"
                    onClick={() => setShowJoin(false)}
                  >
                    HỦY
                  </button>

                  <button
                    className="primary-btn"
                    onClick={() => handleJoin(roomCode)}
                    disabled={loading}
                  >
                    {loading ? 'ĐANG VÀO...' : 'THAM GIA'}
                  </button>
                </div>
              </div>
            )}

            <div className="hero-stats">
              <div>
                <b>02–04</b>
                <small>PLAYERS</small>
              </div>
              <div>
                <b>UNO</b>
                <small>CLASSIC GAME</small>
              </div>
              <div>
                <b>LIVE</b>
                <small>ONLINE MATCH</small>
              </div>
            </div>
          </div>

          <div className="hero-art">
            <div className="orbit orbit-one" />
            <div className="orbit orbit-two" />
            <div className="hero-card c1">7</div>
            <div className="hero-card c2">↻</div>
            <div className="hero-card c3">+2</div>
            <div className="hero-card c4">UNO</div>
            <div className="hero-glow" />
          </div>
        </section>

        <section className="room-browser">
          <div className="room-browser-heading">
            <div>
              <span className="section-kicker">PUBLIC MATCHES</span>
              <h2>PHÒNG ĐANG CHỜ</h2>
            </div>

            <button
              className="secondary-btn"
              onClick={loadRooms}
              disabled={loading}
            >
              <RefreshCw size={15} /> LÀM MỚI
            </button>
          </div>

          {rooms.length === 0 ? (
            <p className="empty-rooms">
              {loading
                ? 'Đang tải danh sách phòng...'
                : 'Chưa có phòng nào đang chờ. Hãy tạo phòng mới!'}
            </p>
          ) : (
            <div className="room-list">
              {rooms.map(item => (
                <div className="room-item" key={item.roomId}>
                  <div>
                    <strong>{item.roomName}</strong>
                    <span>Mã: {item.roomCode}</span>
                  </div>

                  <span className="room-count">
                    <Users size={14} /> {item.playerCount}/{item.maxPlayers}
                  </span>

                  <button
                    className="primary-btn"
                    onClick={() => handleJoin(item.roomCode)}
                    disabled={loading || item.playerCount >= item.maxPlayers}
                  >
                    VÀO PHÒNG
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>

        <footer className="home-footer">
          <span>© 2026 CARD ARENA</span>
          <span>UNO CLASSIC MULTIPLAYER</span>
          <span>PLAY FAIR · PLAY TO WIN</span>
        </footer>
      </main>
    )
  }

  if (page === 'lobby' && currentRoom) {
    return (
      <main className="game-screen">
        <BackgroundMusic />

        <header className="game-header">
          <button
            className="icon-btn"
            onClick={handleLeave}
            title="Rời phòng"
          >
            <ArrowLeft size={18} />
          </button>

          <div className="brand-mark small">C</div>
          <div className="brand">
            CARD<span>ARENA</span>
          </div>

          <div className="room-chip">
            ROOM <b>{currentRoom.roomCode}</b>
            <button onClick={copyRoomCode} title="Sao chép mã phòng">
              <Copy size={13} />
            </button>
          </div>

          <div className="header-spacer" />

          <div className="live-status">
            {connected ? <Wifi size={15} /> : <WifiOff size={15} />}
            {connected ? 'CONNECTED' : 'CONNECTING'}
          </div>
        </header>

        <section className="waiting-room">
          <div className="waiting-heading">
            <span className="section-kicker">
              UNO CLASSIC · PRIVATE MATCH
            </span>
            <h1>PHÒNG CHỜ</h1>
            <p>
              Ván đấu đã kết thúc hoặc phòng đang chờ người chơi.
              Hãy sẵn sàng để bắt đầu ván mới!
            </p>
          </div>

          <div className="room-code-box">
            <span>MÃ PHÒNG CỦA BẠN</span>
            <strong>{currentRoom.roomCode}</strong>
            <button className="secondary-btn" onClick={copyRoomCode}>
              <Copy size={15} /> SAO CHÉP
            </button>
          </div>

          <div className="waiting-panel">
            <div className="waiting-panel-heading">
              <h2>
                <Users size={19} /> NGƯỜI CHƠI
              </h2>
              <span>
                {currentRoom.playerCount}/{currentRoom.maxPlayers}
              </span>
            </div>

            <div className="waiting-players">
              {currentRoom.players.map(player => (
                <div className="waiting-player" key={player.playerId}>
                  <div className="avatar">🎮</div>

                  <div className="waiting-player-info">
                    <strong>
                      {player.username}
                      {player.playerId === currentRoom.hostPlayerId && ' 👑'}
                      {player.playerId === playerId && ' (Bạn)'}
                    </strong>
                    <span>
                      {player.connected
                        ? 'Đang kết nối'
                        : 'Mất kết nối'}
                    </span>
                  </div>

                  <span
                    className={`ready-state ${
                      player.ready ? 'is-ready' : ''
                    }`}
                  >
                    {player.ready ? (
                      <>
                        <Check size={14} /> SẴN SÀNG
                      </>
                    ) : (
                      'CHƯA SẴN SÀNG'
                    )}
                  </span>
                </div>
              ))}

              {Array.from(
                {
                  length: Math.max(
                    0,
                    currentRoom.maxPlayers - currentRoom.players.length
                  ),
                },
                (_, index) => (
                  <div
                    className="waiting-player empty-player"
                    key={`empty-${index}`}
                  >
                    <div className="avatar">?</div>
                    <div className="waiting-player-info">
                      <strong>Đang chờ người chơi...</strong>
                      <span>Chỗ trống</span>
                    </div>
                  </div>
                )
              )}
            </div>

            <div className="waiting-actions">
              <button
                className="secondary-btn"
                onClick={() => setReady(!myPlayer?.ready)}
                disabled={!connected || currentRoom.status !== 'WAITING'}
              >
                {myPlayer?.ready
                  ? 'HỦY SẴN SÀNG'
                  : 'TÔI ĐÃ SẴN SÀNG'}
              </button>

              {isHost && (
                <button
                  className="primary-btn"
                  onClick={startGame}
                  disabled={
                    !connected ||
                    currentRoom.status !== 'WAITING' ||
                    currentRoom.players.length < currentRoom.minPlayers ||
                    !currentRoom.players.every(
                      player =>
                        player.ready &&
                        player.active &&
                        player.connected
                    )
                  }
                >
                  BẮT ĐẦU TRẬN ĐẤU
                </button>
              )}
            </div>

            {currentRoom.status === 'FINISHED' && (
              <p className="waiting-hint">
                Đang chờ máy chủ đặt lại phòng. Vui lòng đợi trong giây lát.
              </p>
            )}

            {!isHost && (
              <p className="waiting-hint">
                Chủ phòng sẽ bắt đầu trận đấu khi mọi người đã sẵn sàng.
              </p>
            )}
          </div>

          {(error || localError) && (
            <p className="error-message">{error || localError}</p>
          )}
        </section>

        <footer className="game-footer">
          <span>♠ CARD ARENA · UNO CLASSIC</span>
          <span>WAITING FOR PLAYERS</span>
          <button onClick={handleLeave}>
            <LogOut size={13} /> RỜI PHÒNG
          </button>
        </footer>
      </main>
    )
  }

  if (!currentRoom) {
    return (
      <main className="game-screen">
        <BackgroundMusic />

        <div className="waiting-heading">
          <h1>Không tìm thấy phòng</h1>
          <button className="primary-btn" onClick={handleLeave}>
            VỀ SẢNH
          </button>
        </div>
      </main>
    )
  }

  const otherPlayers = opponents.slice(0, 3)
  const myTurn = game.currentPlayerId === playerId
  const canPlay = myTurn && !game.finished

  return (
    <main className="game-screen">
      <BackgroundMusic />

      <header className="game-header">
        <button className="icon-btn" onClick={handleLeave}>
          <ArrowLeft size={18} />
        </button>

        <div className="brand-mark small">C</div>
        <div className="brand">
          CARD<span>ARENA</span>
        </div>

        <div className="room-chip">
          ROOM <b>{currentRoom.roomCode}</b>
          <button onClick={copyRoomCode}>
            <Copy size={13} />
          </button>
        </div>

        <div className="header-spacer" />

        <div className="live-status">
          {connected ? <Wifi size={15} /> : <WifiOff size={15} />}
          {connected ? 'LIVE ONLINE' : 'DISCONNECTED'}
        </div>
      </header>

      <section className="table-wrap">
        <div className="table-topline">
          <span>
            <Users size={15} /> {gamePlayers.length} PLAYERS
          </span>
          <span>
            UNO CLASSIC <i>•</i> ONLINE ROOM
          </span>
        </div>

        <div className="table-surface">
          {otherPlayers[0] && (
            <div className="opponents opponents-top">
              <Opponent
                player={otherPlayers[0]}
                active={currentTurnId === otherPlayers[0].id}
              />
            </div>
          )}

          {otherPlayers[1] && (
            <div className="opponents opponents-left">
              <Opponent
                player={otherPlayers[1]}
                active={currentTurnId === otherPlayers[1].id}
              />
            </div>
          )}

          {otherPlayers[2] && (
            <div className="opponents opponents-right">
              <Opponent
                player={otherPlayers[2]}
                active={currentTurnId === otherPlayers[2].id}
              />
            </div>
          )}

          <div className="center-play">
            <div className="pile-block">
              <span className="pile-label">DRAW PILE</span>
              <button
                className="draw-pile"
                onClick={drawCard}
                disabled={!canPlay}
              >
                <UnoCard back />
                <span className="pile-count">{game.drawCount}</span>
              </button>
            </div>

            <div className="direction-mark">
              {game.direction === 1 ? '↻' : '↺'}
            </div>

            <div className="pile-block">
              <span className="pile-label">CURRENT CARD</span>
              <div className="discard-card">
                {top ? <UnoCard card={top} /> : <UnoCard back />}
              </div>
            </div>

            <div className="current-color">
              <span className={`color-dot ${game.currentColor}`} />
              MÀU HIỆN TẠI:
              <b>{colorNames[game.currentColor]}</b>
            </div>
          </div>

          <div className="turn-message">
            {game.finished ? (
              <Trophy size={16} />
            ) : (
              <span className="pulse-dot" />
            )}
            {game.message ||
              (myTurn
                ? 'Đến lượt của bạn!'
                : 'Đang chờ người chơi...')}
            {!game.finished && secondsRemaining !== null && (
              <span className={`turn-countdown ${secondsRemaining <= 10 ? 'urgent' : ''}`}>
                <span aria-hidden="true">⏱</span> {secondsRemaining}s
              </span>
            )}
          </div>
        </div>
      </section>

      <section className="hand-section">
        <div className="hand-heading">
          <div>
            <span className="section-kicker">YOUR HAND</span>
            <h2>
              BÀI CỦA BẠN <small>({you?.cards.length ?? 0})</small>
            </h2>
          </div>

          <div className="hand-actions">
            {game.canPass && (
              <button className="secondary-btn" onClick={passTurn}>
                BỎ LƯỢT
              </button>
            )}

            <button
              className="secondary-btn"
              onClick={drawCard}
              disabled={!canPlay}
            >
              + RÚT BÀI
            </button>

            <button
              className="uno-btn"
              onClick={callUno}
              disabled={!canPlay || pendingUno}
            >
              {pendingUno ? 'ĐÃ GỌI UNO' : 'UNO!'}
            </button>
          </div>
        </div>

        <div className="hand-cards">
          {(you?.cards || []).map((card, index) => (
            <div
              className="hand-card"
              key={card.id}
              style={{ '--i': index } as CSSProperties}
            >
              <UnoCard
                card={card}
                playable={canPlay && playableIds.has(card.id)}
                onClick={() => {
                  if (!canPlay || !playableIds.has(card.id)) return

                  if (
                    card.value === 'wild' ||
                    card.value === 'wild4'
                  ) {
                    setSelectedWildId(card.id)
                    setShowColors(true)
                  } else {
                    playCard(card.id)
                  }
                }}
              />
            </div>
          ))}
        </div>

        {showColors && (
          <div className="color-picker">
            <span>CHỌN MÀU TIẾP THEO</span>

            {(['red', 'blue', 'green', 'yellow'] as const).map(color => (
              <button
                key={color}
                className={`color-choice ${color}`}
                onClick={() => {
                  if (!selectedWildId) return

                  const cardId = selectedWildId

                  chooseColor(color)
                  setShowColors(false)
                  setSelectedWildId(null)
                  playCard(cardId)
                }}
              >
                {colorNames[color]}
              </button>
            ))}

            <button
              className="secondary-btn"
              onClick={() => {
                setShowColors(false)
                setSelectedWildId(null)
              }}
            >
              HỦY
            </button>
          </div>
        )}
      </section>

      {game.finished && (
        <div className="game-result">
          <Trophy size={24} />

          <strong>
            {winnerUsername
              ? `${winnerUsername} CHIẾN THẮNG!`
              : 'VÁN ĐẤU KẾT THÚC'}
          </strong>

          <span>
            {game.winnerId === playerId
              ? 'Chúc mừng bạn đã chiến thắng!'
              : winnerUsername
                ? `Người chiến thắng là ${winnerUsername}.`
                : 'Trận đấu đã kết thúc.'}
          </span>

          <button
            className="primary-btn"
            onClick={handleFinishGame}
            disabled={resetting || !connected}
          >
            {resetting ? 'ĐANG ĐẶT LẠI PHÒNG...' : 'CHƠI LẠI TRONG PHÒNG'}
          </button>

          {resetting && (
            <span>Đang chờ máy chủ xác nhận đặt lại ván chơi...</span>
          )}
        </div>
      )}

      <footer className="game-footer">
        <span>♠ CARD ARENA · UNO CLASSIC</span>
        <span>
          {connected ? 'ONLINE MULTIPLAYER' : 'CONNECTION LOST'}
        </span>
        <button onClick={handleLeave}>
          <LogOut size={13} /> RỜI PHÒNG
        </button>
      </footer>
    </main>
  )
}
