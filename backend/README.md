# ☕ SmartBook — Backend Service

> Modular Monolith Backend for the SmartBook AI Bookstore system, built with Java 21 and Spring Boot 3.3.x.

## 🛠️ Technology Stack

- **Runtime & Framework:** Java 21 (LTS) + Spring Boot 3.3.x
- **Security & RBAC:** Spring Security 6 + JJWT 0.12 (Stateless JWT authentication)
- **Data Persistence:** Spring Data JPA + Hibernate 6 + PostgreSQL 16
- **Database Migrations:** Flyway (35 migrations from V1 through V37: real catalog dataset with 1,500 books, 1,040 authors, 548 publishers, 19 categories)
- **Vector Retrieval:** Qdrant Client (1536-dimensional Cosine HNSW index)
- **AI & LLM Integration:** Spring AI 1.x Abstraction (Google Gemini 2.5 Flash, OpenAI GPT-4o-mini, offline mock fallback)
- **PDF Extraction:** Apache PDFBox 3.x
- **Testing:** JUnit 5, Mockito, AssertJ, Spring Boot Test

---

## 🏛️ Domain Bounded Contexts

```text
com.bookstore
├── auth/            # Authentication, registration, and stateless JJWT generation
├── user/            # User profile management, password hashing, and RBAC
├── book/            # Book catalog CRUD, categories, authors, publishers, unaccented FTS
├── cart/            # Customer shopping cart state and synchronization
├── order/           # Checkout, pessimistic locking (SELECT FOR UPDATE), order lifecycle
├── review/          # Verified-purchase reader reviews, rating calculation, and moderation
├── document/        # PDF document upload, semantic chunking, and metadata
├── ai/              # AI Advisor controller, intent classification, RAG endpoints
├── embedding/       # EmbeddingProvider abstractions (OpenAI, Gemini, Fake)
├── rag/             # RAG retrieval-augmented generation and citation engine
├── vector/          # Qdrant client adapter, vector outbox queue, and async worker
└── config/          # Spring Security, CORS, OpenAPI Swagger, and async executors
```

---

## 🚀 Getting Started

### Prerequisites
- **Java 21 JDK** or later
- **Docker** running PostgreSQL 16 and Qdrant (via `infra/docker-compose.yml`)

### Environment Configuration
Configure your database and AI credentials in `backend/.env` or `src/main/resources/application.yml`:
```env
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/bookstore_db
SPRING_DATASOURCE_USERNAME=bookstore
SPRING_DATASOURCE_PASSWORD=bookstore_password

QDRANT_HOST=localhost
QDRANT_PORT=6334

# Artificial Intelligence (Gemini, OpenAI, or Fake)
AI_LLM_PROVIDER=openai
AI_LLM_MODEL=gemini-2.5-flash
AI_EMBEDDING_PROVIDER=openai
AI_EMBEDDING_MODEL=gemini-embedding-001
AI_EMBEDDING_DIMENSION=1536
OPENAI_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai/
OPENAI_API_KEY=your_gemini_api_key_here

APP_JWT_SECRET=404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970
```

> 💡 *To run in offline mode without an external AI API key, set `AI_LLM_PROVIDER=fake` and `AI_EMBEDDING_PROVIDER=fake`.*

### Run the Application
```powershell
.\mvnw.cmd spring-boot:run
```
*(On Linux/macOS: `./mvnw spring-boot:run`)*

The server will start on port `8080`.

### Endpoints & Documentation
- **Swagger UI:** [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **OpenAPI JSON:** [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- **Health Check:** [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)

### Running Automated Tests
```powershell
.\mvnw.cmd test
```
