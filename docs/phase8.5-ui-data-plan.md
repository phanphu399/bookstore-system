# Phase 8.5 — Production UI + Realistic Demo Data (Plan)

Status: **PLANNING ONLY — no code changes, no commits, no Phase 9.**

This document audits the current storefront UI against the real Phase 5–8 backend and defines
the UI/UX + seed-data strategy for the final "niên luận" demo. Every backend claim below was
verified by direct read of source in `backend\src\main\java\com\bookstore` (controllers, DTOs,
records, security rules, config), and every frontend claim by direct read of `frontend\src`.

---

## A. CURRENT FRONTEND AUDIT

### Stack & tooling (facts)
- **React 18 + Vite + TypeScript**, TanStack React Query v5, React Router v6 (`createBrowserRouter`).
- **Tailwind CSS v4** (no `tailwind.config.*`, no `postcss.config.*`) via `@tailwindcss/vite`.
- **shadcn/ui style "new-york"** with `baseColor: zinc`, `cssVariables: true`, `iconLibrary: lucide`.
  Aliases: `components/ui` + `ui` → `@/features/shared/ui`, `utils` → `@/lib/utils`.
- Single extra stylesheet: `frontend\src\index.css` (CSS-variable tokens in `:root`, `--radius: 0.625rem`).
  There is **no** `src\app\app.css`.
- Variants via `class-variance-authority`; class merge via `clsx` + `tailwind-merge`.
- No CSS-in-JS, no component library (all UI is hand-rolled shadcn-style, no Radix).
- State: React Query (async) + only two custom contexts — `AuthContext`, `ToastContext`.
  **No** zustand/redux/mobx. Query keys centralized in `src\lib\query-keys.ts`.
- Axios client: baseURL `/api` (Vite proxy → `localhost:8080`); Bearer injection skipping
  `AUTH_FREE_PATHS`; single-flight 401→`/api/auth/refresh` retry; normalized `ApiError`.

### Routing table (exact, `frontend\src\app\router.tsx`)
| Path | Component | Guard |
|---|---|---|
| `/` (index) | `Features/books/pages/HomePage` | public |
| `/books` | `Features/books/pages/BookListPage` | public |
| `/books/:idOrSlug` | `Features/books/pages/BookDetailPage` | public |
| `/ai` | `Features/ai/pages/AiAssistantPage` | `RequireAuth` |
| `/ai/rag` | `Features/ai/pages/RagChatPage` | `RequireAuth` |
| `/login`, `/register` | `Features/auth/pages/*` | `GuestOnly` |
| `/cart` | `Features/cart/pages/CartPage` | `RequireAuth` |
| `/checkout` | `Features/orders/pages/CheckoutPage` | `RequireAuth` |
| `/orders`, `/orders/:id` | `Features/orders/pages/OrdersPage`, `OrderDetailPage` | `RequireAuth` |
| `/profile` | `Features/auth/pages/ProfilePage` | `RequireAuth` |
| `/admin` (layout) | `app/layouts/AdminLayout` | `RequireAdmin` |
| `/admin` | `Features/admin/pages/AdminDashboardPage` | `RequireAdmin` |
| `/admin/books`, `.../books/new`, `.../books/:id/edit` | admin pages | `RequireAdmin` |
| `/admin/categories`, `/admin/authors`, `/admin/publishers` | admin pages | `RequireAdmin` |
| `/admin/users`, `/admin/orders`, `/admin/orders/:id`, `/admin/reviews` | admin pages | `RequireAdmin` |
| `/admin/documents` | `DocumentsAdminPage` | `RequireAdmin` |
| `*` | `NotFoundPage` | public |
- Guards in `app\guards.tsx`: `RequireAuth`, `RequireAdmin` (auth + `isAdmin`), `GuestOnly`.

### Layouts
- **CustomerLayout**: sticky header (`sticky top-0 z-40 h-14 border-b bg-background/95 backdrop-blur`,
  inner `max-w-6xl`), brand, desktop nav (`md:flex`; Trang chủ/Sách/AI tư vấn/Quản trị-when-admin),
  search input (`hidden md:block`), cart badge, auth actions (`hidden md:flex`); mobile hamburger
  (`md:hidden`) opens an **inline dropdown** (not a drawer). Main `max-w-6xl px-4 py-6`. Footer border-t.
