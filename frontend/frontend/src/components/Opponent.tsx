
import type { Player } from '../types/game'
import UnoCard from './UnoCard'

export default function Opponent({
  player,
  active,
}: {
  player: Player
  active: boolean
}) {
  const cardCount = player.cards.length

  return (
    <div className={`opponent ${active ? 'active' : ''}`}>
      <div className="avatar">{player.avatar || '🎮'}</div>

      <div className="opponent-info">
        <strong>
          {player.name}
          {player.isYou ? ' (Bạn)' : ''}
        </strong>

        <span>
          {player.ready
            ? 'Đã sẵn sàng'
            : player.connected === false
              ? 'Mất kết nối'
              : `${cardCount} lá bài`}
        </span>
      </div>

      <div className="mini-cards">
        {Array.from(
          { length: Math.min(cardCount, 5) },
          (_, index) => (
            <UnoCard key={index} back />
          )
        )}
      </div>

      {active && (
        <span className="turn-tag">ĐANG LƯỢT</span>
      )}
    </div>
  )
}
