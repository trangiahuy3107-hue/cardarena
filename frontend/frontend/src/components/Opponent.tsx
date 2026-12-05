import type { Player } from '../types/game'
import UnoCard from './UnoCard'
export default function Opponent({ player, active }: { player: Player; active: boolean }) {
  return <div className={`opponent ${active ? 'active' : ''}`}>
    <div className="avatar">{player.avatar}</div>
    <div className="opponent-info"><strong>{player.name}</strong><span>{player.cards.length} lá bài</span></div>
    <div className="mini-cards">{Array.from({ length: Math.min(player.cards.length, 5) }, (_, i) => <UnoCard key={i} back />)}</div>
    {active && <span className="turn-tag">ĐANG LƯỢT</span>}
  </div>
}