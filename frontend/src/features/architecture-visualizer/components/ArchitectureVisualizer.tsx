import { useCallback, useEffect, useRef, useState, useMemo } from 'react'
import {
  ReactFlow,
  Background,
  Controls,
  BackgroundVariant,
  type NodeTypes,
  type EdgeTypes,
  type NodeMouseHandler,
} from '@xyflow/react'
import '@xyflow/react/dist/style.css'
import { motion, AnimatePresence } from 'framer-motion'

import { ArchitectureNode } from './nodes/ArchitectureNode.tsx'
import { DatabaseNode } from './nodes/DatabaseNode.tsx'
import { ClientNode } from './nodes/ClientNode.tsx'
import { AiModelNode } from './nodes/AiModelNode.tsx'
import { PacketEdge } from './edges/PacketEdge.tsx'
import { FlowControls } from './FlowControls.tsx'
import { ScenarioSelector } from './ScenarioSelector.tsx'
import { StepInspector } from './StepInspector.tsx'
import { NodeDetailDrawer } from './NodeDetailDrawer.tsx'
import { ArchitectureLegend } from './ArchitectureLegend.tsx'
import { CanvasExecutionTimeline } from './CanvasExecutionTimeline.tsx'
import { useSimulationRunner } from '../hooks/useSimulationRunner.ts'
import {
  Maximize2,
  Minimize2,
  ArrowRight,
  Sparkles,
  ChevronDown,
  ChevronUp,
  Terminal,
  Crosshair,
  Scan,
} from 'lucide-react'

const nodeTypes: NodeTypes = {
  architectureNode: ArchitectureNode,
  databaseNode: DatabaseNode,
  clientNode: ClientNode,
  aiModelNode: AiModelNode,
}

const edgeTypes: EdgeTypes = {
  packetEdge: PacketEdge,
}

