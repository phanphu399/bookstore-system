export type SystemTier = 'client' | 'gateway' | 'backend' | 'persistence' | 'external'

export type NodeStatus = 'idle' | 'active' | 'processing' | 'success' | 'warning' | 'error'

export type PacketType =
  | 'http'
  | 'auth'
  | 'jpa'
  | 'vector'
  | 'llm'
  | 'event'
  | 'response'

export type SimulationSpeed = 0.25 | 0.5 | 0.75 | 1 | 1.5

export type SimulationState = 'idle' | 'running' | 'paused' | 'completed'

export interface UserRequest {
  requestId: string
  timestamp: string
  userId: string
  query: string
  intent: string
  metadata: Record<string, unknown>
}

export interface NodeExecutionData {
  nodeId: string
  nodeName: string
  status: 'idle' | 'processing' | 'completed' | 'active' | 'success'
  operation: string
  input: string
  output: string
  duration: string
}

export interface SimulationEvent {
  id: string
  timestamp: string
  title: string
  nodeId?: string
  status: 'completed' | 'in_progress' | 'pending'
  detail?: string
}

export interface ProductionMetrics {
  totalLatencyMs: number
  tokens: number
  vectorDimension: number
  candidates: number
  breakdown: {
    requestMs: number
    embeddingMs: number
    vectorSearchMs: number
    llmMs: number
    databaseMs?: number
  }
}

export interface DataPacket {
  id: string
  label: string
  type: PacketType
  protocol: string
  payloadPreview?: string
  payloadSnippet?: string
  size?: string
  // Realistic production fields
  requestId?: string
  dataType?: string
  latency?: string
  status?: string
  flowData?: string
}

export interface StepLogEntry {
  timestamp: string
  level: 'INFO' | 'DEBUG' | 'WARN' | 'TRACE'
  source: string
  message: string
  data?: Record<string, unknown>
}

export interface ExecutionStep {
  id: string
  stepNumber: number
  title: string
  description: string
  sourceNodeId: string
  targetNodeId: string
  edgeId: string
  activeNodeIds: string[]
  durationMs: number
  category: 'network' | 'compute' | 'database' | 'ai' | 'security'
  packet: DataPacket
  log: StepLogEntry
  realWorldContext?: string // Concrete user story / business transaction at this step
  nodeExecution?: NodeExecutionData // Detailed node runtime state for Node Inspector
  event?: {
    timestamp: string
    title: string
  }
  metricsSnapshot?: {
    totalLatencyMs: number
    tokens: number
    vectorDimension: number
    candidates: number
    breakdown: {
      requestMs: number
      embeddingMs: number
      vectorSearchMs: number
      llmMs: number
      databaseMs?: number
    }
  }
  stateTransformation?: {
    inputState: string
    transformation: string
    outputState: string
    businessImpact: string
  }
  technicalExplanation: {
    pattern: string
    rationale: string
    details: string
    codeSnippet?: string
  }
}

export interface ArchitectureScenario {
  id: string
  name: string
  shortTitle: string
  badge: string
  description: string
  category: 'AI / RAG' | 'E-Commerce' | 'Worker Pipeline' | 'Overview'
  queryInput: string
  userRequest: UserRequest
  metrics: ProductionMetrics
  realWorldStory?: string // Full real-world context storyline
  expectedOutcome: string
  totalEstimatedTimeMs: number
  steps: ExecutionStep[]
}

export interface ArchitectureNodeData extends Record<string, unknown> {
  id: string
  label: string
  sublabel: string
  tier: SystemTier
  tech: string
  iconName: string
  status: NodeStatus
  activeMetric?: string
  currentAction?: string
  activePacketType?: PacketType
  badge?: string
  executionState?: NodeExecutionData
  specs?: {
    port?: string
    memory?: string
    version?: string
    protocol?: string
    boundedContext?: string
    antiCouplingRule?: string
    details?: string[]
  }
}

