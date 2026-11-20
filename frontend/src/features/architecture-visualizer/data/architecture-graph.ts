import type { Node, Edge } from '@xyflow/react'
import type { ArchitectureNodeData } from '../types/visualizer.types.ts'

export const INITIAL_ARCHITECTURE_NODES: Node<ArchitectureNodeData>[] = [
  // 1. CLIENT TIER
  {
    id: 'STOREFRONT',
    type: 'clientNode',
    position: { x: 60, y: 100 },
    data: {
      id: 'STOREFRONT',
      label: 'Customer Storefront',
      sublabel: 'Giao diện Khách hàng & Mua sắm (Vercel)',
      tier: 'client',
      tech: 'React 19 • Vite 6 • Tailwind CSS 4 • Framer Motion 13',
      iconName: 'ShoppingBag',
      status: 'idle',
      badge: 'Client Tier',
      specs: {
        version: 'React 19.x + TypeScript 5.x',
        port: 'HTTPS 443 (Vercel)',
        protocol: 'Axios REST + TanStack Query v5',
        boundedContext: 'Storefront UI, Visual Order Cards, AI Advisor Widget',
        antiCouplingRule: 'Không can thiệp DB trực tiếp; giao tiếp 100% qua API Spring Boot trên Render',
        details: [
          'Deploy: book-sales-system.vercel.app',
          'Dual Layout SPA (CustomerLayout)',
          'SSE streaming cho AI Advisor',
          '3:4 aspect ratio visual cover cards',
        ],
      },
    },
  },
  {
    id: 'ADMIN_SAAS',
    type: 'clientNode',
    position: { x: 60, y: 460 },
    data: {
      id: 'ADMIN_SAAS',
      label: 'Admin SaaS Studio',
      sublabel: 'Quản trị Độc lập 100vh & Vector Sync Monitor',
      tier: 'client',
      tech: 'React 19 • Collapsible Sidebar • Dark/Light',
      iconName: 'LayoutDashboard',
      status: 'idle',
      badge: 'Client Tier',
      specs: {
        version: 'AdminLayout 100vh Standalone',
        port: 'vite dev / /admin/*',
        protocol: 'Axios JWT Auth',
        boundedContext: 'Admin Management, Catalog Management, Vector Jobs Monitor',
        antiCouplingRule: 'Không dùng chung layout với Storefront; tách biệt UI state',
        details: [
          'Quản lý kho sách, danh mục, đơn hàng',
          'Đồng bộ dữ liệu sách phục vụ Semantic Search',
          'Giám sát hàng đợi vector_sync_jobs realtime',
          'Kiểm duyệt đánh giá khách hàng',
        ],
      },
    },
  },

  // 2. SECURITY & GATEWAY TIER
  {
    id: 'API_GW',
    type: 'architectureNode',
    position: { x: 480, y: 260 },
    data: {
      id: 'API_GW',
      label: 'Security & Dispatcher',
      sublabel: 'JWT Filter, RBAC & Exception Handler',
      tier: 'gateway',
      tech: 'Spring Security 6.3 • JJWT • CORS',
      iconName: 'Shield',
      status: 'idle',
      badge: 'Gateway Tier',
      specs: {
        version: 'Spring Boot 3.3.x + Spring Security 6.3',
        port: '8080 (REST Dispatcher / Render)',
        protocol: 'HTTPS REST / JSON',
        boundedContext: 'Authentication & Request Dispatching',
        antiCouplingRule: 'Chỉ làm nhiệm vụ bảo vệ và dispatch, không chứa nghiệp vụ bán hàng',
        details: [
          'JwtAuthenticationFilter trích xuất claims & roles',
          'RoleHierarchy (ROLE_ADMIN > ROLE_CUSTOMER)',
          'GlobalExceptionHandler chuẩn hóa lỗi RFC-7807',
          'Bucket4j / Rate limiting bảo vệ endpoint AI',
        ],
      },
    },
  },

  // 3. MODULAR MONOLITH BACKEND TIER
  {
    id: 'DOMAIN_SERVICES',
    type: 'architectureNode',
    position: { x: 900, y: 40 },
    data: {
      id: 'DOMAIN_SERVICES',
      label: 'Domain Bounded Contexts',
      sublabel: 'Auth, Book, Cart, Order, Review',
      tier: 'backend',
      tech: 'Spring Boot 3.3 • JPA • Hibernate 6',
      iconName: 'Boxes',
      status: 'idle',
      badge: 'Backend Core',
      specs: {
        version: 'Java 21 LTS • Spring Boot 3.3.x',
        port: 'Internal In-Memory Beans (Render)',
        protocol: 'Spring Data JPA / ACID',
        boundedContext: 'auth, user, book, cart, order, review',
        antiCouplingRule: 'OrderService là đơn vị duy nhất được trừ tồn kho; EntityGraph chống N+1',
        details: [
          'Khóa bi quan SELECT FOR UPDATE khi Checkout',
          'JPA EntityGraph loại bỏ hoàn toàn N+1 Query',
          'Chống overselling tuyệt đối dưới tải cao',
          'Event-driven publish cập nhật sách sang Vector Sync',
        ],
      },
    },
  },
  {
    id: 'AI_SERVICES',
    type: 'architectureNode',
    position: { x: 900, y: 340 },
    data: {
      id: 'AI_SERVICES',
      label: 'AI & Vector Orchestrator',
      sublabel: 'AiAdvisorService, RagService, IntentClassifier',
      tier: 'backend',
      tech: 'Spring AI 1.0 • Intent Routing • Re-Ranking',
      iconName: 'Bot',
      status: 'idle',
      badge: 'AI Core',
      specs: {
        version: 'Spring AI 1.0 GA (Java 21)',
        port: 'Internal Module',
        protocol: 'LlmProvider / VectorStore Adapter',
        boundedContext: 'ai, rag, criteria-extraction',
        antiCouplingRule: 'Backend kiểm soát từng bước; LLM không được tự bịa dữ liệu nghiệp vụ',
        details: [
          'Intent Classification: BOOK_SEARCH / ADVISE / CHAT',
          'Criteria extraction: Strict JSON Schema normalization',
          'Hydration & Validation: Ép kiểm tra chéo với PostgreSQL',
          'SSE streaming trả lời tư vấn về Storefront',
        ],
      },
    },
  },
  {
    id: 'VECTOR_WORKER',
    type: 'architectureNode',
    position: { x: 900, y: 640 },
    data: {
      id: 'VECTOR_WORKER',
      label: 'Vector Sync Worker',
      sublabel: 'Vector Sync, Embedding & Batching',
      tier: 'backend',
      tech: 'Spring Scheduling • OpenAI Embedding • Async',
      iconName: 'Cpu',
      status: 'idle',
      badge: 'Async Worker',
      specs: {
        version: 'ThreadPoolTaskScheduler',
        port: 'Background Thread Pool',
        protocol: 'Scheduled Polling / Event Queue',
        boundedContext: 'book, vector_sync_jobs',
        antiCouplingRule: 'Xử lý bất đồng bộ, lỗi sync không làm sập giao dịch thương mại điện tử',
        details: [
          'Tạo vector nhúng ngữ nghĩa cho đầu sách mới/cập nhật',
          'Token-aware chunking & embedding batching',
          'Đồng bộ trạng thái: PENDING -> PROCESSING -> SYNCED',
          'Cơ chế retry lũy thừa khi API embedding timeout',
        ],
      },
    },
  },

  // 4. PERSISTENCE TIER
  {
    id: 'POSTGRESQL',
    type: 'databaseNode',
    position: { x: 1320, y: 120 },
    data: {
      id: 'POSTGRESQL',
      label: 'PostgreSQL 16 (Supabase)',
      sublabel: 'Single Source of Truth (ACID)',
      tier: 'persistence',
      tech: 'PostgreSQL 16 • Flyway V1-V17 • B-Tree',
      iconName: 'Database',
      status: 'idle',
      badge: 'Relational DB',
      specs: {
        version: 'Supabase PostgreSQL 16',
        port: '5432 (Cloud, TLS)',
        protocol: 'JDBC / HikariCP Pool (max 20)',
        boundedContext: 'users, books, orders, order_items, reviews, ai_messages, vector_sync_jobs',
        antiCouplingRule: 'Nguồn sự thật duy nhất về giá, tồn kho, đơn hàng và lịch sử kiểm toán',
        details: [
          'Flyway Migration V1 đến V17 tự động quản lý schema',
          'Hỗ trợ pessimistic locks SELECT FOR UPDATE',
          'Lưu trữ JSONB metadata cuộc hội thoại AI',
          'Composite index trên (category_id, price, is_active)',
        ],
      },
    },
  },
  {
    id: 'QDRANT',
    type: 'databaseNode',
    position: { x: 1320, y: 520 },
    data: {
      id: 'QDRANT',
      label: 'Qdrant Vector DB',
      sublabel: 'Cosine Retrieval Engine (1536d)',
      tier: 'persistence',
      tech: 'Qdrant v1.11 • HNSW Index • Cosine Distance',
      iconName: 'HardDrive',
      status: 'idle',
      badge: 'Vector Engine',
      specs: {
        version: 'Qdrant 1.11.0 Engine (Rust)',
        port: '6333 (HTTP) / 6334 (gRPC)',
        protocol: 'gRPC / HTTP REST',
        boundedContext: 'book_embeddings, document_embeddings',
        antiCouplingRule: 'Chỉ lưu vector và payload tìm kiếm; không thay thế PostgreSQL',
        details: [
          'HNSW M=16, ef_construct=100 siêu tốc',
          'Cosine distance metric cho 1536 chiều',
          'Payload filtering theo category, tags, bookId',
          'Sub-15ms retrieval latency cho Top-K',
        ],
      },
    },
  },

  // 5. EXTERNAL AI TIER
  {
    id: 'SPRING_AI_LLM',
    type: 'aiModelNode',
    position: { x: 1740, y: 200 },
    data: {
      id: 'SPRING_AI_LLM',
      label: 'LLM Inference Model',
      sublabel: 'OpenAI gpt-4o-mini (chat)',
      tier: 'external',
      tech: 'Spring AI ChatModel • Strict JSON Mode',
      iconName: 'Sparkles',
      status: 'idle',
      badge: 'OpenAI',
      specs: {
        version: 'gpt-4o-mini (OpenAI)',
        port: 'External HTTPS Cloud',
        protocol: 'HTTPS REST / Server-Sent Events',
        boundedContext: 'Intent classification, Criteria extraction, Re-ranking, RAG answer',
        antiCouplingRule: 'Không bao giờ được cấp quyền truy cập Database trực tiếp',
        details: [
          'Temperature 0.2 cho trích xuất tiêu chí chính xác',
          'Temperature 0.5 cho câu trả lời tư vấn tự nhiên',
          'Anti-hallucination prompt guardrail',
          'Structured output validation theo DTO',
        ],
      },
    },
  },
  {
    id: 'EMBEDDING_PROVIDER',
    type: 'aiModelNode',
    position: { x: 1740, y: 540 },
    data: {
      id: 'EMBEDDING_PROVIDER',
      label: 'Embedding Model',
      sublabel: 'text-embedding-3-small (1536 dims)',
      tier: 'external',
      tech: '1536-Dimensional Dense Embedding',
      iconName: 'Zap',
      status: 'idle',
      badge: 'OpenAI',
      specs: {
        version: 'text-embedding-3-small',
        port: 'External HTTPS',
        protocol: 'HTTPS REST Vector API',
        boundedContext: 'Query vectorization, Document chunk embedding, Book semantic vector',
        antiCouplingRule: 'Được bọc hoàn toàn sau interface EmbeddingProvider',
        details: [
          'Vector dimensions: 1536 chiều số thực',
          'Batch processing tối đa 16 chunks/call',
          'Cosine similarity chuẩn hóa L2',
          'Fallback keyword search nếu API gián đoạn',
        ],
      },
    },
  },
]