export function ArchitectureVisualizer() {
  const {
    scenario,
    currentStep,
    currentStepIndex,
    totalSteps,
    state,
    speed,
    logs,
    nodes,
    edges,
    selectedNode,
    play,
    pause,
    reset,
    nextStep,
    prevStep,
    goToStep,
    setSpeed,
    selectScenario,
    setSelectedNodeId,
  } = useSimulationRunner()

  const [isFullscreen, setIsFullscreen] = useState(false)
  const [showStoryDetails, setShowStoryDetails] = useState(false)
  const [showInspectorInFullscreen, setShowInspectorInFullscreen] = useState(false)
  const [isMobile, setIsMobile] = useState(() => (typeof window !== 'undefined' ? window.innerWidth < 768 : false))
  const [followStep, setFollowStep] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const flowInstanceRef = useRef<any>(null)

  // React Flow initialization handler: auto-fit to any screen width
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const onInit = useCallback((instance: any) => {
    flowInstanceRef.current = instance
    instance.fitView({ padding: isMobile ? 0.05 : 0.12 })
  }, [isMobile])

  // Auto re-fit when scenario changes
  useEffect(() => {
    if (!followStep) {
      flowInstanceRef.current?.fitView({ padding: isMobile ? 0.05 : 0.12, duration: 350 })
    }
  }, [scenario.id, isMobile, followStep])

  // Auto-follow active node when followStep is active
  useEffect(() => {
    if (!followStep || !currentStep || !flowInstanceRef.current) return
    const targetNode = nodes.find((n) => n.id === currentStep.targetNodeId)
    if (targetNode) {
      flowInstanceRef.current.setCenter(
        targetNode.position.x + 140,
        targetNode.position.y + 90,
        { duration: 400, zoom: isMobile ? 0.85 : 0.95 }
      )
    }
  }, [currentStep, followStep, isMobile, nodes])

  // Sync with native fullscreen changes (ESC key support)
  useEffect(() => {
    const handleFullscreenChange = () => {
      const active = !!document.fullscreenElement
      setIsFullscreen(active)
      setTimeout(() => {
        flowInstanceRef.current?.fitView({ padding: isMobile ? 0.05 : 0.12, duration: 250 })
      }, 100)
    }

    document.addEventListener('fullscreenchange', handleFullscreenChange)
    return () => document.removeEventListener('fullscreenchange', handleFullscreenChange)
  }, [isMobile])

  // Auto re-fit on window resize or orientation change + track isMobile
  useEffect(() => {
    const handleResize = () => {
      const mobile = window.innerWidth < 768
      setIsMobile(mobile)
      if (!followStep) {
        flowInstanceRef.current?.fitView({ padding: mobile ? 0.05 : 0.12 })
      }
    }
    window.addEventListener('resize', handleResize)
    return () => window.removeEventListener('resize', handleResize)
  }, [followStep])

  // Keyboard shortcut: Space for Play/Pause
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (['INPUT', 'TEXTAREA'].includes((e.target as HTMLElement)?.tagName)) return
      if (e.code === 'Space') {
        e.preventDefault()
        if (state === 'running') {
          pause()
        } else {
          play()
        }
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [state, play, pause])

  // Toggle fullscreen mode
  const toggleFullscreen = useCallback(() => {
    if (!containerRef.current) return
    if (!document.fullscreenElement) {
      containerRef.current
        .requestFullscreen()
        .then(() => {
          setIsFullscreen(true)
          setTimeout(() => flowInstanceRef.current?.fitView({ padding: 0.12, duration: 300 }), 150)
        })
        .catch(() => {})
    } else {
      document
        .exitFullscreen()
        .then(() => {
          setIsFullscreen(false)
          setTimeout(() => flowInstanceRef.current?.fitView({ padding: 0.12, duration: 300 }), 150)
        })
        .catch(() => {})
    }
  }, [])

  // Node click handler
  const onNodeClick: NodeMouseHandler = useCallback(
    (_, node) => {
      setSelectedNodeId(node.id)
    },
    [setSelectedNodeId]
  )

  const onPaneClick = useCallback(() => {
    setSelectedNodeId(null)
  }, [setSelectedNodeId])

  // Dynamic latency indicator
  const latencyDisplay = useMemo(() => {
    if (!currentStep) return '0ms'
    switch (currentStep.category) {
      case 'ai':
        return '~680ms TTFT'
      case 'database':
        return '~14ms Lock Acq'
      case 'security':
        return '~3ms JJWT'
      case 'compute':
        return '~8ms In-Memory'
      default:
        return '~28ms RTT'
    }
  }, [currentStep])

  const progressPercent = useMemo(() => {
    if (totalSteps <= 0) return 0
    return Math.round(((currentStepIndex + 1) / totalSteps) * 100)
  }, [currentStepIndex, totalSteps])

  return (
    <div
      ref={containerRef}
      className={`relative flex flex-col bg-transparent text-slate-100 transition-all select-none ${
        isFullscreen
          ? 'fixed inset-0 z-50 h-screen w-screen p-3 sm:p-4 bg-[#05070e] overflow-hidden flex flex-col'
          : 'w-full space-y-3.5'
      }`}
    >
      {/* 1. Unified Command Header: Scenarios + Controls in 1 Sleek Bar */}
      <div className="flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-2.5 rounded-xl border border-slate-800/80 bg-slate-900/85 p-2 sm:px-3.5 sm:py-2 shadow-xl backdrop-blur-xl shrink-0">
        {/* Left: Scenarios Selector Pills */}
        <div className="flex items-center gap-2 overflow-x-auto scrollbar-none pb-1 lg:pb-0">
          <ScenarioSelector
            selectedId={scenario.id}
            onSelect={selectScenario}
          />
        </div>

        {/* Right: Compact Player Controls & Fullscreen */}
        <div className="flex flex-wrap sm:flex-nowrap items-center justify-between lg:justify-end gap-2 shrink-0">
          <FlowControls
            state={state}
            currentStepIndex={currentStepIndex}
            totalSteps={totalSteps}
            speed={speed}
            onPlay={play}
            onPause={pause}
            onReset={reset}
            onNext={nextStep}
            onPrev={prevStep}
            onSetSpeed={setSpeed}
          />

          <div className="flex items-center gap-1.5 shrink-0 ml-auto sm:ml-0">
            {isFullscreen && (
              <button
                onClick={() => setShowInspectorInFullscreen(!showInspectorInFullscreen)}
                className={`flex items-center gap-1.5 rounded-xl border px-2.5 py-2 text-xs font-semibold transition-all shadow-sm cursor-pointer ${
                  showInspectorInFullscreen
                    ? 'border-indigo-500 bg-indigo-600/30 text-indigo-300'
                    : 'border-slate-700/80 bg-slate-800/90 text-slate-300 hover:text-white'
                }`}
                title="Bật/tắt thanh Inspector xem Payload & Logs"
              >
                <Terminal className="h-3.5 w-3.5 text-indigo-400" />
                <span className="hidden sm:inline">Inspector</span>
              </button>
            )}

            <button
              onClick={toggleFullscreen}
              className="flex items-center gap-1.5 rounded-xl border border-slate-700/80 bg-slate-800/90 px-2.5 py-2 text-xs font-semibold text-slate-200 hover:bg-slate-700 hover:text-white transition-all shadow-sm cursor-pointer"
              title={isFullscreen ? 'Thu nhỏ (ESC)' : 'Toàn màn hình presentation'}
            >
              {isFullscreen ? (
                <Minimize2 className="h-3.5 w-3.5 text-indigo-400" />
              ) : (
                <Maximize2 className="h-3.5 w-3.5 text-indigo-400" />
              )}
            </button>
          </div>
        </div>
      </div>

      {/* 2. Streamlined Real-time Context Strip (Single 1-Line Row) */}
      <div className="shrink-0 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-800/80 bg-slate-950/70 px-3.5 py-1.5 font-mono text-xs shadow-sm">
        {/* Left: Query & Intent */}
        <div className="flex items-center gap-2 min-w-0">
          <span className="rounded bg-indigo-500/20 px-2 py-0.5 text-[9px] font-bold text-indigo-300 border border-indigo-500/30 uppercase tracking-wider shrink-0">
            QUERY
          </span>
          <span className="text-amber-300 font-semibold truncate max-w-[280px] sm:max-w-none">
            "{scenario.userRequest.query}"
          </span>
          <span className="text-slate-600 dark:text-slate-400 hidden md:inline">•</span>
          <span className="text-slate-400 text-[10px] hidden md:inline">
            Trace: <strong className="text-slate-300">{scenario.userRequest.requestId}</strong>
          </span>
        </div>

        {/* Center / Right: Step Flow Indicator */}
        {currentStep && (
          <div className="flex items-center gap-2 text-[11px] shrink-0 font-medium">
            <span className="rounded bg-slate-800/90 px-2 py-0.5 text-[10px] text-indigo-300 font-bold border border-slate-700/60">
              BƯỚC {currentStep.stepNumber}/{totalSteps}
            </span>
            <div className="flex items-center gap-1 text-slate-300">
              <span className="text-slate-200 font-bold">{currentStep.sourceNodeId}</span>
              <ArrowRight className="h-3 w-3 text-slate-500 dark:text-slate-400" />
              <span className="text-indigo-300 font-bold">{currentStep.targetNodeId}</span>
            </div>
            <span className="text-slate-500 dark:text-slate-400 hidden lg:inline">•</span>
            <span className="text-emerald-400 text-[10px] hidden lg:inline">
              {currentStep.packet.latency || latencyDisplay}
            </span>
          </div>
        )}

        {/* Optional Toggle for Real-world Story */}
        {scenario.realWorldStory && (
          <button
            onClick={() => setShowStoryDetails(!showStoryDetails)}
            className="flex items-center gap-1 text-[10px] font-sans text-slate-400 hover:text-slate-200 ml-auto lg:ml-0 transition-colors cursor-pointer"
            title="Bật/tắt bối cảnh chi tiết"
          >
            <Sparkles className="h-3 w-3 text-indigo-400" />
            <span className="hidden sm:inline">Bối cảnh</span>
            {showStoryDetails ? <ChevronUp className="h-3 w-3" /> : <ChevronDown className="h-3 w-3" />}
          </button>
        )}
      </div>

      {/* Optional Collapsible Story Drawer (Only appears when user explicitly clicks "Bối cảnh") */}
      {showStoryDetails && scenario.realWorldStory && (
        <div className="shrink-0 rounded-xl border border-indigo-500/30 bg-slate-900/90 p-3 text-xs text-slate-300 leading-relaxed shadow-lg backdrop-blur-md animate-in fade-in duration-200">
          <div className="flex items-start gap-2">
            <Sparkles className="h-4 w-4 text-indigo-400 shrink-0 mt-0.5" />
            <p>{scenario.realWorldStory}</p>
          </div>
        </div>
      )}

      {/* 7. MAIN INTERACTIVE REACT FLOW CANVAS */}
      <div
        className={`relative w-full rounded-2xl border border-slate-800/80 bg-[#070a12] shadow-2xl overflow-hidden transition-all ${
          isFullscreen ? 'flex-1 min-h-0' : 'h-[520px] sm:h-[620px] lg:h-[720px]'
        }`}
      >
        {/* Top Glowing Progress Bar */}
        <div className="absolute top-0 inset-x-0 h-[2.5px] bg-slate-800/60 z-20">
          <div
            className="h-full bg-indigo-500 shadow-[0_0_10px_#6366f1] transition-all duration-500"
            style={{ width: `${progressPercent}%` }}
          />
        </div>

        {/* Ambient Radial Spotlight */}
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_75%_75%_at_50%_40%,rgba(99,102,241,0.07),rgba(0,0,0,0))] z-0" />

        <ReactFlow
          nodes={nodes}
          edges={edges}
          nodeTypes={nodeTypes}
          edgeTypes={edgeTypes}
          onInit={onInit}
          onNodeClick={onNodeClick}
          onPaneClick={onPaneClick}
          fitView
          fitViewOptions={{ padding: isMobile ? 0.05 : 0.12 }}
          minZoom={0.06}
          maxZoom={2.0}
          nodesDraggable={!isMobile}
          nodesConnectable={false}
          elementsSelectable={true}
          panOnDrag={true}
          zoomOnPinch={true}
          zoomOnScroll={false}
          preventScrolling={false}
          className="react-flow-visualizer relative z-10"
        >
          <Background
            variant={BackgroundVariant.Dots}
            gap={28}
            size={1.5}
            color="#334155"
            className="opacity-25"
          />
          <Controls
            position="bottom-right"
            showInteractive={false}
            className="!rounded-xl !border !border-slate-800 !bg-slate-900/90 !text-slate-200 !shadow-2xl !backdrop-blur-xl"
          />
        </ReactFlow>

        {/* 1. Floating Realtime Execution Timeline in Canvas (Bottom-Left 28px Ticker) */}
        <CanvasExecutionTimeline
          steps={scenario.steps}
          currentStepIndex={currentStepIndex}
          onStepClick={goToStep}
        />

        {/* 2. Floating Quick View & Tracking Controls on Canvas (Top-Right) */}
        <div className="absolute top-3 right-3 z-20 flex items-center gap-1.5">
          <button
            onClick={() => {
              const nextFollow = !followStep
              setFollowStep(nextFollow)
              if (nextFollow && currentStep) {
                const targetNode = nodes.find((n) => n.id === currentStep.targetNodeId)
                if (targetNode) {
                  flowInstanceRef.current?.setCenter(
                    targetNode.position.x + 140,
                    targetNode.position.y + 90,
                    { duration: 400, zoom: isMobile ? 0.85 : 0.95 }
                  )
                }
              }
            }}
            className={`flex items-center gap-1 rounded-lg border px-2 py-1 text-[11px] font-medium backdrop-blur-md transition-all cursor-pointer shadow-md ${
              followStep
                ? 'border-indigo-500/70 bg-indigo-600/30 text-indigo-200'
                : 'border-slate-700/80 bg-slate-900/85 text-slate-400 hover:text-slate-200'
            }`}
            title={followStep ? 'Đang bám sát node đang chạy. Bấm để tắt' : 'Bấm để tự động camera bám sát node đang chạy'}
          >
            <Crosshair className="h-3 w-3 text-indigo-400" />
            <span>{followStep ? 'Bám sát: Bật' : 'Bám sát'}</span>
          </button>

          <button
            onClick={() => {
              setFollowStep(false)
              flowInstanceRef.current?.fitView({ padding: isMobile ? 0.05 : 0.12, duration: 400 })
            }}
            className="flex items-center gap-1 rounded-lg border border-slate-700/80 bg-slate-900/85 hover:bg-slate-800/90 px-2 py-1 text-[11px] font-medium text-slate-300 backdrop-blur-md transition-all cursor-pointer shadow-md"
            title="Thu nhỏ toàn cảnh xem tất cả các node"
          >
            <Scan className="h-3 w-3 text-indigo-400" />
            <span>Toàn cảnh</span>
          </button>
        </div>
      </div>

      {/* 8. Fullscreen Inspector Overlay or Regular Bottom Inspector */}
      {isFullscreen ? (
        <AnimatePresence>
          {showInspectorInFullscreen && (
            <motion.div
              initial={{ opacity: 0, y: 30 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: 30 }}
              className="absolute bottom-3 inset-x-3 sm:inset-x-6 z-40 max-h-[40vh] overflow-y-auto rounded-xl border border-slate-700 bg-slate-900/95 shadow-2xl backdrop-blur-2xl p-2"
            >
              <div className="flex items-center justify-between border-b border-slate-800 pb-1.5 px-2 mb-2">
                <span className="font-mono text-xs font-bold text-indigo-300">
                  INSPECTOR OVERLAY — BƯỚC {currentStep?.stepNumber || 0}
                </span>
                <button
                  onClick={() => setShowInspectorInFullscreen(false)}
                  className="rounded px-2 py-0.5 text-xs text-slate-400 hover:text-white hover:bg-slate-800"
                >
                  Đóng
                </button>
              </div>
              <StepInspector currentStep={currentStep} logs={logs} />
            </motion.div>
          )}
        </AnimatePresence>
      ) : (
        <>
          {/* Bottom Step Inspector (Payload, Pattern, Logs) */}
          <StepInspector currentStep={currentStep} logs={logs} />

          {/* Architecture Legend */}
          <ArchitectureLegend />
        </>
      )}

      {/* 9. Slide-in Node Detail Drawer */}
      <NodeDetailDrawer
        node={selectedNode}
        onClose={() => setSelectedNodeId(null)}
      />
    </div>
  )
}
