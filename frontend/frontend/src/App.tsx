
import { useMemo, useState } from 'react'
import {
  ArrowLeft,
  Settings,
  Volume2,
  Users,
  Copy,
  RotateCcw,
  Trophy,
  Wifi
} from 'lucide-react'

import UnoCard from './components/UnoCard'
import Opponent from './components/Opponent'
import { useGameStore } from './store/gameStore'
import { isPlayable } from './services/mockGameService'

const colorNames: Record<string, string> = {
  red: 'Đỏ',
  blue: 'Xanh dương',
  green: 'Xanh lá',
  yellow: 'Vàng',
  wild: 'Tự do'
}

export default function App() {
  const {
    game,
    playCard,
    drawCard,
    callUno,
    chooseColor,
    reset
  } = useGameStore()

  const [page, setPage] = useState<'home' | 'game'>('home')
  const [showColors, setShowColors] = useState(false)

  const you = game.players[0]
  const top = game.discard[game.discard.length - 1]

  const playableIds = useMemo(
    () =>
      new Set(
        you.cards
          .filter(card =>
            isPlayable(card, top, game.currentColor)
          )
          .map(card => card.id)
      ),
    [you.cards, top, game.currentColor]
  )

  const start = () => {
    reset()
    setPage('game')
  }

  if (page === 'home') {
    return (
      <main className="home-screen">
        <nav className="top-nav">
          <div className="brand-mark">C</div>
          <span className="brand">
            CARD<span>ARENA</span>
          </span>
          <span className="nav-pill">MULTIPLAYER UNO</span>

          <div className="nav-right">
            <span className="online-dot" />
            SERVER MOCK ONLINE
          </div>
        </nav>

        <section className="hero">
          <div className="hero-copy">
            <div className="eyebrow">
              <span />
              THE ULTIMATE CARD BATTLE
            </div>

            <h1>
              PLAY YOUR
              <br />
              <em>CARDS.</em>
              <br />
              RULE THE ARENA.
            </h1>

            <p>
              Thách đấu bạn bè. Chiến thuật từng lượt.
              Trở thành người đầu tiên hết bài.
            </p>

            <button className="primary-btn" onClick={start}>
              VÀO BÀN ĐẤU <span>→</span>
            </button>

            <div className="hero-stats">
              <div>
                <b>04</b>
                <small>PLAYERS</small>
              </div>
              <div>
                <b>108</b>
                <small>UNO CARDS</small>
              </div>
              <div>
                <b>∞</b>
                <small>FUN</small>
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

        <footer className="home-footer">
          <span>© 2026 CARD ARENA</span>
          <span>BUILT FOR THE NEXT MOVE</span>
          <span>DEMO MODE · NO BACKEND REQUIRED</span>
        </footer>
      </main>
    )
  }

  return (
    <main className="game-screen">
      <header className="game-header">
        <button
          className="icon-btn"
          onClick={() => setPage('home')}
        >
          <ArrowLeft size={18} />
        </button>

        <div className="brand-mark small">C</div>

        <div className="brand">
          CARD<span>ARENA</span>
        </div>

        <div className="room-chip">
          ROOM <b>{game.roomCode}</b>
          <button
            onClick={() =>
              navigator.clipboard?.writeText(game.roomCode)
            }
            title="Copy room code"
          >
            <Copy size={13} />
          </button>
        </div>

        <div className="header-spacer" />

        <div className="live-status">
          <Wifi size={15} /> MOCK LIVE
        </div>

        <button className="icon-btn">
          <Volume2 size={18} />
        </button>

        <button className="icon-btn">
          <Settings size={18} />
        </button>
      </header>

      <section className="table-wrap">
        <div className="table-topline">
          <span>
            <Users size={15} /> 4 PLAYERS
          </span>
          <span>
            UNO CLASSIC <i>•</i> PRIVATE ROOM
          </span>
        </div>

        <div className="table-surface">
          <div className="opponents opponents-top">
            <Opponent
              player={game.players[2]}
              active={game.currentPlayer === 2}
            />
          </div>

          <div className="opponents opponents-left">
            <Opponent
              player={game.players[1]}
              active={game.currentPlayer === 1}
            />
          </div>

          <div className="opponents opponents-right">
            <Opponent
              player={game.players[3]}
              active={game.currentPlayer === 3}
            />
          </div>

          <div className="center-play">
            <div className="pile-block">
              <span className="pile-label">DRAW PILE</span>

              <button
                className="draw-pile"
                onClick={drawCard}
              >
                <UnoCard back />
                <span className="pile-count">
                  {game.drawCount}
                </span>
              </button>
            </div>

            <div className="direction-mark">↻</div>

            <div className="pile-block">
              <span className="pile-label">CURRENT CARD</span>

              <div className="discard-card">
                <UnoCard card={top} />
              </div>
            </div>

            <div className="current-color">
              <span
                className={`color-dot ${game.currentColor}`}
              />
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
            {game.message}
          </div>
        </div>
      </section>

      <section className="hand-section">
        <div className="hand-heading">
          <div>
            <span className="section-kicker">YOUR HAND</span>
            <h2>
              BÀI CỦA BẠN <small>({you.cards.length})</small>
            </h2>
          </div>

          <div className="hand-actions">
            <button
              className="secondary-btn"
              onClick={drawCard}
            >
              ＋ RÚT BÀI
            </button>

            <button className="uno-btn" onClick={callUno}>
              UNO!
            </button>
          </div>
        </div>

        <div className="hand-cards">
          {you.cards.map((card, i) => (
            <div
              className="hand-card"
              key={card.id}
              style={{ '--i': i } as React.CSSProperties}
            >
              <UnoCard
                card={card}
                playable={playableIds.has(card.id)}
                onClick={() => {
                  if (card.color === 'wild') {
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

            {(
              ['red', 'blue', 'green', 'yellow'] as const
            ).map(c => (
              <button
                key={c}
                className={`color-choice ${c}`}
                onClick={() => {
                  chooseColor(c)
                  setShowColors(false)

                  const wild = you.cards.find(
                    card => card.color === 'wild'
                  )

                  if (wild) {
                    playCard(wild.id)
                  }
                }}
              >
                {colorNames[c]}
              </button>
            ))}
          </div>
        )}
      </section>

      <footer className="game-footer">
        <span>
          ♠ CARD ARENA <b>·</b> UNO CLASSIC
        </span>

        <span>
          DEMO MODE — GAME STATE IS SIMULATED LOCALLY
        </span>

        <button onClick={start}>
          <RotateCcw size={13} /> CHƠI LẠI
        </button>
      </footer>
    </main>
  )
}
