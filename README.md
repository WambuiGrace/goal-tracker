# Goal Tracker

Spring Boot goal tracker using Supabase Postgres, with optional Gemini chat through Spring AI.

## Web pages

Run locally with the default H2 database and AI off:

```powershell
.\mvnw.cmd spring-boot:run
```

Open http://localhost:8080 to add goals, view progress, and check in each week.
Goal pages include a fallback coaching nudge when AI is off. Enable the `ai`
profile using the setup below to generate monthly milestones with **Plan my year**.
This project uses `supabase,ai` for the connected database and AI, rather than `oracle,ai`.

On a phone on the same Wi-Fi, open `http://<laptop-IPv4-address>:8080`;
find the laptop's address with `ipconfig`. The app must remain running and the
network/firewall must allow incoming connections. The pages adapt to phone width.
Existing JSON endpoints remain available under `/api`.

Run page and API tests with `.\mvnw.cmd test`.

## Local AI setup

Create an API key in [Google AI Studio](https://aistudio.google.com/api-keys).
Add these values to the existing, Git-ignored `local.properties` next to `pom.xml`, preserving your database settings:

```properties
GEMINI_API_KEY=your-key
GEMINI_MODEL=exact-model-id-tested-in-ai-studio
```

Environment variables with the same names also work. Never commit credentials.
Both values are required when the `ai` profile is enabled; no credentials are needed with AI off.
The model's output budget is 4096 tokens, which can include thinking tokens. Temperature uses the provider default.

Run with Supabase and Gemini in PowerShell:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=supabase,ai"
```

To try Gemini with the default local H2 database, use `-Dspring-boot.run.profiles=ai` instead.

In another terminal:

```powershell
curl.exe --get "http://localhost:8080/api/ai/ask" --data-urlencode "q=Give me one tip for keeping a new year goal"
```

Success returns `{"question":"...","answer":"..."}`. Each request is independent; prompts and answers are not saved.
Missing or blank questions return 400. Provider failures and empty answers return a generic 502.

Stop the app and restart without AI:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=supabase"
```

The same request now returns 503 with detail `AI is switched off: run with the ai profile`.
AI is disabled by default. Semantic search requires both `supabase` and `ai`.

## Search check-ins by meaning

Search uses the separate text model `gemini-embedding-001` and your existing `GEMINI_API_KEY`.
It creates 768-dimensional embeddings for both notes and queries, using `SEMANTIC_SIMILARITY`
to compare their meanings. `GEMINI_MODEL` still controls chat and milestone generation only.

| Profiles | Check-in search |
| --- | --- |
| None | Off (503) |
| `ai` | Off; the database is H2 |
| `supabase` | Off; there is no embedding model |
| `supabase,ai` | On; Gemini embeddings and Supabase pgvector |

On the first start with both profiles, Spring AI creates the separate schema/table
`check_in_search.check_in_vectors` and required PostgreSQL extensions (`vector`, `hstore`,
and `uuid-ossp`). The database account needs permission to create these objects. Existing
check-in tables are unchanged. Keep `check_in_search` out of Supabase's exposed API schemas;
the backend accesses it over JDBC. Connections include `extensions` in their search path,
so extensions installed there by Supabase can be found.

If extension creation is denied, enable these extensions using an administrative account in
Supabase's SQL Editor, then restart:

```sql
create extension if not exists vector with schema extensions;
create extension if not exists hstore with schema extensions;
create extension if not exists "uuid-ossp" with schema extensions;
```

Start locally in **Git Bash**:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=supabase,ai
```

In a second terminal, replace `1` with a goal ID from `GET /api/goals`:

```bash
# Embed notes saved before search was added (safe to repeat).
curl -X POST localhost:8080/api/goals/1/check-ins/reindex

# Search up to five notes, closest first.
curl -G localhost:8080/api/goals/1/check-ins/search --data-urlencode 'q=tired'
```

Reindex returns `{"indexed":3}` for three nonblank notes, or `{"indexed":0}` if none exist.
Repeated reindexing replaces the same document IDs rather than adding duplicates. New
check-ins are indexed after saving; if embedding fails, the check-in still returns 201 and
remains saved. Fix the provider issue and reindex to recover. Reindexing processes 50 notes
per batch; a failed later batch may leave earlier batches indexed, and retrying is safe.

Search returns objects shaped like `{"score":0.56,"checkIn":{...}}`, ordered by cosine
similarity and scoped to the requested goal. Scores are rounded to two decimals and are
similarity measures, not probabilities. Missing/blank queries return 400, missing goals 404,
disabled search/reindex 503, and provider or vector-store failures 502. Search skips stale
entries whose check-ins no longer exist. Deleting a goal with search enabled also deletes
its vectors; a vector-deletion failure rolls back the goal deletion. When search is off,
goal deletion still works but existing vectors are not cleaned up.

Inspect stored vectors in Supabase's SQL Editor:

```sql
select content, metadata, vector_dims(embedding) as dimensions, embedding
from check_in_search.check_in_vectors;
```

Both configured dimension values must stay at 768. Changing an embedding model, task type,
or dimension requires a fresh vector table and reindexing all notes; do not mix embeddings
from different configurations. The application never drops an existing vector table.

Search does not require a working chat request, but it does require a valid Gemini key,
embedding-model access, and available quota. A chat 502 is a separate issue.

## Tests

```powershell
.\mvnw.cmd test
```

Tests use H2, fake chat/embedding models, and an in-memory vector store; they do not contact
Gemini or Supabase. Configuration tests construct real clients with dummy credentials
without sending requests. The test suite covers ranking, goal isolation, reindexing,
deletion, disabled profiles, and saving check-ins during an embedding outage.
An actual Gemini smoke test requires your own valid API key and accessible model.
If the live request fails, check the model ID, API key, and account quota in AI Studio.

This endpoint is for local learning. Render deployment is a later step; it would use backend environment variables for credentials, not a committed properties file.