- **AdminLayout**: fixed `w-60` left sidebar (`hidden md:block`, 9 sections) + mobile hamburger +
  inline mobile sidebar panel (`md:hidden border-b`). Header `h-14`. **No mobile off-canvas drawer,
  no desktop sidebar collapse.**

### Shared UI (`features/shared/ui`, all exported)
`Button` (cva variants default/destructive/outline/secondary/ghost × sizes, `loading`→Spinner),
`Badge` (default/secondary/outline/destructive/success/warning/info), `Alert` (default/info/success/
destructive + auto icon, `role="alert"`), `Card` (+Header/Title/Description/Content/Footer),
`Dialog` (custom accessible modal: ESC/overlay close, body-scroll lock, `max-w-lg`), `ConfirmDialog`,
`Input`, `Textarea`, `Select` (native), `Label`, `Field` (label+error+hint), `PageHeader`,
`Pagination` (**prev/next only**, no page numbers), `RatingStars`/`RatingInput`, `StatusBadge`,
`Skeleton` (+`CardGridSkeleton`, `TableSkeleton`), `Spinner`/`PageSpinner`, `EmptyState`,
`ErrorState` (+`onRetry`), `Table` (+Head/Row/Cell wrapper with `overflow-x-auto`).

### Reusable building blocks already present
- `BookCard` (link card, aspect-3/4 lazy image, no-image `BookOpen` fallback, out-of-stock overlay,
  rating, price) + `BookGrid` (`grid-cols-2 sm:grid-cols-3 lg:grid-cols-4`).
- `RatingStars`, review `ReviewList`/`ReviewForm`, `StatusBadge`, `EmptyState`/`ErrorState`/`Skeleton`.
- Query-keys + typed `api/*` clients (`books.ts`, `ai.ts`, `documents.ts`, `auth.ts`, `cart.ts`,
  `orders.ts`, `reviews.ts`, `users.ts`, `admin.ts`, `catalog.ts`, `client.ts`).
- `AuthProvider` (token storage, refresh, role), `guards.tsx`.

### What needs redesign / replacement / must remain unchanged

**Reuse (keep as-is):** shared UI kit, `BookCard`/`BookGrid`, `RatingStars`, loading/error/empty
states, query-keys system, api clients, AuthProvider, guards, SecurityConfig behavior.

**Redesign (visual/UX only, no new features):**
1. Global typography/surface tokens: modern font pairing (e.g. Inter/Manrope + a serif display for
   headings), consistent spacing scale, radius, shadow, and a coherent semantic color story —
   keep current CSS variables, normalize their usage to the token set.
2. HomePage: from a plain grid into an editorial landing (hero/featured/new-arrivals/categories/review
   strip) while keeping the underlying query keys.
3. Book detail: two-column `lg` persists but redesign information hierarchy, related-book rail,
   sticky buy-box, and gallery/fallback image handling (add broken-image `onError` fallback — current
   gap: no `onError` anywhere, placeholder only when `imageUrl==null`).
4. Cart/Checkout/Orders: restructure to the customer-journey order (summary sticky, steps, address
   card), reuse existing endpoints only.
5. AI Advisor + RAG Chat (see section E): dedicated chat surface, streaming-style pending feedback,
   actionable citations.
6. Admin: unified data-table pattern (shared `Table` incl. DocumentsAdminPage which currently uses a
   raw `<table>`), consistent filters, responsive sidebar.

**Replace (remove/rewrite, still no new features):**
- None of the API/feature logic is replaced. `DocumentsAdminPage` raw table + local `StatusBadge`
  shadow → shared `Table` + `StatusBadge` (pure presentational).
- `navigate(-1)` back button on BookDetail → stable route link.
- RAG page's non-diacritic strings → correct Vietnamese (copy-only).

**Must remain unchanged:** all backend behavior, all endpoint contracts, security rules, DTOs,
RAG/advisor pipeline, rate limiting, Qdrant/vector logic, all frontend `api/*` data contracts,
query keys, auth semantics Mend. Frontend-only, purely presentational/copy-level work.

### Responsive current state (facts)
- Zero CSS `@media`/`@container` — all breakpoint behavior via Tailwind `sm/md/lg` utilities.
- Breakpoints: mobile nav dropdowns; grids `2/3/4` cols; two-col only at `lg:` for cart/checkout/
  order detail (`lg:grid-cols-[1fr_320px]` etc.); book detail `md:grid-cols-[300px_1fr]`.
