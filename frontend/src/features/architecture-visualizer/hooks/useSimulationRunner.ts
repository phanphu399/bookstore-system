import { useState, useEffect, useCallback, useMemo, useRef } from 'react'
import type { Node, Edge } from '@xyflow/react'
import { ARCHITECTURE_SCENARIOS } from '../data/architecture-scenarios.ts'
import { INITIAL_ARCHITECTURE_NODES, INITIAL_ARCHITECTURE_EDGES } from '../data/architecture-graph.ts'
import type {
  ArchitectureNodeData,
  SimulationSpeed,
  SimulationState,
  StepLogEntry,
  ExecutionStep,
  NodeExecutionData,
} from '../types/visualizer.types.ts'
import type { PacketEdgeData } from '../components/edges/PacketEdge.tsx'

export interface SimulationMetrics {
  elapsedMs: number
  networkHops: number
}

export function useSimulationRunner() {
  const [selectedScenarioId, setSelectedScenarioId] = useState<string>(
    ARCHITECTURE_SCENARIOS[0].id
  )
  const [currentStepIndex, setCurrentStepIndex] = useState<number>(0)
  const [state, setState] = useState<SimulationState>('idle')
  const [speed, setSpeed] = useState<SimulationSpeed>(1)
  const [logs, setLogs] = useState<StepLogEntry[]>([])
  const [selectedNodeId, setSelectedNodeId] = useState<string | null>(null)

  const activeScenario = useMemo(() => {
    return (
      ARCHITECTURE_SCENARIOS.find((s) => s.id === selectedScenarioId) ||
      ARCHITECTURE_SCENARIOS[0]
    )
  }, [selectedScenarioId])

  const currentStep: ExecutionStep | undefined =
    activeScenario.steps[currentStepIndex]

  // Steps already executed before the current one -> "visited path" tracking
  const visitedSteps = useMemo(() => {
    return activeScenario.steps.slice(0, currentStepIndex)
  }, [activeScenario, currentStepIndex])

  const metrics = useMemo<SimulationMetrics>(() => {
    const elapsedMs = visitedSteps.reduce((acc, s) => acc + s.durationMs, 0)
    const networkHops = visitedSteps.length
    return { elapsedMs, networkHops }
  }, [visitedSteps])

  // Track logs for current scenario
  useEffect(() => {
    if (currentStepIndex >= 0 && currentStepIndex < activeScenario.steps.length) {
      const step = activeScenario.steps[currentStepIndex]
      setLogs((prev) => {
        // Prevent duplicate consecutive entries
        if (prev.some((l) => l.message === step.log.message)) return prev
        return [...prev, step.log]
      })
    }
  }, [currentStepIndex, activeScenario])

  // Timer loop for auto-advancing steps
  const timerRef = useRef<NodeJS.Timeout | null>(null)

  useEffect(() => {
    if (state !== 'running' || !currentStep) {
      if (timerRef.current) clearTimeout(timerRef.current)
      return
    }

    const duration = Math.max(1600, (currentStep.durationMs || 3500) / speed)

    timerRef.current = setTimeout(() => {
      if (currentStepIndex < activeScenario.steps.length - 1) {
        setCurrentStepIndex((prev) => prev + 1)
      } else {
        setState('completed')
      }
    }, duration)

    return () => {
      if (timerRef.current) clearTimeout(timerRef.current)
    }
  }, [state, currentStepIndex, currentStep, speed, activeScenario.steps.length])

  // Controls
  const play = useCallback(() => {
    if (state === 'completed') {
      setCurrentStepIndex(0)
      setLogs([])
    }
    setState('running')
  }, [state])

  const pause = useCallback(() => {
    setState('paused')
  }, [])

  const reset = useCallback(() => {
    setState('idle')
    setCurrentStepIndex(0)
    setLogs([])
  }, [])

  const nextStep = useCallback(() => {
    setState('paused')
    if (currentStepIndex < activeScenario.steps.length - 1) {
      setCurrentStepIndex((prev) => prev + 1)
    } else {
      setState('completed')
    }
  }, [currentStepIndex, activeScenario.steps.length])

  const prevStep = useCallback(() => {
    setState('paused')
    if (currentStepIndex > 0) {
      setCurrentStepIndex((prev) => prev - 1)
    }
  }, [currentStepIndex])

  const goToStep = useCallback((index: number) => {
    setState('paused')
    if (index >= 0 && index < activeScenario.steps.length) {
      setCurrentStepIndex(index)
    }
  }, [activeScenario.steps.length])

  const selectScenario = useCallback((scenarioId: string) => {
    setSelectedScenarioId(scenarioId)
    setCurrentStepIndex(0)
    setState('idle')
    setLogs([])
  }, [])

  // Calculate dynamic Nodes
  const nodes = useMemo<Node<ArchitectureNodeData>[]>(() => {
    return INITIAL_ARCHITECTURE_NODES.map((node) => {
      const isSelected = node.id === selectedNodeId
      if (!currentStep || state === 'idle') {
        return {
          ...node,
          selected: isSelected,
          data: {
            ...node.data,
            status: 'idle',
            currentAction: undefined,
            activeMetric: undefined,
            executionState: undefined,
          },
        }
      }

      const isPrimaryWorker = currentStep.nodeExecution?.nodeId === node.id
      const isTarget = node.id === currentStep.targetNodeId
      const isSource = node.id === currentStep.sourceNodeId
      const isActiveInStep = currentStep.activeNodeIds.includes(node.id)

      let status = node.data.status
      let currentAction = undefined
      let activeMetric = undefined
      let executionState: NodeExecutionData | undefined = undefined

      if (isPrimaryWorker) {
        status = 'processing'
        currentAction = currentStep.nodeExecution?.output || currentStep.packet.flowData
        activeMetric = currentStep.nodeExecution?.duration || `${currentStep.durationMs}ms`
        executionState = currentStep.nodeExecution
      } else if (isSource) {
        status = 'active'
        currentAction = currentStep.packet.flowData || currentStep.packet.label
        activeMetric = 'Đang gửi'
        executionState = {
          nodeId: node.id,
          nodeName: node.data.label,
          status: 'active' as const,
          operation: 'Gửi gói tin qua mạng',
          input: currentStep.packet.flowData || currentStep.packet.label,
          output: `Chuyển tiếp sang ${currentStep.targetNodeId}`,
          duration: currentStep.packet.latency || '15ms',
        }
      } else if (isTarget) {
        status = 'processing'
        currentAction = currentStep.packet.flowData || currentStep.packet.label
        activeMetric = 'Đang nhận'
        executionState = {
          nodeId: node.id,
          nodeName: node.data.label,
          status: 'processing' as const,
          operation: 'Tiếp nhận yêu cầu',
          input: currentStep.packet.flowData || currentStep.packet.label,
          output: 'Đang xử lý trong pipeline...',
          duration: currentStep.packet.latency || '20ms',
        }
      } else if (isActiveInStep) {
        status = 'active'
        executionState = {
          nodeId: node.id,
          nodeName: node.data.label,
          status: 'active' as const,
          operation: 'Phối hợp luồng',
          input: currentStep.packet.flowData || 'Dữ liệu luồng',
          output: 'Đang đồng bộ',
          duration: '10ms',
        }
      } else {
        // If it was already visited in past steps of this scenario
        const pastSteps = activeScenario.steps.slice(0, currentStepIndex)
        const lastStepWithNode = [...pastSteps]
          .reverse()
          .find((s) => s.nodeExecution?.nodeId === node.id || s.targetNodeId === node.id || s.sourceNodeId === node.id)
        const wasVisited = Boolean(lastStepWithNode)
        status = wasVisited ? 'success' : 'idle'

        if (lastStepWithNode) {
          if (lastStepWithNode.nodeExecution?.nodeId === node.id) {
            executionState = {
              ...lastStepWithNode.nodeExecution,
              status: 'success',
            }
          } else {
            executionState = {
              nodeId: node.id,
              nodeName: node.data.label,
              status: 'success' as const,
              operation: lastStepWithNode.nodeExecution?.operation || 'Đã hoàn tất',
              input: lastStepWithNode.nodeExecution?.input || lastStepWithNode.packet.flowData || 'Đã nhận dữ liệu',
              output: lastStepWithNode.nodeExecution?.output || lastStepWithNode.packet.flowData || 'Xử lý thành công',
              duration: lastStepWithNode.nodeExecution?.duration || `${lastStepWithNode.durationMs}ms`,
            }
          }
        } else {
          executionState = undefined
        }
      }

      return {
        ...node,
        selected: isSelected,
        data: {
          ...node.data,
          status,
          currentAction,
          activeMetric,
          executionState,
          activePacketType: isTarget || isSource || isActiveInStep || isPrimaryWorker ? currentStep.packet.type : undefined,
        },
      }
    })
  }, [currentStep, state, selectedNodeId, activeScenario, currentStepIndex])

  // Calculate dynamic Edges
  const edges = useMemo<Edge<PacketEdgeData>[]>(() => {
    const travelledEdgeIds = new Set(visitedSteps.map((s) => s.edgeId))

    return INITIAL_ARCHITECTURE_EDGES.map((edge) => {
      if (!currentStep || state === 'idle') {
        return {
          ...edge,
          data: {
            isActive: false,
            isTravelled: false,
          },
        }
      }

      const isActiveEdge =
        edge.id === currentStep.edgeId ||
        (edge.source === currentStep.sourceNodeId && edge.target === currentStep.targetNodeId)
      const isTravelled = travelledEdgeIds.has(edge.id) && !isActiveEdge

      return {
        ...edge,
        data: {
          isActive: isActiveEdge,
          isTravelled,
          packetLabel: isActiveEdge ? currentStep.packet.label : undefined,
          packetType: isActiveEdge ? currentStep.packet.type : undefined,
          protocol: isActiveEdge ? currentStep.packet.protocol : undefined,
          payloadSnippet: isActiveEdge
            ? currentStep.packet.payloadSnippet || currentStep.stateTransformation?.inputState?.slice(0, 32)
            : undefined,
          flowData: isActiveEdge
            ? currentStep.packet.flowData ||
              currentStep.packet.payloadSnippet ||
              currentStep.packet.label
            : undefined,
          requestId: isActiveEdge ? currentStep.packet.requestId : undefined,
          dataType: isActiveEdge ? currentStep.packet.dataType : undefined,
          latency: isActiveEdge ? currentStep.packet.latency : undefined,
          status: isActiveEdge ? currentStep.packet.status : undefined,
          size: isActiveEdge ? currentStep.packet.size : undefined,
          durationSec: isActiveEdge
            ? Math.max(1.6, (currentStep.durationMs || 3500) / 1000 / speed)
            : 1.4,
        },
      }
    })
  }, [currentStep, state, speed, visitedSteps])

  const selectedNode = useMemo(() => {
    if (!selectedNodeId) return null
    return nodes.find((n) => n.id === selectedNodeId)?.data || null
  }, [selectedNodeId, nodes])

  return {
    scenario: activeScenario,
    currentStep,
    currentStepIndex,
    totalSteps: activeScenario.steps.length,
    metrics,
    productionMetrics: activeScenario.metrics,
    state,
    speed,
    logs,
    nodes,
    edges,
    selectedNode,
    selectedNodeId,
    // Actions
    play,
    pause,
    reset,
    nextStep,
    prevStep,
    goToStep,
    setSpeed,
    selectScenario,
    setSelectedNodeId,
  }
}
