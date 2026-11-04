import { memo } from 'react'
import {
  X,
  Layers,
  ShieldAlert,
  Server,
  CheckCircle2,
  Activity,
  Radio,
  Clock,
  Terminal,
} from 'lucide-react'
import type { ArchitectureNodeData } from '../types/visualizer.types.ts'

interface NodeDetailDrawerProps {
  node: ArchitectureNodeData | null
  onClose: () => void
}

export const NodeDetailDrawer = memo(function NodeDetailDrawer({
  node,
  onClose,
}: NodeDetailDrawerProps) {
  if (!node) return null

  const specs = node.specs
  const exec = node.executionState

  const isProcessing = exec?.status === 'processing' || node.status === 'processing'
  const isCompleted = exec?.status === 'completed' || node.status === 'success'
  const isActive = exec?.status === 'active' || node.status === 'active'

  return (
    <div className="fixed inset-y-0 right-0 z-50 flex w-full max-w-md flex-col border-l border-slate-800 bg-slate-900/95 shadow-2xl backdrop-blur-2xl transition-all text-slate-100">
      {/* Header */}
      <div className="flex items-center justify-between border-b border-slate-800 p-4 bg-slate-950/80">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-500/20 text-indigo-400 border border-indigo-500/30">
            <Server className="h-5 w-5" />
          </div>
          <div>
            <h3 className="font-bold text-sm tracking-tight text-slate-100">{node.label}</h3>
            <p className="text-xs text-slate-400">{node.sublabel}</p>
          </div>
        </div>

        <button
          onClick={onClose}
          className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white transition-all"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      {/* Body Details */}
      <div className="flex-1 overflow-y-auto p-4 space-y-4 text-xs font-sans scrollbar-thin">
        {/* 1. NODE RUNTIME INSPECTOR (Primary Live Execution Data) */}
        <div className="rounded-xl border border-indigo-500/40 bg-slate-950/80 p-3.5 space-y-3 font-mono shadow-lg">
          <div className="flex items-center justify-between border-b border-slate-800 pb-2">
            <div className="flex items-center gap-1.5 text-indigo-300 font-bold text-[11px] uppercase tracking-wider">
              <Terminal className="h-3.5 w-3.5 text-indigo-400" />
              <span>Node Inspector (Live Telemetry)</span>
            </div>

            {/* Live Status Badge */}
            <span
              className={`flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wider border ${
                isProcessing
                  ? 'bg-amber-500/20 text-amber-300 border-amber-500/40'
                  : isCompleted
                    ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40'
                    : isActive
                      ? 'bg-indigo-500/20 text-indigo-300 border-indigo-500/40'
                      : 'bg-slate-800 text-slate-400 border-slate-700'
              }`}
            >
              {isProcessing ? (
                <>
                  <Radio className="h-2.5 w-2.5 animate-spin" />
                  <span>Processing</span>
                </>
              ) : isCompleted ? (
                <>
                  <CheckCircle2 className="h-2.5 w-2.5" />
                  <span>Completed</span>
                </>
              ) : isActive ? (
                <>
                  <Activity className="h-2.5 w-2.5 animate-pulse" />
                  <span>Active</span>
                </>
              ) : (
                <>
                  <span className="h-1.5 w-1.5 rounded-full bg-slate-50 dark:bg-slate-9500" />
                  <span>Idle</span>
                </>
              )}
            </span>
          </div>

          {/* Node & Duration Header */}
          <div className="space-y-1.5 text-[11px]">
            <div className="flex items-center justify-between">
              <span className="text-slate-400">Node:</span>
              <span className="font-bold text-slate-100">{exec?.nodeName || node.label}</span>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-slate-400">Operation:</span>
              <span className="font-semibold text-indigo-300 text-right">{exec?.operation || 'Awaiting Traffic'}</span>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-slate-400">Duration:</span>
              <span className="flex items-center gap-1 font-semibold text-emerald-400">
                <Clock className="h-3 w-3" />
                <span>{exec?.duration || '0ms'}</span>
              </span>
            </div>
          </div>

          {/* Input State */}
          <div className="space-y-1">
            <span className="text-[10px] text-slate-400 uppercase font-bold tracking-wider flex items-center gap-1">
              <span>Input:</span>
            </span>
            <div className="rounded-lg bg-slate-900 border border-slate-800/80 p-2 text-[10px] text-slate-300 leading-relaxed max-h-24 overflow-y-auto">
              <pre className="whitespace-pre-wrap font-mono">
                {exec?.input || 'No input currently active in pipeline.'}
              </pre>
            </div>
          </div>

          {/* Output State */}
          <div className="space-y-1">
            <span className="text-[10px] text-emerald-400 uppercase font-bold tracking-wider flex items-center gap-1">
              <span>Output:</span>
            </span>
            <div className="rounded-lg bg-slate-900 border border-emerald-500/30 p-2 text-[10px] text-emerald-200 leading-relaxed max-h-32 overflow-y-auto">
              <pre className="whitespace-pre-wrap font-mono">
                {exec?.output || 'No output produced yet.'}
              </pre>
            </div>
          </div>
        </div>

        {/* 2. Tier & Tech Status */}
        <div className="rounded-xl border border-slate-800 bg-slate-950/60 p-3.5 space-y-2.5 font-mono">
          <div className="flex items-center justify-between">
            <span className="text-slate-400">Tầng kiến trúc (Tier):</span>
            <span className="font-bold uppercase text-indigo-400">
              {node.tier}
            </span>
          </div>
          <div className="flex items-center justify-between">
            <span className="text-slate-400">Công nghệ cốt lõi:</span>
            <span className="font-medium text-slate-200 truncate max-w-[220px]">{node.tech}</span>
          </div>
          {specs?.port && (
            <div className="flex items-center justify-between">
              <span className="text-slate-400">Cổng / Giao thức mạng:</span>
              <span className="text-slate-200">{specs.port}</span>
            </div>
          )}
        </div>

        {/* 3. Bounded Context */}
        {specs?.boundedContext && (
          <div className="rounded-xl border border-slate-800 bg-slate-950/50 p-3.5 space-y-1.5">
            <div className="flex items-center gap-1.5 font-bold text-slate-200">
              <Layers className="h-4 w-4 text-indigo-400" />
              <span>Bounded Context & Trách nhiệm</span>
            </div>
            <p className="text-slate-400 leading-relaxed font-sans">
              {specs.boundedContext}
            </p>
          </div>
        )}

        {/* 4. Anti-coupling Rules */}
        {specs?.antiCouplingRule && (
          <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-3.5 space-y-1.5">
            <div className="flex items-center gap-1.5 font-bold text-amber-300">
              <ShieldAlert className="h-4 w-4" />
              <span>Ràng buộc Chống Phụ thuộc (Anti-Coupling)</span>
            </div>
            <p className="text-amber-200/90 leading-relaxed font-sans font-medium">
              {specs.antiCouplingRule}
            </p>
          </div>
        )}

        {/* 5. Technical Highlights */}
        {specs?.details && specs.details.length > 0 && (
          <div className="rounded-xl border border-slate-800 bg-slate-950/50 p-3.5 space-y-2">
            <div className="flex items-center gap-1.5 font-bold text-slate-200">
              <CheckCircle2 className="h-4 w-4 text-emerald-400" />
              <span>Đặc tính kỹ thuật chính</span>
            </div>
            <ul className="space-y-1.5 pl-1 font-sans">
              {specs.details.map((detail, idx) => (
                <li key={idx} className="flex items-start gap-2 text-slate-400">
                  <span className="text-indigo-400 mt-0.5">•</span>
                  <span>{detail}</span>
                </li>
              ))}
            </ul>
          </div>
        )}
      </div>

      {/* Footer */}
      <div className="border-t border-slate-800 p-3 bg-slate-950/80 text-center font-mono">
        <span className="text-[11px] text-slate-500 dark:text-slate-400">
          Novera Engineering Architecture Studio
        </span>
      </div>
    </div>
  )
})
