import { memo } from 'react'
import {
  Play,
  Pause,
  RotateCcw,
  SkipForward,
  SkipBack,
  Gauge,
  CheckCircle2,
} from 'lucide-react'
import type { SimulationSpeed, SimulationState } from '../types/visualizer.types.ts'

interface FlowControlsProps {
  state: SimulationState
  currentStepIndex: number
  totalSteps: number
  speed: SimulationSpeed
  onPlay: () => void
  onPause: () => void
  onReset: () => void
  onNext: () => void
  onPrev: () => void
  onSetSpeed: (speed: SimulationSpeed) => void
}

const SPEED_OPTIONS: { value: SimulationSpeed; label: string; tooltip: string }[] = [
  { value: 0.25, label: '0.25x', tooltip: 'Rất chậm (Soi chi tiết packet)' },
  { value: 0.5, label: '0.5x', tooltip: 'Chậm & Rõ (Khuyên dùng)' },
  { value: 0.75, label: '0.75x', tooltip: 'Mượt mà' },
  { value: 1, label: '1.0x', tooltip: 'Chuẩn (3.5s / bước)' },
  { value: 1.5, label: '1.5x', tooltip: 'Nhanh' },
]

export const FlowControls = memo(function FlowControls({
  state,
  currentStepIndex,
  totalSteps,
  speed,
  onPlay,
  onPause,
  onReset,
  onNext,
  onPrev,
  onSetSpeed,
}: FlowControlsProps) {
  const isPlaying = state === 'running'
  const isCompleted = state === 'completed'
  const progressPercent = totalSteps > 0 ? Math.round(((currentStepIndex + 1) / totalSteps) * 100) : 0

  return (
    <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-2.5 sm:gap-3 rounded-xl border border-slate-800/80 bg-slate-900/80 p-2.5 sm:px-4 sm:py-2.5 shadow-md backdrop-blur-md">
      {/* 1. Main Action Buttons & Progress Row on Mobile */}
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5 sm:gap-2">
          {/* Play / Pause Toggle */}
          <button
            onClick={isPlaying ? onPause : onPlay}
            className={`flex h-9 items-center gap-2 rounded-xl px-3 sm:px-3.5 font-semibold text-xs transition-all active:scale-95 shrink-0 ${
              isPlaying
                ? 'border border-slate-700/80 bg-slate-800 text-indigo-300 hover:bg-slate-700 shadow-xs'
                : isCompleted
                  ? 'border border-slate-700/80 bg-slate-800 text-slate-200 hover:bg-slate-700 shadow-xs'
                  : 'bg-indigo-600 hover:bg-indigo-500 text-white shadow-xs'
            }`}
            title={isPlaying ? 'Tạm dừng mô phỏng (Phím Space)' : 'Bắt đầu mô phỏng (Phím Space)'}
          >
            {isPlaying ? (
              <>
                <Pause className="h-3.5 w-3.5 fill-current" />
                <span>Tạm dừng</span>
              </>
            ) : isCompleted ? (
              <>
                <RotateCcw className="h-3.5 w-3.5" />
                <span>Chạy lại</span>
              </>
            ) : (
              <>
                <Play className="h-3.5 w-3.5 fill-current" />
                <span>Bắt đầu</span>
              </>
            )}
          </button>

          {/* Step Backward */}
          <button
            onClick={onPrev}
            disabled={currentStepIndex <= 0}
            className="flex h-9 w-9 items-center justify-center rounded-xl border border-slate-700/80 bg-slate-800/90 text-slate-300 transition-all hover:bg-slate-700 hover:text-white disabled:opacity-30 disabled:pointer-events-none shadow-xs shrink-0"
            title="Bước trước đó"
          >
            <SkipBack className="h-3.5 w-3.5" />
          </button>

          {/* Step Forward */}
          <button
            onClick={onNext}
            disabled={currentStepIndex >= totalSteps - 1}
            className="flex h-9 w-9 items-center justify-center rounded-xl border border-slate-700/80 bg-slate-800/90 text-slate-300 transition-all hover:bg-slate-700 hover:text-white disabled:opacity-30 disabled:pointer-events-none shadow-xs shrink-0"
            title="Bước kế tiếp (Manual Step)"
          >
            <SkipForward className="h-3.5 w-3.5" />
          </button>

          {/* Reset */}
          <button
            onClick={onReset}
            className="flex h-9 w-9 items-center justify-center rounded-xl border border-slate-700/80 bg-slate-800/90 text-slate-300 transition-all hover:bg-slate-700 hover:text-white shadow-xs shrink-0"
            title="Đặt lại từ đầu"
          >
            <RotateCcw className="h-3.5 w-3.5" />
          </button>
        </div>

        {/* Step Progress Counter - Compact Mobile / Normal Desktop */}
        <div className="flex items-center gap-2 shrink-0">
          <div className="flex flex-col items-end sm:items-start font-mono">
            <div className="flex items-center gap-1.5">
              <span className="hidden sm:inline text-[10px] font-bold uppercase tracking-wider text-slate-400">
                Tiến trình
              </span>
              <span className="rounded bg-indigo-500/15 border border-indigo-500/30 px-1.5 py-0.2 text-[10px] sm:text-[11px] font-bold text-indigo-300">
                {Math.min(currentStepIndex + 1, totalSteps)}/{totalSteps}
              </span>
            </div>
            <div className="mt-1 h-1.5 w-20 sm:w-28 rounded-full bg-slate-800 overflow-hidden">
              <div
                className="h-full bg-indigo-500 transition-all duration-300"
                style={{ width: `${progressPercent}%` }}
              />
            </div>
          </div>
        </div>
      </div>

      {/* 2. Speed Selector & Status Row */}
      <div className="flex items-center justify-between sm:justify-end gap-2 border-t border-slate-800/60 pt-2 sm:border-0 sm:pt-0">
        {/* Status Badge */}
        <div className="flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-950/80 px-2 py-1 text-[11px] font-mono shrink-0">
          {isPlaying ? (
            <>
              <span className="h-1.5 w-1.5 rounded-full bg-indigo-400 animate-ping" />
              <span className="font-medium text-indigo-300">
                Chạy ({speed}x)
              </span>
            </>
          ) : isCompleted ? (
            <>
              <CheckCircle2 className="h-3 w-3 text-slate-400" />
              <span className="font-medium text-slate-300">
                Hoàn tất
              </span>
            </>
          ) : (
            <>
              <span className="h-1.5 w-1.5 rounded-full bg-slate-50 dark:bg-slate-9500" />
              <span className="font-medium text-slate-400">Dừng</span>
            </>
          )}
        </div>

        {/* Speed Selector */}
        <div className="flex items-center gap-1">
          <div className="mr-0.5 flex items-center gap-1 text-[11px] text-slate-400 font-mono hidden md:flex">
            <Gauge className="h-3 w-3 text-indigo-400" />
            <span>Tốc độ:</span>
          </div>
          <div className="flex rounded-lg border border-slate-800 bg-slate-950 p-0.5">
            {SPEED_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                onClick={() => onSetSpeed(opt.value)}
                title={opt.tooltip}
                className={`rounded-md px-1.5 sm:px-2 py-0.5 text-[11px] sm:text-xs font-mono font-medium transition-all ${
                  speed === opt.value
                    ? 'bg-indigo-600 text-white shadow-xs font-semibold'
                    : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/60'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  )
})
