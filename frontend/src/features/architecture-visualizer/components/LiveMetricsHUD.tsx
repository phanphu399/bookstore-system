import { memo, useState } from 'react'
import { Activity, ChevronDown, ChevronUp, Cpu, Gauge, Zap, Database, Layers } from 'lucide-react'
import type { ProductionMetrics, ExecutionStep } from '../types/visualizer.types.ts'

interface LiveMetricsHUDProps {
  metrics: ProductionMetrics
  currentStep?: ExecutionStep
  currentStepIndex: number
  totalSteps: number
}

export const LiveMetricsHUD = memo(function LiveMetricsHUD({
  metrics,
  currentStep,
  currentStepIndex,
  totalSteps,
}: LiveMetricsHUDProps) {
  // Default to collapsed for a clean, distraction-free view
  const [expanded, setExpanded] = useState(false)

  // Calculate dynamic metrics revealed by the simulation's current progress
  const progressRatio = totalSteps > 0 ? (currentStepIndex + 1) / totalSteps : 1
  const isFinished = currentStepIndex >= totalSteps - 1

  // Dynamic progressive total latency
  const currentTotalLatency = isFinished
    ? metrics.totalLatencyMs
    : Math.round(metrics.totalLatencyMs * Math.min(1, Math.max(0.15, progressRatio)))

  // Breakdown visibility based on current category or visited steps
  const showRequest = currentStepIndex >= 0
  const showEmbedding = currentStepIndex >= 2 || metrics.breakdown.embeddingMs === 0
  const showVectorSearch = currentStepIndex >= 3 || metrics.breakdown.vectorSearchMs === 0
  const showLlm = currentStepIndex >= 5 || metrics.breakdown.llmMs === 0

  const displayTokens = showLlm ? metrics.tokens : Math.round(metrics.tokens * 0.3)
  const displayCandidates = showVectorSearch ? metrics.candidates : '--'
  const displayDim = metrics.vectorDimension > 0 ? `${metrics.vectorDimension}d` : 'N/A'

  return (
    <div className="absolute top-3.5 left-3.5 z-20 transition-all font-mono">
      {/* Sleek Minimalist Trigger Pill */}
      <button
        onClick={() => setExpanded(!expanded)}
        className="flex items-center gap-2 rounded-lg border border-slate-700/80 bg-slate-900/90 hover:bg-slate-800/90 px-2.5 py-1.5 shadow-lg backdrop-blur-xl transition-all text-xs text-slate-200 cursor-pointer group"
        title="Bấm để xem chi tiết Live Metrics"
      >
        <span className="relative flex h-2 w-2 shrink-0">
          <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-emerald-400 opacity-75" />
          <span className="relative inline-flex rounded-full h-2 w-2 bg-emerald-500" />
        </span>
        <span className="font-bold text-[10px] text-slate-300 uppercase tracking-wider">
          METRICS:
        </span>
        <span className="text-emerald-400 font-bold text-[11px]">
          {currentTotalLatency}ms
        </span>
        <span className="text-slate-600 dark:text-slate-400 hidden sm:inline">•</span>
        <span className="text-indigo-300 text-[10px] hidden sm:inline">
          {displayTokens > 0 ? `${displayTokens} tok` : '--'}
        </span>
        <span className="text-slate-600 dark:text-slate-400 hidden md:inline">•</span>
        <span className="text-teal-300 text-[10px] hidden md:inline">
          {displayDim}
        </span>
        {expanded ? (
          <ChevronUp className="h-3 w-3 text-slate-400 ml-0.5" />
        ) : (
          <ChevronDown className="h-3 w-3 text-slate-400 ml-0.5 group-hover:text-slate-200" />
        )}
      </button>

      {/* Expanded Breakdown Popover Panel */}
      {expanded && (
        <div className="mt-1.5 w-[250px] sm:w-[270px] rounded-xl border border-slate-700/80 bg-slate-900/95 shadow-2xl backdrop-blur-2xl p-3 space-y-2.5 animate-in fade-in zoom-in-95 duration-150">
          {/* Main 4 Primary Metrics Grid */}
          <div className="grid grid-cols-2 gap-2 text-[10px]">
            {/* Total Latency */}
            <div className="rounded-lg bg-slate-950/70 border border-slate-800 p-2">
              <span className="text-slate-400 block text-[9px] uppercase tracking-wider">Total Latency</span>
              <div className="flex items-baseline gap-1 mt-0.5">
                <span className="text-sm font-bold text-emerald-400 font-mono">
                  {currentTotalLatency}
                </span>
                <span className="text-[10px] text-slate-500 dark:text-slate-400">ms</span>
              </div>
            </div>

            {/* Tokens */}
            <div className="rounded-lg bg-slate-950/70 border border-slate-800 p-2">
              <span className="text-slate-400 block text-[9px] uppercase tracking-wider">Tokens</span>
              <div className="flex items-baseline gap-1 mt-0.5">
                <span className="text-sm font-bold text-indigo-400 font-mono">
                  {displayTokens > 0 ? displayTokens : '--'}
                </span>
                <span className="text-[10px] text-slate-500 dark:text-slate-400">tok</span>
              </div>
            </div>

            {/* Vector Dimension */}
            <div className="rounded-lg bg-slate-950/70 border border-slate-800 p-2">
              <span className="text-slate-400 block text-[9px] uppercase tracking-wider">Vector Dim</span>
              <div className="flex items-baseline gap-1 mt-0.5">
                <span className="text-sm font-bold text-teal-400 font-mono">
                  {metrics.vectorDimension > 0 ? metrics.vectorDimension : 'N/A'}
                </span>
                <span className="text-[10px] text-slate-500 dark:text-slate-400">dims</span>
              </div>
            </div>

            {/* Candidates */}
            <div className="rounded-lg bg-slate-950/70 border border-slate-800 p-2">
              <span className="text-slate-400 block text-[9px] uppercase tracking-wider">Candidates</span>
              <div className="flex items-baseline gap-1 mt-0.5">
                <span className="text-sm font-bold text-amber-400 font-mono">
                  {displayCandidates}
                </span>
                <span className="text-[10px] text-slate-500 dark:text-slate-400">items</span>
              </div>
            </div>
          </div>

          {/* Latency Breakdown Tree */}
          <div className="rounded-lg bg-slate-950/60 border border-slate-800/80 p-2 text-[10px] space-y-1.5">
            <div className="flex items-center justify-between text-slate-400 text-[9px] uppercase tracking-wider font-bold border-b border-slate-800/60 pb-1">
              <span>Subsystem Breakdown</span>
              <Gauge className="h-3 w-3 text-slate-500 dark:text-slate-400" />
            </div>

            {/* Request */}
            <div className="flex items-center justify-between">
              <span className="flex items-center gap-1.5 text-slate-300">
                <Activity className="h-2.5 w-2.5 text-sky-400" />
                <span>Request:</span>
              </span>
              <span className="font-semibold text-slate-200">
                {showRequest ? `${metrics.breakdown.requestMs}ms` : '--'}
              </span>
            </div>

            {/* Embedding */}
            {metrics.breakdown.embeddingMs > 0 && (
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-1.5 text-slate-300">
                  <Zap className="h-2.5 w-2.5 text-teal-400" />
                  <span>Embedding:</span>
                </span>
                <span className={`font-semibold ${showEmbedding ? 'text-teal-300' : 'text-slate-500 dark:text-slate-400'}`}>
                  {showEmbedding ? `${metrics.breakdown.embeddingMs}ms` : '--'}
                </span>
              </div>
            )}

            {/* Vector Search */}
            {metrics.breakdown.vectorSearchMs > 0 && (
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-1.5 text-slate-300">
                  <Layers className="h-2.5 w-2.5 text-amber-400" />
                  <span>Vector Search:</span>
                </span>
                <span className={`font-semibold ${showVectorSearch ? 'text-amber-300' : 'text-slate-500 dark:text-slate-400'}`}>
                  {showVectorSearch ? `${metrics.breakdown.vectorSearchMs}ms` : '--'}
                </span>
              </div>
            )}

            {/* LLM */}
            {metrics.breakdown.llmMs > 0 && (
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-1.5 text-slate-300">
                  <Cpu className="h-2.5 w-2.5 text-fuchsia-400" />
                  <span>LLM:</span>
                </span>
                <span className={`font-semibold ${showLlm ? 'text-fuchsia-300' : 'text-slate-500 dark:text-slate-400'}`}>
                  {showLlm ? `${metrics.breakdown.llmMs}ms` : '--'}
                </span>
              </div>
            )}

            {/* Database */}
            {metrics.breakdown.databaseMs !== undefined && metrics.breakdown.databaseMs > 0 && (
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-1.5 text-slate-300">
                  <Database className="h-2.5 w-2.5 text-emerald-400" />
                  <span>Database:</span>
                </span>
                <span className="font-semibold text-emerald-300">
                  {metrics.breakdown.databaseMs}ms
                </span>
              </div>
            )}
          </div>

          {currentStep && (
            <div className="flex items-center justify-between text-[9px] text-slate-400 border-t border-slate-800/80 pt-1">
              <span>Trace: <strong className="text-slate-300">{currentStep.packet.requestId || 'req_prod'}</strong></span>
              <span className="text-indigo-300 font-bold">{currentStep.packet.latency || '0ms'}</span>
            </div>
          )}
        </div>
      )}
    </div>
  )
})
