
import { useEffect, useRef, useState } from 'react'
import { Volume2, VolumeX } from 'lucide-react'

export default function BackgroundMusic() {
  const audioRef = useRef<HTMLAudioElement>(null)
  const [playing, setPlaying] = useState(false)

  const toggleMusic = async () => {
    const audio = audioRef.current
    if (!audio) return

    if (playing) {
      audio.pause()
      setPlaying(false)
    } else {
      try {
        await audio.play()
        setPlaying(true)
      } catch {
        setPlaying(false)
      }
    }
  }

  useEffect(() => {
    const audio = audioRef.current
    if (!audio) return

    audio.volume = 0.25
    audio.loop = true
  }, [])

  return (
    <>
      <audio ref={audioRef} src="/music/background.mp3" loop />

      <button
        type="button"
        onClick={toggleMusic}
        className="music-toggle"
        title={playing ? 'Tắt nhạc' : 'Bật nhạc'}
      >
        {playing ? <Volume2 size={20} /> : <VolumeX size={20} />}
        {playing ? 'Tắt nhạc' : 'Bật nhạc'}
      </button>
    </>
  )
}
