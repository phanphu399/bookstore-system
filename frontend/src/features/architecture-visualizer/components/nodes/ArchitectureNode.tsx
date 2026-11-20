import { memo } from 'react'
import { Handle, Position, type NodeProps } from '@xyflow/react'
import {
  Boxes,
  Bot,
  Cpu,
  Shield,
  Server,
} from 'lucide-react'
import { motion } from 'framer-motion'
import type { ArchitectureNodeData } from '../../types/visualizer.types.ts'
import { NODE_PACKET_THEMES, DEFAULT_NODE_THEME } from '../../constants/packet-themes.ts'
import { NodeDataStream } from './NodeDataStream.tsx'

const ICON_MAP: Record<string, typeof Boxes> = {
  Boxes,
  Bot,
  Cpu,
  Shield,
}

export const ArchitectureNode = memo(function ArchitectureNode({
  data,
  selected,
}: NodeProps & { data: ArchitectureNodeData }) {
  const IconComponent = ICON_MAP[data.iconName] || Boxes
  const isProcessing = data.status === 'processing'
  const isActive = data.status === 'active' || isProcessing
  const isSuccess = data.status === 'success'
  const theme = (data.activePacketType && NODE_PACKET_THEMES[data.activePacketType]) || DEFAULT_NODE_THEME

  return (
    <div
      className={`group relative w-[285px] rounded-xl border transition-all duration-300 backdrop-blur-xl ${
        isProcessing
          ? `${theme.border} bg-slate-900/95 text-slate-100 ${theme.glow} scale-[1.01]`
          : isActive
            ? `${theme.border.replace('/80', '/60')} bg-slate-900/90 text-slate-100 shadow-[0_4px_16px_rgba(0,0,0,0.5)]`
            : isSuccess
              ? 'border-emerald-500/60 bg-slate-900/90 text-slate-100 shadow-[0_2px_16px_rgba(16,185,129,0.18)] ring-1 ring-emerald-500/30'
              : 'border-slate-800 bg-slate-900/80 text-slate-300 hover:border-slate-700'
      } ${selected ? 'ring-1 ring-indigo-400 ring-offset-2 ring-offset-slate-950' : ''}`}
    >
      {/* Dynamic Top Rim when Active */}
      {(isActive || isProcessing) && (
        <div className={`absolute inset-x-0 top-0 h-[1.5px] rounded-t-xl bg-gradient-to-r from-transparent ${theme.rim} to-transparent`} />
      )}

      {/* Dynamic Scanning Beam when Processing */}
      {isProcessing && (
        <motion.div
          initial={{ x: '-100%' }}
          animate={{ x: '100%' }}
          transition={{ repeat: Infinity, duration: 2.4, ease: 'linear' }}
          className={`pointer-events-none absolute inset-0 z-0 bg-gradient-to-r from-transparent ${theme.beam} to-transparent rounded-xl`}
        />
      )}

      {/* Connection Handles */}
      <Handle
        type="target"
        position={Position.Left}
        className={`!h-3 !w-3 !rounded-full !border-2 !border-slate-950 transition-transform group-hover:scale-125 ${
          isActive ? theme.handle : '!bg-slate-50 dark:bg-slate-9500'
        }`}
      />
      <Handle
        type="source"
        position={Position.Right}
        className={`!h-3 !w-3 !rounded-full !border-2 !border-slate-950 transition-transform group-hover:scale-125 ${
          isActive ? theme.handle : '!bg-slate-50 dark:bg-slate-9500'
        }`}
      />
      <Handle
        type="target"
        position={Position.Top}
        id="top-target"
        className="!h-2 !w-2 !rounded-full !border !border-slate-950 !bg-slate-50 dark:bg-slate-9500 opacity-40"
      />
      <Handle
        type="source"
        position={Position.Bottom}
        id="bottom-source"
        className="!h-2 !w-2 !rounded-full !border !border-slate-950 !bg-slate-50 dark:bg-slate-9500 opacity-40"
      />

      {/* Main Node Chassis Content */}
      <div className="relative z-10 p-3">
        {/* Header: Icon + Titles + Tier Badge */}
        <div className="flex items-start justify-between gap-2.5">
          <div className="flex items-center gap-2.5">
            <div
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border transition-all ${
                isActive || isProcessing
                  ? theme.iconBox
                  : 'border-slate-700/70 bg-slate-800/80 text-slate-400 group-hover:text-slate-200'
              }`}
            >
              <IconComponent className="h-4.5 w-4.5" />
            </div>
            <div>
              <div className="flex items-center gap-1.5">
                <span className="font-semibold text-sm tracking-tight text-slate-100">
                  {data.label}
                </span>
              </div>
              <p className="text-[11px] text-slate-400 line-clamp-1">{data.sublabel}</p>
            </div>
          </div>

          {/* Tier Capsule */}
          <span className="shrink-0 rounded px-2 py-0.5 text-[9px] font-mono font-medium uppercase tracking-wider border border-slate-700/70 bg-slate-800/90 text-slate-400">
            {data.badge || data.tier}
          </span>
        </div>

        {/* Micro-Telemetry Specs Chips */}
        <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
          {data.specs?.port && (
            <span className="flex items-center gap-1 rounded bg-slate-800/80 px-1.5 py-0.5 font-mono text-[9px] text-slate-300 border border-slate-700/50">
              <Server className="h-2.5 w-2.5 text-slate-400" />
              <span>{data.specs.port.split(' ')[0]}</span>
            </span>
          )}
          <span className="rounded bg-slate-800/60 px-1.5 py-0.5 font-mono text-[9px] text-slate-400 border border-slate-700/40 truncate max-w-[190px]">
            {data.tech.split('•')[0].trim()}
          </span>
        </div>

        {/* Live Data Simulation Stream */}
        <NodeDataStream
          nodeId={data.id}
          status={data.status}
          executionState={data.executionState}
          boundedContext={data.specs?.boundedContext}
        />
      </div>
    </div>
  )
})
