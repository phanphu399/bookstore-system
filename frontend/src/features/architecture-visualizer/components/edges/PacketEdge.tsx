import { memo } from 'react'
import {
  BaseEdge,
  EdgeLabelRenderer,
  getBezierPath,
  type EdgeProps,
} from '@xyflow/react'
import type { PacketType } from '../../types/visualizer.types.ts'

export interface PacketEdgeData extends Record<string, unknown> {
  isActive?: boolean
  isTravelled?: boolean
  packetLabel?: string
  packetType?: PacketType
  protocol?: string
  payloadSnippet?: string
  durationSec?: number
  requestId?: string
  dataType?: string
  latency?: string
  status?: string
  size?: string
  flowData?: string
}

import { PACKET_COLORS } from '../../constants/packet-themes.ts'

export const PacketEdge = memo(function PacketEdge({
  id,
  sourceX,
  sourceY,
  targetX,
  targetY,
  sourcePosition,
  targetPosition,
  style = {},
  data,
}: EdgeProps) {
  const [edgePath, labelX, labelY] = getBezierPath({
    sourceX,
    sourceY,
    sourcePosition,
    targetX,
    targetY,
    targetPosition,
  })

  const edgeData = (data as PacketEdgeData | undefined) || {}
  const isActive = Boolean(edgeData.isActive)
  const isTravelled = Boolean(edgeData.isTravelled)
  const packetType = edgeData.packetType || 'http'
  const colors = PACKET_COLORS[packetType] || PACKET_COLORS.http
  const duration = edgeData.durationSec || 1.4

  const markerId = `packet-arrow-${id}`
  const arrowColor = isActive ? colors.stroke : isTravelled ? '#64748b' : '#334155'
  const baseStroke = isActive ? colors.stroke : isTravelled ? '#475569' : '#1e293b'
  const baseOpacity = isActive ? 1 : isTravelled ? 0.6 : 0.3

  return (
    <>
      {/* Background glow when edge is active */}
      {isActive && (
        <path
          d={edgePath}
          fill="none"
          stroke={colors.glow}
          strokeWidth={8}
          strokeLinecap="round"
          className="transition-all duration-300"
        />
      )}

      {/* Main Base Edge */}
      <BaseEdge
        id={id}
        path={edgePath}
        markerEnd={`url(#${markerId})`}
        style={{
          ...style,
          stroke: baseStroke,
          strokeWidth: isActive ? 2.5 : isTravelled ? 2 : 1.25,
          strokeDasharray: isActive ? '7 5' : isTravelled ? '1 0' : '3 5',
          opacity: baseOpacity,
          transition: 'stroke 0.3s ease, stroke-width 0.3s ease, opacity 0.3s ease',
        }}
      />

      {/* Direction arrows - single marker definition per edge */}
      <defs>
        <marker
          id={markerId}
          viewBox="0 0 10 10"
          refX="8.5"
          refY="5"
          markerWidth="5.5"
          markerHeight="5.5"
          orient="auto-start-reverse"
        >
          <path d="M 0 0 L 10 5 L 0 10 z" fill={arrowColor} />
        </marker>
      </defs>

      {/* Moving SVG Packet Particles when Active (continuous glowing laser stream) */}
      {isActive && (
        <g>
          {/* Ambient wide glow aura */}
          <circle r="12" fill={colors.glow} opacity="0.6">
            <animateMotion
              dur={`${duration}s`}
              repeatCount="indefinite"
              path={edgePath}
              rotate="auto"
            />
          </circle>

          {/* Pulsing halo */}
          <circle r="7.5" fill={colors.stroke} opacity="0.8">
            <animateMotion
              dur={`${duration}s`}
              repeatCount="indefinite"
              path={edgePath}
              rotate="auto"
            />
          </circle>

          {/* Solid core packet */}
          <circle r="5" fill={colors.fill} stroke="#ffffff" strokeWidth="1.5">
            <animateMotion
              dur={`${duration}s`}
              repeatCount="indefinite"
              path={edgePath}
              rotate="auto"
            />
          </circle>

          {/* Trailing comet particle 1 */}
          <circle r="3.5" fill={colors.fill} opacity="0.75" stroke="#ffffff" strokeWidth="1">
            <animateMotion
              dur={`${duration}s`}
              begin="0.22s"
              repeatCount="indefinite"
              path={edgePath}
              rotate="auto"
            />
          </circle>

          {/* Trailing comet particle 2 */}
          <circle r="2.5" fill={colors.fill} opacity="0.5">
            <animateMotion
              dur={`${duration}s`}
              begin="0.45s"
              repeatCount="indefinite"
              path={edgePath}
              rotate="auto"
            />
          </circle>
        </g>
      )}

      {/* Streamlined Live Data In-Flight Capsule */}
      {isActive && (edgeData.flowData || edgeData.payloadSnippet || edgeData.packetLabel) && (
        <EdgeLabelRenderer>
          <div
            style={{
              position: 'absolute',
              transform: `translate(-50%, ${sourceX > targetX ? 14 : -30}px) translate(${labelX}px,${labelY}px)`,
              pointerEvents: 'none',
            }}
            className="nodrag nopan z-30 flex items-center pointer-events-none animate-in fade-in zoom-in-95 duration-200"
          >
            <div
              className="flex items-center gap-2 rounded-full border px-3 py-1 font-mono text-[11px] shadow-[0_4px_24px_rgba(0,0,0,0.85)] backdrop-blur-xl whitespace-nowrap transition-all select-none"
              style={{
                borderColor: colors.stroke,
                backgroundColor: colors.bg,
                color: colors.text,
              }}
            >
              <span className="relative flex h-2 w-2 shrink-0">
                <span
                  className="animate-ping absolute inline-flex h-full w-full rounded-full opacity-75"
                  style={{ backgroundColor: colors.fill }}
                />
                <span
                  className="relative inline-flex rounded-full h-2 w-2"
                  style={{ backgroundColor: colors.fill }}
                />
              </span>

              <span className="font-bold text-slate-100 tracking-tight">
                {edgeData.flowData || edgeData.payloadSnippet || edgeData.packetLabel}
              </span>

              {edgeData.latency && (
                <span className="rounded-full bg-slate-950/80 px-1.5 py-0.2 text-[9px] text-emerald-400 font-bold border border-emerald-500/30">
                  {edgeData.latency}
                </span>
              )}
            </div>
          </div>
        </EdgeLabelRenderer>
      )}
    </>
  )
})