- Admin tables rely on the shared `Table` `overflow-x-auto` (horizontal scroll on mobile).
- Gaps: admin sidebar fixed 240px (no collapse), some hardcoded select widths (`w-40/44/48`) and
  `min-w-[220px]` filters, no responsive card fallback for admin tables, no page-number pagination,
  CategoriesAdminPage pagination-less (full list).

---

## B. DESIGN DIRECTION

- **Typography:** `Inter` (UI/body, system fallback) + `Manrope` or a display serif (`Fraunces`) for
  headings and book-title accent. Scale: `text-xs/sm/base/lg/xl/2xl/3xl/4xl` with tight `tracking-tight`
  headings. Vietnamese ok (system Vietnamese glyphs; no diacritic-stripped strings).
- **Color:** keep existing CSS-var token system (zinc + primary). Enrich semantic tokens:
  `--brand` (primary CTA), `--success/--warning/--destructive` (existing), `--surface-md` for cards on
  tinted sectionsholde. Dark: ships only if cheap — current token set is single-schema; treat dark mode as
  **non-goal** for the demo unless trivial.
- **Spacing:** base unit 4px; card padding `p-4/p-6`; section `space-y-6/8`; page container
  `max-w-6xl mx-auto px-4 sm:px-6`. Consistent radius from `--radius` (cards `rounded-xl`).
- **Style language:** elevated but content-first — soft shadows (`shadow-sm`), 1px `border-border`,
  generous whitespace, rounded-xl cards, `rounded-full` badges, icon+label empty states.
- **Components to keep consistent:** Buttons (one primary per action group), Badges, Card,
  PageHeader (title+description+actions), Alert variants, Dialog/ConfirmDialog, Table, Skeleton,
  Pagination (add page numbers, keep prev/next), EmptyState/ErrorState.
- **Accessibility:** `role="alert"` on errors, `aria-busy` on loading buttons, focus-visible ring
  (already via `--ring`), labels connected via `htmlFor`, sufficient contrast, semantic `<nav>/<main>/
  <section>`, skip-to-content link. Keyboard: Dialogs already ESC/overlay; ensure focus trap + restore.
- **No new UI framework** — continue shadcn-style hand-rolled components + Tailwind v4.

---

## C. CUSTOMER EXPERIENCE (per page)

For each page below we specify layout, sections, components, API data, loading/empty/error, responsive.

### Home
- Layout: editorial single column; sections: (1) hero banner w/ search CTA, (2) Featured (top-rated,
  `GET /api/books?...sort=...`), (3) New arrivals (`sort=newest`, size 8–12), (4) category chips
  (`GET /api/categories`), (5) promo/review strip.
- API: reuse `booksApi.list` with `sort` variants + `catalog`.
- Loading: `CardGridSkeleton × 2`. Empty: `EmptyState`. Error: `ErrorState` + retry per section.
- Responsive: hero `px-6 sm:px-10`, grid `2/3/4`, category chips wraps.

### Books (list)
- Layout: top filter toolbar (search, sort select `newest|price-asc|price-desc|rating|title`,
  category/author/publisher filter chips) + responsive result grid + `Pagination` (with page numbers).
- API: `booksApi.list` (page/size/sort/q/categoryId/authorId/publisherId/level/topics/price/rating/
  available). Table-less; cards `BookCard` in `BookGrid`.
- Loading: `CardGridSkeleton`; Empty: `EmptyState` ("Không tìm thấy sách"); Error: `ErrorState`.
- Responsive: toolbar collapses to stacked filter panel (`sm:` two-col, `lg:` row); filters in a
  collapsible card on mobile; grid `2/3/4`.

### Book Detail
- Layout: two-col at `md+` (image `md:max-w-[300px]`, content); sections: breadcrumb, title/author/
  rating, price + stock, buy-box (qty, add-to-cart, buy-now), description, meta (categories/authors/
  publisher/year), Reviews (`ReviewList`) , related books rail (`GET /api/books/{id}/related`).
- Loading: skeleton detail + skeleton grid for related. Empty: no-image fallback (already) +
  broken-image `onError` → fallback placeholder (new visual). Error: `ErrorState`.
- Responsive: image centered `max-w-[240px]` on mobile; buy-box becomes sticky bottom bar on mobile
  (`lg:static`).

### Search
- Dedicated `/search` page (currently search lives in header + list filters). Reuse `BookGrid` +
  suggestion chips (hot topics) + empty/error states. Debounced query via React Query.

### Cart
- Layout: line items (image, title, unit price, qty stepper, line total, remove) + order summary
  sticky sidebar (`lg:`). API: `cartApi.get`/`update`/`remove`, `GET /api/cart`.
