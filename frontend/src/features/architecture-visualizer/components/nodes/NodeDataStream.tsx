import { memo } from 'react'
import { CheckCircle2 } from 'lucide-react'
import type { NodeStatus, NodeExecutionData } from '../../types/visualizer.types.ts'
import { DEFAULT_NODE_IO } from './node-data-stream-defaults.ts'

// Re-export for backward compatibility with consumers importing from this file.
export { DEFAULT_NODE_IO } from './node-data-stream-defaults.ts'

interface NodeDataStreamProps {
  nodeId?: string
  status: NodeStatus
  executionState?: NodeExecutionData
  boundedContext?: string
}

export const NodeDataStream = memo(function NodeDataStream({
  nodeId,
  status,
  executionState,
}: NodeDataStreamProps) {
  const defaultIo = (nodeId && DEFAULT_NODE_IO[nodeId]) || {
    operation: 'Sẵn sàng xử lý',
    input: 'Chờ luồng dữ liệu đầu vào',
    output: 'Chờ tạo kết quả đầu ra',
  }

  const isProcessing = status === 'processing'
  const isActive = status === 'active'
  const isSuccess = status === 'success'
  const isIdle = status === 'idle'

  // Resolve operation name, input, and output
  const operation =
    (executionState?.operation && !isIdle ? executionState.operation : defaultIo.operation)
  const input =
    (executionState?.input && !isIdle ? executionState.input : defaultIo.input)
  const output =
    (executionState?.output && !isIdle ? executionState.output : defaultIo.output)
  const duration = executionState?.duration

  return (
    <div
      className={`mt-2 rounded-lg border p-2 text-xs transition-all duration-200 ${
        isProcessing
          ? 'border-indigo-500/70 bg-indigo-950/40 shadow-[0_0_12px_rgba(99,102,241,0.25)]'
          : isActive
            ? 'border-sky-500/60 bg-sky-950/30'
            : isSuccess
              ? 'border-emerald-500/60 bg-emerald-950/25'
              : 'border-slate-800/80 bg-slate-950/70'
      }`}
    >
      {/* 1. Header: Status beacon + Operation title + Duration chip */}
      <div className="flex items-center justify-between pb-1 mb-1 border-b border-slate-800/80">
        <div className="flex items-center gap-1.5 min-w-0">
          {isProcessing && (
            <>
              <span className="relative flex h-2 w-2 shrink-0">
                <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-indigo-400 opacity-75" />
                <span className="relative inline-flex rounded-full h-2 w-2 bg-indigo-500" />
              </span>
              <span className="text-[10px] font-bold text-indigo-300 truncate">
                {operation}
              </span>
            </>
          )}
          {isActive && (
            <>
              <span className="h-2 w-2 shrink-0 rounded-full bg-sky-400 animate-pulse" />
              <span className="text-[10px] font-bold text-sky-300 truncate">
                {operation}
              </span>
            </>
          )}
          {isSuccess && (
            <>
              <CheckCircle2 className="h-3 w-3 shrink-0 text-emerald-400" />
              <span className="text-[10px] font-bold text-emerald-300 truncate">
                {operation}
              </span>
            </>
          )}
          {isIdle && (
            <>
              <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-slate-600" />
              <span className="text-[10px] font-medium text-slate-400 truncate">
                {operation}
              </span>
            </>
          )}
        </div>

        {duration && !isIdle && (
          <span className="shrink-0 font-mono text-[9px] font-semibold text-emerald-400 bg-slate-900/90 px-1.5 py-0.5 rounded border border-slate-800 ml-1">
            {duration}
          </span>
        )}
      </div>

      {/* 2. Transparent Input & Output Cards in Vietnamese */}
      <div className="space-y-1 text-[11px] leading-snug">
        {/* Input */}
        <div className="flex items-start gap-1.5">
          <span className="shrink-0 mt-0.5 rounded px-1.5 py-0.2 text-[9px] font-bold uppercase tracking-wider bg-amber-500/20 text-amber-300 border border-amber-500/30">
            Vào
          </span>
          <span className="text-slate-200 font-medium break-words leading-tight">
            {input}
          </span>
        </div>

        {/* Output */}
        <div className="flex items-start gap-1.5">
          <span className="shrink-0 mt-0.5 rounded px-1.5 py-0.2 text-[9px] font-bold uppercase tracking-wider bg-emerald-500/20 text-emerald-300 border border-emerald-500/30">
            Ra
          </span>
          <span className="text-emerald-300 font-semibold break-words leading-tight">
            {output}
          </span>
        </div>
      </div>
    </div>
  )
})
