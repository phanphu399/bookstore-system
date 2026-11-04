import { memo, useRef, useEffect, useState } from 'react'
import { Check, Radio, Clock, ChevronDown, ChevronUp } from 'lucide-react'
import type { ExecutionStep } from '../types/visualizer.types.ts'

interface CanvasExecutionTimelineProps {
  steps: ExecutionStep[]
  currentStepIndex: number
  onStepClick: (index: number) => void
}

export const CanvasExecutionTimeline = memo(function CanvasExecutionTimeline({
  steps,
  currentStepIndex,
  onStepClick,
}: CanvasExecutionTimelineProps) {
  // Default to compact single-line ticker to avoid covering canvas nodes
  const [expanded, setExpanded] = useState(false)
  const activeItemRef = useRef<HTMLDivElement | null>(null)

  useEffect(() => {
    if (expanded) {
      activeItemRef.current?.scrollIntoView({
        behavior: 'smooth',
        block: 'nearest',
      })
    }
  }, [currentStepIndex, expanded])

  const activeStep = steps[currentStepIndex] || steps[0]
  const activeTime = activeStep?.event?.timestamp || activeStep?.log?.timestamp?.slice(0, 8) || '00:00:00'
  const activeTitle = activeStep?.event?.title || activeStep?.title || 'System Initializing'

  return (
    <div className="absolute bottom-3.5 left-3.5 z-20 font-mono transition-all">
      {/* 1-Line Real-Time Event Ticker */}
      <button
        onClick={() => setExpanded(!expanded)}
        className="flex items-center gap-2 rounded-lg border border-slate-700/80 bg-slate-900/90 hover:bg-slate-800/90 px-2.5 py-1.5 shadow-lg backdrop-blur-xl transition-all text-xs text-slate-200 cursor-pointer group max-w-[calc(100vw-110px)] sm:max-w-[420px]"
        title="Bấm để mở danh sách Timeline đầy đủ"
      >
        <span className="flex items-center gap-1.5 shrink-0 text-[10px] text-slate-400">
          <Clock className="h-3 w-3 text-indigo-400" />
          <span className="text-slate-400">[{activeTime}]</span>
        </span>

        <span className="shrink-0 text-indigo-400 font-bold">
          <Radio className="h-3 w-3 animate-spin inline-block" />
        </span>

        <span className="text-[11px] font-medium text-slate-100 truncate">
          {activeTitle}
        </span>

        <span className="rounded bg-indigo-500/20 text-indigo-300 text-[9px] px-1 py-0.2 shrink-0 ml-auto border border-indigo-500/30">
          {currentStepIndex + 1}/{steps.length}
        </span>

        {expanded ? (
          <ChevronDown className="h-3 w-3 text-slate-400 shrink-0 ml-0.5" />
        ) : (
          <ChevronUp className="h-3 w-3 text-slate-400 shrink-0 ml-0.5 group-hover:text-slate-200" />
        )}
      </button>

      {/* Expanded Multi-Step Timeline Popover */}
      {expanded && (
        <div className="absolute bottom-10 left-0 w-[calc(100vw-40px)] sm:w-[340px] max-w-[360px] rounded-xl border border-slate-700/80 bg-slate-900/95 shadow-2xl backdrop-blur-2xl p-2.5 space-y-1 text-xs animate-in fade-in zoom-in-95 duration-150 max-h-[220px] overflow-y-auto scrollbar-thin">
          <div className="flex items-center justify-between border-b border-slate-800 pb-1.5 px-1 mb-1 text-[10px] text-slate-400 font-bold uppercase tracking-wider">
            <span>Execution Timeline</span>
            <span className="text-indigo-400">Click bước để tua</span>
          </div>

          {steps.map((step, idx) => {
            const isCompleted = idx < currentStepIndex
            const isCurrent = idx === currentStepIndex
            const time = step.event?.timestamp || step.log.timestamp.slice(0, 8)
            const title = step.event?.title || step.title

            return (
              <div
                key={step.id}
                ref={isCurrent ? activeItemRef : null}
                onClick={() => onStepClick(idx)}
                className={`group flex items-start gap-2 rounded-lg px-2 py-1.5 cursor-pointer transition-all ${
                  isCurrent
                    ? 'bg-indigo-500/20 border border-indigo-500/40 text-slate-100 shadow-xs'
                    : isCompleted
                      ? 'hover:bg-slate-800/60 text-slate-300 border border-transparent'
                      : 'text-slate-500 dark:text-slate-400 hover:text-slate-400 hover:bg-slate-950/40 border border-transparent'
                }`}
              >
                {/* Timestamp */}
                <span className={`shrink-0 font-mono text-[9px] ${isCurrent ? 'text-indigo-300 font-bold' : isCompleted ? 'text-slate-400' : 'text-slate-600 dark:text-slate-400'}`}>
                  [{time}]
                </span>

                {/* State Icon */}
                <span className="shrink-0 mt-0.5">
                  {isCompleted ? (
                    <Check className="h-3 w-3 text-emerald-400 stroke-[2.5]" />
                  ) : isCurrent ? (
                    <Radio className="h-3 w-3 text-indigo-400 animate-spin" />
                  ) : (
                    <span className="inline-block h-2 w-2 rounded-full border border-slate-600 ml-0.5" />
                  )}
                </span>

                {/* Event Title */}
                <span className={`leading-tight line-clamp-1 text-[10px] ${isCurrent ? 'font-semibold text-slate-100' : isCompleted ? 'text-slate-300' : 'text-slate-500 dark:text-slate-400'}`}>
                  {title}
                </span>
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
})
