import type { Card } from '../types/game'
const labels: Record<string,string> = { skip: '⊘', reverse: '⇄', draw2: '+2', wild: '✦', wild4: '+4' }
export default function UnoCard({ card, back = false, selected = false, playable = false, onClick }: { card?: Card; back?: boolean; selected?: boolean; playable?: boolean; onClick?: () => void }) {
  if (back) return <div className="uno-card card-back"><div className="back-logo">UNO</div></div>
  if (!card) return null
  const label = labels[card.value] ?? card.value
  return <button className={`uno-card ${card.color} ${selected ? 'selected' : ''} ${playable ? 'playable' : ''}`} onClick={onClick} type="button">
    <span className="card-corner top">{label}</span>
    <span className="card-center">{label}</span>
    <span className="card-corner bottom">{label}</span>
  </button>
}