- Loading: card skeleton; Empty: `EmptyState`; Error: `ErrorState` w/ retry.
- Responsive: summary drops below items on mobile; qty stepper compact.

### Checkout
- Layout: steps (1 address → 2 payment summary → 3 confirm); address card/fields, order items
  summary, totals, submit (`ordersApi.create`). Loading: button spinner; Error: field-level `Alert`
  + `fieldErrorsFrom`. Empty: redirect to cart if empty. Responsive: two-col only `lg:`.

### Orders / Order detail
- Orders: list of order cards w/ `StatusBadge`, date, total, `Pagination`. Detail: status timeline,
  items, address, totals; cancel/re-purchase if allowed (`ordersApi.*`). Loading/empty/error standard.

### Profile
- Tabs-ish single page: personal info form (`authApi`/users), password change, order history shortcut,
  admin shortcut when `isAdmin`. Loading skeleton; error `Alert`.

### AI Advisor (`/ai`)
- Dedicated layout: persistent `AiChatLayout` shell — header w/ topic chips, messages list, composer
  (textarea + send), criteria summary card, recommendation cards, fallback/refusal alerts. See E.

### RAG Chat (`/ai/rag`)
- Same chat shell as advisor, RAG-specific: citations rendered as actionable links (document + page
  + score), no-context / fallback / copyright states. See E.

---

## D. ADMIN EXPERIENCE

- **Dashboard** (`AdminDashboardPage`): metric cards (revenue, orders, books, users) + recent-orders
  table + low-stock alert. Existing query keys (`dashboard`). Skeleton stat cards; error `ErrorState`.
- **Books/Categories/Authors/Publishers**: shared admin table pattern — filter toolbar (search +
  `Select` filters, responsive `min-w` → full-width on mobile), `Table` with action cells (edit/
  delete `ConfirmDialog`), `Pagination` w/ numbers; admin forms reuse shared `Field`/`Input`/
  `Select`/`Textarea` (already), `BookFormPage` two/three-col `md:`.
- **Users**: table + role badge + authorize `ConfirmDialog`; search + role filter; paginate.
- **Orders**: table with status filter + `StatusBadge` + detail route (status timeline, address,
  items). Responsive: card fallback on `<md:`.
- **Reviews**: moderation table (approve/deny), status filter, paginate.
- **Documents** (`DocumentsAdminPage`): **rewrite** raw `<table>` → shared `Table`; reuse
  `StatusBadge`; upload dialog (`documentApi.upload` with bookId+file), status/error message,
  chunk view, reindex/retry/delete actions with loading states.
- **AI/RAG status**: read-only panel showing provider/model/fallback health (data from existing
  endpoints), rejection/no-context counters via existing metrics if reachable — otherwise display
  config defaults. No new backend.
- Responsive admin: sidebar → off-canvas drawer with overlay on mobile (not the current inline
  panel); tables use `overflow-x-auto` + card-row fallback on `small`; filter selects full width
  when stacked.

---

## E. AI UX (frontend-only, no backend change)

### AI Book Advisor
- **Natural-language query**: composer textarea (max 500 chars per `@Size` backend rule) + send;
  topic/hint chips.
- **Requirements extraction**: while pending — "Đang phân tích yêu cầu…" state. When
  `usedFallback && fallbackReason===CRITERIA_EXTRACTION_FAILED` → `Alert` explaining criteria not
  understood; when `criteria==null && message` → show ask-for-more `message` as a promo card
  (`ASK_FOR_MORE_MESSAGE`).
- **Recommendations**: `recommendations[]` → vertical list of `BookCard`-style rows: cover, title,
  author, price, level badge, `score` as progress bar + `reasons[]` as bullet chips.
- **Explanation**: `message` paragraph under the criteria summary; `meta` (provider/model/latency)
  as a subtle footer; `usedFallback` → `Alert variant="warning"` with `fallbackReason`.
- **Loading:** per-message spinner; **Error:** `Alert destructive` w/ `errorMessage`; **No candidates:**
  `EmptyState` with `message`. Conversation continuity via `conversationId` from `meta` (already
  captured) — reattach on each turn.

### RAG Chat
- **Conversation**: chat shell with message list (user + assistant bubbles).
- **Citations**: `sources[]` → linked chips per source: document title + `trang {page}` +
  `mức phù hợp {score}`; click expands chunk preview (fetch `GET /api/documents/{id}/chunks` if
  needed) — pure client, no new endpoint. Fallback if `answer` is the fallback snippet.
