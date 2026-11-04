import { memo, useEffect, useRef } from 'react'
import {
  Globe,
  Cpu,
  Database,
  Sparkles,
  Shield,
  Check,
  ChevronRight,
  Radio,
} from 'lucide-react'
import type { ExecutionStep } from '../types/visualizer.types.ts'

interface ExecutionTimelineProps {
  steps: ExecutionStep[]
  currentStepIndex: number
  onStepClick: (index: number) => void
}

const CATEGORY_ICONS = {
  network: Globe,
  compute: Cpu,
  database: Database,
  ai: Sparkles,
  security: Shield,
}

export const ExecutionTimeline = memo(function ExecutionTimeline({
  steps,
  currentStepIndex,
  onStepClick,
}: ExecutionTimelineProps) {
  const percentComplete = steps.length > 0 ? Math.round(((currentStepIndex + 1) / steps.length) * 100) : 0
  const activeStepRef = useRef<HTMLButtonElement | null>(null)

  useEffect(() => {
    activeStepRef.current?.scrollIntoView({
      behavior: 'smooth',
      block: 'nearest',
      inline: 'center',
    })
  }, [currentStepIndex])

  return (
    <div className="rounded-xl border border-slate-800/80 bg-slate-900/80 p-3 shadow-md backdrop-blur-md">
      <div className="mb-2.5 flex items-center justify-between px-1">
        <div className="flex items-center gap-2">
          <span className="font-mono text-xs font-bold uppercase tracking-wider text-slate-300">
            Dòng thời gian thực thi (Execution Timeline)
          </span>
          <span className="rounded bg-indigo-500/15 border border-indigo-500/30 px-2 py-0.5 font-mono text-[10px] font-bold text-indigo-300">
            {percentComplete}% COMPLETED
          </span>
        </div>
        <span className="hidden sm:inline text-[11px] font-mono text-slate-400">
          Click bước để tua nhanh
        </span>
      </div>

      <div className="flex items-center gap-2 overflow-x-auto pb-1.5 scrollbar-none">
        {steps.map((step, index) => {
          const isCurrent = index === currentStepIndex
          const isPassed = index < currentStepIndex
          const StepIcon = CATEGORY_ICONS[step.category] || Globe

          return (
            <div key={step.id} className="flex items-center shrink-0">
              <button
                ref={isCurrent ? activeStepRef : null}
                onClick={() => onStepClick(index)}
                className={`group flex items-center gap-2.5 rounded-xl border px-3.5 py-2 text-left transition-all ${
                  isCurrent
                    ? 'border-indigo-500/80 bg-indigo-500/15 shadow-[0_4px_16px_rgba(99,102,241,0.2)] ring-1 ring-indigo-500/40'
                    : isPassed
                      ? 'border-slate-700/60 bg-slate-900/60 hover:bg-slate-800/70 text-slate-300'
                      : 'border-slate-800/80 bg-slate-900/40 hover:bg-slate-800/50 hover:border-slate-700 text-slate-500 dark:text-slate-400'
                }`}
              >
                {/* Step Indicator Circle */}
                <div
                  className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold font-mono transition-all ${
                    isCurrent
                      ? 'bg-indigo-600 text-white shadow-[0_0_8px_rgba(99,102,241,0.5)]'
                      : isPassed
                        ? 'bg-slate-800 text-slate-300 border border-slate-700/70'
                        : 'bg-slate-800/80 text-slate-500 dark:text-slate-400 group-hover:text-slate-400'
                  }`}
                >
                  {isPassed ? <Check className="h-3.5 w-3.5 stroke-[2.5]" /> : step.stepNumber}
                </div>

                {/* Step Metadata */}
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <StepIcon
                      className={`h-3 w-3 shrink-0 ${
                        isCurrent
                          ? 'text-indigo-400'
                          : isPassed
                            ? 'text-slate-400'
                            : 'text-slate-500 dark:text-slate-400'
                      }`}
                    />
                    <span
                      className={`text-xs font-semibold truncate max-w-[130px] ${
                        isCurrent
                          ? 'text-slate-100 font-bold'
                          : isPassed
                            ? 'text-slate-300'
                            : 'text-slate-400 group-hover:text-slate-300'
                      }`}
                    >
                      {step.title}
                    </span>
                  </div>
                  <div className="flex items-center gap-1.5 font-mono text-[9px] text-slate-400 mt-0.5">
                    <span className="uppercase text-slate-400">{step.category}</span>
                    <span>•</span>
                    <span>{step.durationMs}ms</span>
                    {isCurrent && (
                      <span className="ml-1 inline-flex items-center gap-0.5 text-indigo-400 font-bold">
                        <Radio className="h-2.5 w-2.5 animate-spin" />
                        <span>ACTIVE</span>
                      </span>
                    )}
                  </div>
                </div>
              </button>

              {/* Separator Chevron */}
              {index < steps.length - 1 && (
                <ChevronRight className="mx-1 h-3.5 w-3.5 shrink-0 text-slate-700 dark:text-slate-300" />
              )}
            </div>
          )
        })}
      </div>
    </div>
  )
})
