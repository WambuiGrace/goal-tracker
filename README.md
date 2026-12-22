# Goal Tracker

Spring Boot goal tracker using Supabase Postgres, with optional Gemini chat through Spring AI.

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
AI is disabled by default and in automated tests. Embeddings remain disabled in this lesson.

## Tests

```powershell
.\mvnw.cmd test
```

Tests use H2 and a fake chat model; they do not contact Gemini or Supabase.
An actual Gemini smoke test requires your own valid API key and accessible model.
If the live request fails, check the model ID, API key, and account quota in AI Studio.

This endpoint is for local learning. Render deployment is a later step; it would use backend environment variables for credentials, not a committed properties file.