- **States**: `noContext` → info Alert ("chưa có tài liệu phù hợp…"); `usedFallback && fallbackReason`
  in `RETRIEVAL_*`/`RAG_*` → warning Alert; copyright refusal (LLM refusal message text) → refusal
  Alert (no sources). Loading: "Đang tìm câu trả lời…" with spinner. Empty input disabled.
- **Do NOT change any backend RAG behavior.**

---

## F. RESPONSIVE DESIGN (explicit)

- **Desktop (≥lg, 1024+)**: full nav, multi-column grids (4-col books), admin sidebar persistent,
  two-col cart/checkout/detail, large content max-width.
- **Tablet (md, 768–1023)**: nav collapses to hamburger + drawer; books 3-col; admin sidebar → drawer;
  tables keep horizontal scroll (or card fallback); filters wrap.
- **Mobile (<640)**: single-column grids (2-col books optional), sticky bottom buy-bar on detail,
  stacked forms/filters full-width, chat composer pinned, dialogs `max-w-sm`-friendly, admin content
  as cards not tables.
- Convention: every multi-column/table/filter gets an explicit breakpoint strategy; no `min-w-`
  hardcodes on filters beyond mobile-visible widths; all dialogs sized responsively (`max-w-[calc(100vw-2rem)]`).

---

## G. DEMO DATA STRATEGY

Target (deterministic, reproducible, seeded via a dedicated data file/command):

| Entity | Target | Notes |
|---|---|---|
| Books | 300–500 | realistic titles/covers/slugs, varied categories/authors/publishers/levels |
| Authors | 100–150 | unique names + bios |
| Publishers | 30–50 | unique names |
| Categories | 15–25 | tree (parent/child) |
| Users | 50–100 | role mix (CUSTOMER/ADMIN), hashed passwords (BCrypt) |
| Reviews | 500–1500 | correct FK (book), rating 1–5, status mix, realistic dates |
| Orders | 200–500 | correct FK (user), status flow, dates |
| Order items | 500–1500 | consistent totals = qty*price, valid book FK |
| Documents | 20–50 | a few books get PDFs (with real pages) to power RAG demo |

Guarantees:
- **Valid FKs only** (reviews→book; orders→user; items→order+book; documents→book).
- **Realistic:** prices in VND ranges, inventory counts, published years, ratingAvg/ratingCount
  consistent with seeded reviews.
- **Deterministic:** fixed seed (explicit RNG seed or static fixture) so every run produces the same
  data; reproducibility requirement.
- **Enough for:** pagination/filter/search on every admin+catalog list; dashboard stats that look
  alive; ≥50 realistic evaluation cases already exist in Phase 6–8 datasets.

---

## H. AI/QDRANT DATA SYNCH

- **Embedding generation:** `VectorSyncWorker` + providers (OpenAI or fake `text-embedding-3-small`,
  dim 1536) via `ai.embedding.*`; fallback to deterministic fake when LLM/API unavailable.
- **Reindex strategy:** `POST /api/books/reindex-all` (202, enqueues) + per-doc
  `POST /api/documents/{id}/reindex|index|retry`. Background `VectorSyncWorker` (poll 15s, batch 25)
  processes `vector_sync_jobs`.
- **Idempotency:** point IDs deterministic (`document:{documentId}:chunk:{chunkIndex}`,
  `book:{bookId}` style), upsert replaces existing vectors; `replaceChunks` per document.
- **Handling existing vectors:** reindex deletes book/document old vectors then upserts; chunk rows
  replaced with next embeddingVersion — no duplicate accumulation.
- **Expected vector count:** ~1 vector per book (300–500) + ~1 per document chunk (documents 20–50
  → depend on page/chunk counts).
- **Recovery:** `VectorSyncWorker` retry with backoff + `REBUILD` on failure, `FAILED` after
  `max_attempts`; `POST /{id}/retry` re-queues FAILED; graceful degradation when Qdrant down
  (fallback to FTS / no-context, never blocks request path).
- **No blind re-vectorization:** reindex only touched/missing entities; deterministic IDs prevent
  orphans/duplicates.
- **Reproducibility for demo:** producing the 300–500 book dataset can be gated; vector sync runs
  only on `vector.sync.enabled=true` — idempotent so repeated demo runs are safe.

---

## I. IMPLEMENTATION ORDER

