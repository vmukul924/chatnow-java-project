# ChatNow v4 — Node.js → Java Migration Guide

## What's the same

| Feature | Node.js | Java |
|---|---|---|
| HTTP port | 8080 | 8080 |
| All REST endpoints | Express routes | Spring @RestController |
| JWT auth (30-day tokens) | jsonwebtoken | JJWT library |
| In-memory data | Maps/Sets | ConcurrentHashMap/CopyOnWriteArrayList |
| Profanity filter | hasBad() | hasBad() |
| Strike/ban system | addStrike() | UserService.addStrike() |
| Translation | MyMemory API | TranslationService (same API) |
| Canonical redirects | Middleware | CanonicalRedirectFilter |
| Docker | node:20-alpine | eclipse-temurin:17-jre-alpine |
| Env vars | JWT_SECRET, PORT, ADMIN_KEY | same |

## What changed

### WebSocket: Socket.IO → Native WebSocket

The biggest change. Socket.IO's JavaScript library on the client must be replaced.

**Old (client.js):**
```javascript
const socket = io({ auth: { token } });
socket.emit('join');
socket.on('matched', data => { ... });
```

**New (client.js):**
```javascript
const socket = new WebSocket(`wss://${location.host}/ws?token=${token}`);
socket.onopen = () => socket.send(JSON.stringify({ type: 'join' }));
socket.onmessage = e => {
  const msg = JSON.parse(e.data);
  if (msg.type === 'matched') { ... }
};

// To send events:
function emit(type, data = {}) {
  socket.send(JSON.stringify({ type, ...data }));
}
```

All Socket.IO event names are preserved exactly. Only the transport layer changes.

### Build

**Old:**
```bash
npm install
node server.js
```

**New:**
```bash
mvn package
java -jar target/chatnow-4.0.0.jar
```

Or with Docker (same as before):
```bash
docker-compose up --build
```

### Project structure

```
chatnow-java/
├── pom.xml                          (replaces package.json)
├── Dockerfile
├── docker-compose.yml
└── src/main/
    ├── java/com/chatnow/
    │   ├── ChatNowApplication.java  (main entry point)
    │   ├── config/
    │   │   ├── SecurityConfig.java
    │   │   ├── WebSocketConfig.java
    │   │   └── CanonicalRedirectFilter.java
    │   ├── controller/
    │   │   ├── AuthController.java   (/api/register, login, guest, verify)
    │   │   ├── ProfileController.java (/api/profile, friend, follow, notifications)
    │   │   └── PostController.java   (/api/post, feed, translate, report, stats, admin)
    │   ├── model/
    │   │   ├── UserProfile.java
    │   │   ├── Post.java
    │   │   └── Report.java
    │   ├── security/
    │   │   └── JwtTokenProvider.java
    │   ├── service/
    │   │   ├── UserService.java
    │   │   ├── PostService.java
    │   │   └── TranslationService.java
    │   └── websocket/
    │       └── ChatWebSocketHandler.java  (replaces all socket.io events)
    └── resources/
        ├── application.properties
        └── static/                   (copy files from backend/public/ here)
```

## Copying static files

Copy everything from the original `backend/public/` into `src/main/resources/static/`:

```bash
cp -r backend/public/* src/main/resources/static/
```

Then update `client.js` to replace Socket.IO usage (see above).

## Environment variables

Identical to the Node.js version:

| Var | Default | Purpose |
|---|---|---|
| `PORT` | 8080 | HTTP port |
| `JWT_SECRET` | chatnow_secret_key_2025_stable | JWT signing key |
| `ADMIN_KEY` | admin123 | /api/admin/reports access |
| `CANONICAL_HOST` | chatnow.co.in | Redirect target |
