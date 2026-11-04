# ⚛️ NOVERA — Frontend Application

> Modern, high-performance Single Page Application (SPA) for the NOVERA AI Bookstore ecosystem, featuring fluid micro-interactions, responsive mobile-first layouts, and a dedicated 100vh SaaS Admin Studio.

## 🛠️ Technology Stack

- **Core Framework:** React 19 + TypeScript 5 + Vite
- **Styling & Icons:** Tailwind CSS v4 + Lucide React
- **Animations:** Framer Motion 13.x (Physics-based springs, floating badges, staggered reveals)
- **Server State & Data Fetching:** TanStack React Query v5
- **Routing:** React Router v7
- **Avatar Generation:** DiceBear 9.x Personas API (Deterministic gender-aware SVG avatar synthesis)
- **HTTP Client:** Axios with centralized interceptors and error handling

---

## 🏛️ Key Portals & Workspaces

1. **Customer Storefront (`/`)**:
   - Modern hero section with dynamic animated badges and VietQR Sacombank integration.
   - Smart AI Advisor drawer with conversational book recommendations and zero hallucinations.
   - Comprehensive catalog with unaccented full-text search, category filtering, and sorting.
   - Detailed book view with verified-purchase reader reviews and 4-state eligibility verification.
   - Interactive shopping cart and visual order tracking (`/orders`) with 3:4 book cover galleries.

2. **Full-Height SaaS Admin Studio (`/admin`)**:
   - Dedicated 100vh viewport workspace with collapsible sidebar navigation.
   - Real-time catalog metrics and book inventory management.
   - PDF document ingestion for RAG processing with page-level streaming extraction.
   - Review moderation console with instant approve/reject actions.
   - Vector synchronization monitor with live outbox status tracking.

3. **Interactive Architecture Visualizer (`/architecture` & `/admin/architecture`)**:
   - GPU-accelerated SVG packet flow running at 60 FPS across distributed system boundaries.
   - Step debugger, variable execution playback (`0.5x`–`2.0x`), payload inspection, and live console logs.

---

## 🚀 Development Setup

### Prerequisites
- **Node.js 20+**
- **npm** (or pnpm/yarn)

### Installation
```bash
npm install
```

### Launch Development Server
```bash
npm run dev
```
Launches the Vite dev server with Hot Module Replacement (HMR) at `http://localhost:5173`.
Proxy rules configured in `vite.config.ts` automatically forward `/api` endpoints to `http://localhost:8080`.

### Type-Checking & Linting
```bash
npm run lint
```

### Production Build
```bash
npm run build
npm run preview
```
Outputs optimized static assets to `dist/`.
