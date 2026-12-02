# Tsundoku server

A small Ktor server that holds the OpenRouter key, so the app never ships it. The app sends a shared
app token, and with it can ask only two fixed questions:

| Endpoint | What it answers |
|---|---|
| `POST /v1/recommendations` | Up to 8 books to read next, each with a one-line reason |
| `POST /v1/moods` | Likely moods and pace for one book; cached per book for 30 days |
| `GET /health` | `{"ok":true}` |

The request and response types live in the shared `:api` module. The app compiles against the same
classes, so a change to the contract that breaks one side fails the build.

What the server checks:

- **Callers:** each address gets 60 requests an hour, and everyone together gets 300. The caller's address
  is Nginx's `X-Real-IP` (or the last `X-Forwarded-For` entry), never the first, which a client can forge.
  Request bodies are limited to 64 KB, counted as they stream in.
- **Recommendations:** it drops books the reader already has, and any suggestion whose reason quotes a
  book the reader never read.
- **Moods:** it only returns mood and pace names the app knows. Answers are saved in `data/moods.json`,
  so restarts keep them.

## Build and test

```bash
./gradlew :server:test
```

```bash
./gradlew :server:fatJar
```

The jar is written to `server/build/libs/booktracker-server.jar`, about 13 MB with every dependency
inside.

## Deploy behind Nginx Proxy Manager

`docker-compose.yml` runs the stock `eclipse-temurin:21-jre` image with the jar mounted read-only.
There is no image to build. The container publishes no ports and joins NPM's
`nginx-reverse-proxy-network`. It uses about 150 MB of memory.

1. On the server, create a folder, e.g. `~/docker-volume/booktracker-proxy/`, with a `data/`
   folder inside.
2. Copy into it: `docker-compose.yml`, the jar, and `.env.example` renamed to `.env`.
3. Fill in `.env`:
   - `OPENROUTER_API_KEY`: your key;
   - `APP_TOKEN`: the output of `openssl rand -hex 32`;
   - `UID_GID`: the output of `echo "$(id -u):$(id -g)"`.
4. Start it:
   ```bash
   docker compose up -d
   ```
5. In NPM, add a proxy host: your domain → `http` `booktracker-proxy` `8787`, then request an SSL
   certificate and turn on Force SSL.
6. Check it:
   ```bash
   curl https://your-domain/health
   ```

**Updating:** stop the container before replacing the jar. A running JVM still reads classes from the
jar, so overwriting it in place breaks the old process as it shuts down. Replace `user@your-server` with your
server's SSH login.

```bash
./gradlew :server:fatJar
```

```bash
ssh user@your-server "cd ~/docker-volume/booktracker-proxy && docker compose stop"
```

```bash
scp server/build/libs/booktracker-server.jar user@your-server:~/docker-volume/booktracker-proxy/
```

```bash
ssh user@your-server "cd ~/docker-volume/booktracker-proxy && docker compose start"
```

## Connect the app

Add these two lines to the project's `local.properties`:

```
RECOMMEND_PROXY_URL=https://your-domain
RECOMMEND_PROXY_TOKEN=<the same APP_TOKEN>
```

Rebuild the app. "For you" on the Reading tab and **Suggest** under "How it felt" appear once both
are set.

## Cost and safety

- **Set a credit limit on the key in OpenRouter.** That limit is the real cap on spending.
- **The app token is not a secret from anyone holding the app.** It sits inside the APK, so treat it as
  "keeps casual traffic out" and rely on the two caps above plus the OpenRouter limit. Rotate it if it
  leaks.
- **Cost:** a recommendation list costs about $0.0012 with Gemini 3.5 Flash-Lite. A mood answer costs
  about $0.0001, and nothing once that book is cached.
- **How often the app asks:** it requests a new list only when you finish or drop a book, after
  7 days, or when you tap Refresh.
- **If the token leaks:** generate a new one, put it in `.env` and `local.properties`, run
  `docker compose up -d`, and reinstall the app.
- **Logs** hold errors only, never book data.
