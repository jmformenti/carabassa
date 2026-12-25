# Carabassa — Agent Instructions

## Project
Application with a Spring Boot backend, CLI, and Vue 3 frontend.

## Build the project

There is no root Maven build: the backend and the CLI are built separately, as CI does.

```bash
mvn clean install -f backend/pom.xml
mvn clean install -f cli/pom.xml
```

## Run application

### Run the main application

Runs the backend, frontend, and creates a `test` dataset for testing.

```bash
./run_dev.sh
```

To restart and reset the dataset:

```bash
./run_dev.sh --reset
```

To stop the services:

```bash
./run_dev.sh --stop
```

### Run the cli
```bash
cd cli
mvn spring-boot:run
```

## Run the tests

### Run the backend tests
```bash
cd backend && mvn test
```

### Check the frontend
The frontend tests are in `frontend/test/` and run with Vitest in a simulated browser, without a backend. New tests follow `frontend/test/components/ItemSearch.test.js`.

```bash
cd frontend && yarn lint
cd frontend && yarn test
cd frontend && yarn generate
```

### Run the cli tests
```bash
cd cli && mvn test
```

## MCP Server

The `mcp-server/` directory contains an MCP (Model Context Protocol) server that exposes the Carabassa REST API as tools for AI agents.

- **Capabilities:** query datasets, list/search/get items and tags, upload files, manage tag metadata.
- **Interfaces:** stdio transport (MCP protocol); configured via `CARABASSA_BASE_URL` and `CARABASSA_WRITE_ENABLED` environment variables.
- **Responsibilities:** read-only by default (12 tools); write operations (create/update/delete) require `CARABASSA_WRITE_ENABLED=true`.

## Important notes

- When the REST API changes (new endpoints, modified request/response fields, removed operations), update both:
  - `mcp-server/carabassa_mcp/server.py` — MCP tools that wrap the API
  - `cli/` — the Carabassa CLI client
- Yarn does not add package versions published less than 3 days ago, and packages cannot run install scripts (`frontend/.yarnrc.yml`). For an urgent security fix, skip the wait once with `YARN_NPM_MINIMAL_AGE_GATE=0 yarn up <package>`, and say so in the pull request.
