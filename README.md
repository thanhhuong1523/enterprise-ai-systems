# VCC Enterprise AI Knowledge Platform (VCC-EAP)

VCC-EAP is the backend of an internal document platform for a company with several departments (HR, Finance, R&D and the Board). Employees upload policy documents, search them by asking questions in plain language, and ask an assistant to draft policy reports. Each department only sees its own documents.

I built it on my own during my Java Backend internship at VCCorp (22/06/2026 to 25/09/2026), with a mentor who reviewed my design every week. The backend is written in Java 21 with Spring Boot, and there is a small React admin portal on top.

## Table of contents

- [What it does](#what-it-does)
- [Tech stack](#tech-stack)
- [Architecture](#architecture)
- [How some of the hard parts work](#how-some-of-the-hard-parts-work)
- [Database](#database)
- [API](#api)
- [Running it locally](#running-it-locally)
- [Configuration](#configuration)
- [Tests](#tests)
- [Project layout](#project-layout)
- [Design documents](#design-documents)

## What it does

- **Department isolation.** Every document belongs to a department. Users can only read and manage documents of their own department, and Board documents are visible to the Board only.
- **Original and alias documents.** An original holds the real file. An alias is a shortcut that shares an original with another department, so the file is never copied.
- **Duplicate-safe uploads.** If the same file is sent many times at once, only one copy is stored. File types are checked by content, not by extension.
- **Background processing.** The upload endpoint answers right away. Parsing, chunking and embedding run in background workers that pick up where they stopped after a crash.
- **Semantic search.** Ask a question in natural language and get the most relevant passages from the PDFs, with file name and page. Results always respect the user's department.
- **AI assistant.** A chat assistant that answers from the documents and can call business APIs as tools. Progress is streamed to the browser with server-sent events.
- **Multi-agent reports.** A supervisor coordinates four agents (Planner, Retriever, Writer, Critic) to produce a policy report. Work is saved after every step, so an interrupted report resumes instead of starting over.

## Tech stack

- Backend: Java 21 (virtual threads), Spring Boot 3.5, Spring Security, JPA/Hibernate, Maven
- Auth: JWT, refresh tokens kept in Redis and rotated on every use
- Database: PostgreSQL with pgvector (HNSW index), Flyway migrations
- Embeddings: BGE-M3 (1024 dimensions) running inside the JVM with ONNX Runtime
- AI: Spring AI MCP server for tool calling, Google Gemini for answers and agents
- Documents: Apache PDFBox for parsing, Apache Tika for file type detection
- API docs: springdoc OpenAPI / Swagger UI
- Frontend: React 19, TypeScript, Vite, Tailwind CSS, TanStack Query
- Load testing: k6

## Architecture

The application is a single Spring Boot service. Besides the usual controller, service and repository layers, there are separate packages for background workers, crash recovery, the MCP tools and the agents.

```mermaid
flowchart LR
    User["Users"] --> Web["React app"]
    Web -->|"REST and SSE, JWT"| App

    subgraph App["Spring Boot service"]
        direction TB
        Sec["Security: JWT filter, roles, department filter"]
        Doc["Documents: upload, dedup, alias"]
        Worker["Workers: parse, chunk, embed"]
        Search["Retrieval: vector search and citations"]
        Tools["MCP tools for the assistant"]
        Sup["Supervisor and agents"]
        Sec --> Doc --> Worker --> Search --> Tools --> Sup
    end

    App --> PG[("PostgreSQL + pgvector")]
    App --> Redis[("Redis")]
    App --> Files[["File storage"]]
    App --> LLM["Gemini API"]
```

Upload and background processing:

```mermaid
sequenceDiagram
    participant C as Client
    participant A as Upload API
    participant F as File storage
    participant D as PostgreSQL
    participant W as Worker

    C->>A: POST /api/v1/original-documents
    A->>F: write temp file, compute SHA-256
    A->>D: quick duplicate check
    A->>D: begin, take advisory lock (department + hash)
    A->>D: check again, save metadata as READY
    A->>F: move temp file to final path
    A-->>C: 201 with document id
    loop every poll
        W->>D: claim a READY document (SKIP LOCKED)
        W->>W: parse PDF, chunk, embed
        W->>D: save chunk and checkpoint
    end
    W->>D: mark COMPLETED
```

Multi-agent workflow:

```mermaid
stateDiagram-v2
    [*] --> Planner
    Planner --> Retriever
    Retriever --> Writer
    Writer --> Critic
    Critic --> Writer: needs changes
    Critic --> Retriever: missing evidence
    Critic --> Completed: approved
    Critic --> CompletedWithWarning: retry limit reached
    Completed --> [*]
    CompletedWithWarning --> [*]
```

The supervisor checks each step, keeps the task state in PostgreSQL and writes every draft to disk as a new version. When the server restarts, a recovery service looks for unfinished tasks and continues from the step that failed.

## How some of the hard parts work

**Department isolation.** A Hibernate filter adds the department condition to every query. The vector search SQL also contains the permission conditions, so rows a user is not allowed to see never get loaded into the application.

**Telling originals from aliases without a query.** The type is stored in the last bit of the document's UUID, so `isAlias()` is a bit operation in memory and costs no database read.

**Concurrent uploads.** The file is hashed with SHA-256 while it is written to a temp file. A PostgreSQL advisory lock on (department, hash) makes identical uploads queue up, and a partial unique index guarantees a single active document per department and hash. Waiting for the lock happens outside the transaction so it cannot use up the connection pool.

**Crash recovery for documents.** Workers claim jobs with `FOR UPDATE SKIP LOCKED`, save a checkpoint after each chunk and retry with backoff. On startup, anything left in `PROCESSING` goes back to `READY` and continues from its last checkpoint.

**Malformed JSON from the LLM.** Tool-call output passes through four steps: regex clean-up, bracket balancing, a re-prompt, and a circuit breaker. A loop guard also limits how many tool steps one request can take.

**Authentication.** The JWT filter reads the claims straight from the token, so a request does not need a user lookup in the database.

### Query measurements

I checked the main queries with `EXPLAIN ANALYZE` on test data. The details are in the week 2 and week 4 design documents.

| Query | Before | After |
| :--- | :--- | :--- |
| Find a file by hash, about 2 million rows | 279.7 ms (sequential scan) | 0.34 ms (index scan) |
| Vector search with permission filter, 10,000 chunks | 56.8 ms (sequential scan) | 34.4 ms (HNSW index) |

### Targets from the design

These are the service levels I designed for. They are targets, not benchmark results.

- Upload acknowledgement: p99 under 300 ms
- Document status query: p95 under 100 ms
- Semantic search: p95 under 500 ms
- Recovery after a restart: under 120 seconds
- Documents lost after a crash: 0
- Data leaking between departments: 0

## Database

```mermaid
erDiagram
    DEPARTMENTS ||--o{ USERS : has
    DEPARTMENTS ||--o{ DOCUMENTS : owns
    USERS ||--o{ DOCUMENTS : uploads
    DOCUMENTS ||--o{ DOCUMENTS : "alias points to original"
    DOCUMENTS ||--o{ CHUNKS : "split into"

    DEPARTMENTS {
        uuid id PK
        varchar code UK
        varchar name
        timestamp deleted_at
    }
    USERS {
        uuid id PK
        varchar username UK
        varchar email UK
        varchar role
        uuid department_id FK
    }
    DOCUMENTS {
        uuid id PK
        varchar business_code UK
        varchar title
        varchar hash
        uuid owner_department_id FK
        uuid parent_id FK
        varchar status
        int last_completed_chunk
        int retry_count
        timestamp deleted_at
    }
    CHUNKS {
        uuid id PK
        uuid document_id FK
        int chunk_index
        text content
        vector embedding
        jsonb metadata
    }
    TASKS {
        varchar task_id PK
        text user_request
        varchar status
        varchar current_agent
        int retry_count
    }
```

Schema changes live in `eap/src/main/resources/db/migration` and are applied by Flyway.

## API

With the app running, Swagger UI is at `http://localhost:8080/swagger-ui.html`. The specification is also in the repository root as `openapi.yaml` and `openapi.json`.

| Group | Endpoints |
| :--- | :--- |
| Auth | `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout` |
| Departments | `GET, POST /api/v1/departments`, `GET, PUT, DELETE /api/v1/departments/{id}` |
| Users | `GET, POST /api/v1/users`, `GET, PUT, DELETE /api/v1/users/{id}` |
| Original documents | `GET, POST /api/v1/original-documents`, `GET, PUT, DELETE /api/v1/original-documents/{id}`, `GET /api/v1/original-documents/{id}/aliases` |
| Alias documents | `GET, POST /api/v1/alias-documents`, `GET, DELETE /api/v1/alias-documents/{id}` |
| Assistant | `POST /api/v1/ai/assistant/chat/stream` (server-sent events) |
| Report tasks | `GET /api/v1/tasks/{taskId}/download`, `GET /api/v1/tasks/{taskId}/artifacts/{fileName}` |
| MCP server | `/mcp-v1` |

Roles:

- `SYSTEM_ADMIN` manages departments and users. It cannot read document content or search.
- `ROLE_EMPLOYEE` works with documents of their own department, searches and uses the assistant.
- `ROLE_DEPT_MANAGER` can do the same and also share documents with other departments through aliases.
- `ROLE_BOARD` accesses Board documents, which no other role can see.

## Running it locally

You need Java 21, Maven 3.9+, Docker, Node.js 20+ and a Google Gemini API key.

1. Clone the repository and start PostgreSQL and Redis.

   ```bash
   git clone https://github.com/thanhhuong1523/enterprise-ai-systems.git
   cd enterprise-ai-systems
   docker compose up -d
   ```

2. Add the embedding model. The BGE-M3 ONNX file is too large for the repository, so download the quantized ONNX export and its tokenizer and put them here:

   ```text
   eap/src/main/resources/onnx/model_quantized.onnx
   eap/src/main/resources/onnx/tokenizer.json
   ```

3. Create your environment file and fill it in.

   ```bash
   cp .env.example .env
   ```

4. Start the backend. Flyway creates the schema on the first run.

   ```bash
   mvn spring-boot:run
   ```

5. Start the frontend in another terminal.

   ```bash
   cd eap/frontend
   npm install
   VITE_API_BASE_URL=http://localhost:8080 npm run dev
   ```

## Configuration

The main settings come from environment variables. See `.env.example` and `eap/src/main/resources/application.yml`.

| Variable | Purpose |
| :--- | :--- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | Redis connection |
| `JWT_SECRET` | Key used to sign tokens. Use a long random value |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | LLM provider |
| `EAP_UPLOAD_DIR` | Folder for uploaded files |
| `MULTIAGENT_STEP_TIMEOUT_MS`, `MULTIAGENT_MAX_GLOBAL_RETRIES`, `MULTIAGENT_MAX_PER_AGENT_RETRIES` | Time and retry limits for the agents |

Do not commit a real `.env` file, API key or JWT secret.

## Tests

Unit and integration tests are under `eap/src/test` and cover security, aliases, document processing, RAG search, the MCP endpoint, crash recovery and the supervisor and agents.

```bash
mvn test
```

The concurrent upload scenario (100 virtual users uploading the same file) is a k6 script:

```bash
k6 run eap/docs/week2/stress_test_k6.js
```

## Project layout

```text
.
├── docker-compose.yml        PostgreSQL (pgvector) and Redis
├── pom.xml                   Maven build
├── openapi.yaml, openapi.json
└── eap
    ├── docs                  PRD, architecture and detailed design for each week
    ├── frontend              React admin portal
    └── src/main
        ├── java/com/vccorp/eap
        │   ├── controller    REST and SSE endpoints
        │   ├── service       auth, documents, search, storage, locking
        │   ├── repository    Spring Data and custom SQL
        │   ├── worker        background processing with checkpoints
        │   ├── recovery      crash recovery on startup
        │   ├── mcp           tools, orchestrator, JSON repair
        │   ├── supervisor    supervisor and reasoning engine
        │   ├── agent         Planner, Retriever, Writer, Critic
        │   ├── infrastructure  JWT filter, security config, Hibernate filter
        │   └── model, dto    entities and payloads
        └── resources/db/migration   Flyway migrations
```

## Design documents

Every week of the internship produced a PRD, an architecture document and a detailed design with diagrams and decision records. They are all in [`eap/docs`](eap/docs).

| Week | Topic |
| :--- | :--- |
| 1 | Department isolation, roles, original and alias documents |
| 2 | Duplicate handling and concurrent uploads |
| 3 | Asynchronous processing and crash recovery |
| 4 | PDF parsing, chunking, embeddings and vector search |
| 5 | Secure search and citations |
| 6 | Assistant with tool calling (MCP) |
| 7 | Multi-agent workflow with persistent state |

## Author

Nguyen Thanh Huong, Computer Engineering at Hanoi University of Science and Technology.