export const INITIAL_ARCHITECTURE_EDGES: Edge[] = [
  // Storefront & Admin to Gateway
  { id: 'e-storefront-gw', source: 'STOREFRONT', target: 'API_GW', animated: false, type: 'packetEdge' },
  { id: 'e-admin-gw', source: 'ADMIN_SAAS', target: 'API_GW', animated: false, type: 'packetEdge' },

  // Gateway to Backend
  { id: 'e-gw-domain', source: 'API_GW', target: 'DOMAIN_SERVICES', animated: false, type: 'packetEdge' },
  { id: 'e-gw-ai', source: 'API_GW', target: 'AI_SERVICES', animated: false, type: 'packetEdge' },

  // Domain to AI Services (Spring Boot Controller to AI Advisor Service)
  { id: 'e-domain-ai', source: 'DOMAIN_SERVICES', target: 'AI_SERVICES', animated: false, type: 'packetEdge' },
  { id: 'e-ai-domain', source: 'AI_SERVICES', target: 'DOMAIN_SERVICES', animated: false, type: 'packetEdge' },

  // Domain to Persistence
  { id: 'e-domain-pg', source: 'DOMAIN_SERVICES', target: 'POSTGRESQL', animated: false, type: 'packetEdge' },
  { id: 'e-pg-domain', source: 'POSTGRESQL', target: 'DOMAIN_SERVICES', animated: false, type: 'packetEdge' },

  // Domain to Sync Worker (Event)
  { id: 'e-domain-worker', source: 'DOMAIN_SERVICES', target: 'VECTOR_WORKER', animated: false, type: 'packetEdge' },

  // AI to Persistence
  { id: 'e-ai-pg', source: 'AI_SERVICES', target: 'POSTGRESQL', animated: false, type: 'packetEdge' },
  { id: 'e-pg-ai', source: 'POSTGRESQL', target: 'AI_SERVICES', animated: false, type: 'packetEdge' },
  { id: 'e-ai-qdrant', source: 'AI_SERVICES', target: 'QDRANT', animated: false, type: 'packetEdge' },
  { id: 'e-qdrant-ai', source: 'QDRANT', target: 'AI_SERVICES', animated: false, type: 'packetEdge' },

  // AI to Models
  { id: 'e-ai-llm', source: 'AI_SERVICES', target: 'SPRING_AI_LLM', animated: false, type: 'packetEdge' },
  { id: 'e-llm-ai', source: 'SPRING_AI_LLM', target: 'AI_SERVICES', animated: false, type: 'packetEdge' },
  { id: 'e-ai-embed', source: 'AI_SERVICES', target: 'EMBEDDING_PROVIDER', animated: false, type: 'packetEdge' },
  { id: 'e-embed-ai', source: 'EMBEDDING_PROVIDER', target: 'AI_SERVICES', animated: false, type: 'packetEdge' },

  // Worker to Models & Storage
  { id: 'e-worker-embed', source: 'VECTOR_WORKER', target: 'EMBEDDING_PROVIDER', animated: false, type: 'packetEdge' },
  { id: 'e-embed-worker', source: 'EMBEDDING_PROVIDER', target: 'VECTOR_WORKER', animated: false, type: 'packetEdge' },
  { id: 'e-worker-qdrant', source: 'VECTOR_WORKER', target: 'QDRANT', animated: false, type: 'packetEdge' },
  { id: 'e-worker-pg', source: 'VECTOR_WORKER', target: 'POSTGRESQL', animated: false, type: 'packetEdge' },

  // Response edges back to Client
  { id: 'e-domain-gw', source: 'DOMAIN_SERVICES', target: 'API_GW', animated: false, type: 'packetEdge' },
  { id: 'e-ai-gw', source: 'AI_SERVICES', target: 'API_GW', animated: false, type: 'packetEdge' },
  { id: 'e-gw-storefront', source: 'API_GW', target: 'STOREFRONT', animated: false, type: 'packetEdge' },
  { id: 'e-gw-admin', source: 'API_GW', target: 'ADMIN_SAAS', animated: false, type: 'packetEdge' },
]