1. **8.5A UI foundation** — tokens (typography/spacing/color/radius), shared components polish,
   responsive Drawer for both layouts, app-wide `ImageWithFallback`, `Pagination` with page numbers.
   *Verify: `tsc` clean, existing routes render.*
2. **8.5B Customer core** — Home editorial, BookList/Detail redesign, Search page, Cart/Checkout,
   Orders. *Verify per page: loading/empty/error + breakpoints.*
3. **8.5C Admin** — Dashboard cards, unified admin DataTable (incl. Documents rewrite), responsive
   drawer sidebar, forms consistency. *Verify: admin list/form CRUD flows.*
4. **8.5D AI UX** — Advisor + RAG chat surfaces (states, citations, fallback/refusal), copy cleanup.
   *Verify against Phase 6–8 eval scenarios manually.*
5. **8.5E Responsive polish** — audit every screen at sm/md/lg; fix overflow/hardcodes; a11y pass.
6. **8.5F Demo data** — seed script/data (G) with deterministic seed; validate FK/determinism.
7. **8.5G Qdrant reindex** — run reindex-all + document indexing; confirm vector counts + idempotency.
8. **8.5H Final integration** — full `tsc`, backend suite still green (no backend change), manual demo
   script against real data.

Each step is frontend/data-only; no backend or API contract changes.

---

## J. NON-GOALS (explicitly excluded)

- New business features (new endpoints, new DTO fields, new business rules).
- New AI features / changing advisor or RAG behavior, prompts, criteria, fallback semantics.
- MCP, tool calling, agents, microservices.
- Unrelated backend refactoring; replacing working APIs without reason.
- Dark mode, i18n (beyond Vietnamese copy fixes), PWA, SSR, state-management migration.

---

## K. ACCEPTANCE CHECKLIST

- **Visual consistency:** every page uses the same token set, spacing, card/button/badge/table
  grammar; no hardcoded hex colors or foreign font stacks.
- **Responsive:** each required page renders cleanly at mobile/tablet/desktop (no horizontal body
  scroll, no clipped controls, drawer nav works, grids/filters/tables adapt).
- **Customer flow:** browse→filter→search→detail→add-to-cart→checkout→orders→profile all functional
  against real APIs; loading/empty/error states present on each.
- **Admin flow:** dashboard + every CRUD list/form works; documents table uses shared components;
  actions have loading/confirm/result feedback.
- **AI Advisor:** natural-language query → criteria summary → recommendations with reasons + scores;
  ask-for-more, fallback, and error/copyright states rendered distinctly.
- **RAG:** chat Q/A with actionable citations (page/score), no-context + fallback + refusal states
  visible; no backend behavior changed.
- **Data volume:** seeded counts in G ranges; deterministic across runs; all FKs valid.
- **Qdrant:** reindex idempotent, expected vector counts, graceful when down.
- **Build:** `frontend` `tsc`/`vite build` clean; `backend` offline suite BUILD SUCCESS unchanged.
- **Tests:** backend suite still green (no backend edits); Phase 6–8 eval tests unaffected.

---

## RISKS

- Time budget for 300–500 realistic books with covers; mitigate with deterministic generator + a
  small hand-curated set for the AI/RAG demo.
- RAG demo quality depends on seeded documents being meaningful (≥40 chars, real pages); otherwise
  fallback/no-context dominates.
- Frontend-only scope could tempt "why not adjust the API" — guard: all backend behavior frozen.
- Image CDN/URL 404s on demo machine (offline) → need `ImageWithFallback` everywhere (current gap).
- Large dataset must not slow the demo/startup — keep seeding lazy/idempotent and sync controlled.

---

## VERIFICATION vs SOURCE TREE (this doc)
- All backend endpoints/DTOs cross-checked against `backend\src\main\java\com\bookstore` reads:
  `AiController` (`/api/ai/{search,advisor,rag,conversations*}`), `DocumentController`
  (`/api/documents*`), `BookController` (`/api/books*`), security role rules, config properties,
  Qdrant/vector flow, RAG pipeline, metrics names (`bookstore.rag.*`, `bookstore.ingest.*`).
- Frontend structure cross-checked against `frontend\src` reads: router, layouts, shared UI,
  guard, reactive conventions, responsive utilities, known gaps.

## FILES CHANGED (this task)
- **Created:** `docs\phase8.5-ui-data-plan.md` (this file).
- No source/production code modified. No commits. Not starting Phase 9.
