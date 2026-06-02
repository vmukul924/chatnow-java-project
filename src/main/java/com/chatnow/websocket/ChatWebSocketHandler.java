package com.chatnow.websocket;

import com.chatnow.model.UserProfile;
import com.chatnow.security.JwtTokenProvider;
import com.chatnow.service.PostService;
import com.chatnow.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Replaces Socket.IO.
 *
 * Protocol: all messages are JSON objects with a "type" field.
 * Client sends: { "type": "join" }
 * Server sends: { "type": "matched", "room": "...", ... }
 *
 * Supported event types (matching server.js socket events):
 *   Client → Server: join, leave, leave_and_find, send_message, typing, stop_typing,
 *                    signal, call_friend, call_answer, call_reject, call_ice, call_end,
 *                    dm, get_dm_history, friend_online_check, set_location, ai_nudity_detected
 *   Server → Client: waiting, matched, partner_left, left, receive_message, content_warning,
 *                    typing, stop_typing, signal, friend_request, friend_accepted, new_follower,
 *                    call_failed, incoming_call, call_answered, call_rejected, call_ice, call_ended,
 *                    dm, dm_history, friend_statuses, friend_went_offline, online_count, user_banned, nudity_alert
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private final JwtTokenProvider jwt;
    private final UserService userService;
    private final PostService postService;
    private final ObjectMapper mapper = new ObjectMapper();

    // sessionId → session
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    // username → sessionId (one session per user; last login wins)
    private final Map<String, String> userSessionIndex = new ConcurrentHashMap<>();
    // sessionId → ChatSession (per-connection state)
    private final Map<String, ChatSession> chatSessions = new ConcurrentHashMap<>();
    // Matchmaking queue
    private final Queue<String> waitingQueue = new ConcurrentLinkedQueue<>();

    private static final List<String> PROFANITY = List.of("fuck","shit","bitch","asshole","cunt","nigger","faggot");
    private static final List<String> NUDITY_KW = List.of("nude","naked","nsfw","porn","xxx","penis","vagina","onlyfans");

    public ChatWebSocketHandler(JwtTokenProvider jwt, UserService userService, PostService postService) {
        this.jwt = jwt;
        this.userService = userService;
        this.postService = postService;
    }

    // ── Per-connection state ──
    static class ChatSession {
        String sessionId;
        String username;
        String userLang;
        String userAvatar;
        boolean isGuest;
        Map<String, Object> location;
        String currentRoom;
        String partnerId;
        String partnerName;
    }

    private String uid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private boolean hasBad(String text, List<String> list) {
        String lower = text.toLowerCase();
        return list.stream().anyMatch(lower::contains);
    }

    // ── Connection lifecycle ──

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        // Extract token from query param: ws://host/ws?token=...
        String query = session.getUri() != null ? session.getUri().getQuery() : "";
        String token = extractParam(query, "token");

        Claims claims = jwt.verifyToken(token);
        if (claims == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("AUTH_REQUIRED"));
            return;
        }

        String username = jwt.getUsername(claims);
        if (userService.isBanned(username)) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("BANNED"));
            return;
        }

        ChatSession cs = new ChatSession();
        cs.sessionId  = session.getId();
        cs.username   = username;
        cs.userLang   = jwt.getLanguage(claims);
        cs.userAvatar = jwt.getAvatar(claims);
        cs.isGuest    = jwt.isGuest(claims);

        sessions.put(session.getId(), session);
        userSessionIndex.put(username, session.getId());
        chatSessions.put(session.getId(), cs);

        // ensure profile exists
        userService.getProfile(username);

        broadcastOnlineCount();
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        ChatSession cs = chatSessions.get(session.getId());
        if (cs != null) {
            cleanupRoom(cs);
            waitingQueue.remove(session.getId());
            userSessionIndex.remove(cs.username);

            // notify friends
            UserProfile p = userService.getProfile(cs.username);
            p.getFriends().forEach(f -> sendToUser(f, "friend_went_offline", Map.of("username", cs.username)));
        }
        sessions.remove(session.getId());
        chatSessions.remove(session.getId());
        broadcastOnlineCount();
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        ChatSession cs = chatSessions.get(session.getId());
        if (cs == null) return;

        @SuppressWarnings("unchecked")
        Map<String, Object> msg = mapper.readValue(message.getPayload(), Map.class);
        String type = (String) msg.get("type");
        if (type == null) return;

        switch (type) {
            case "set_location"      -> cs.location = (Map<String, Object>) msg.get("loc");
            case "join"              -> { if (cs.currentRoom == null) tryMatch(session, cs); }
            case "leave"             -> { cleanupRoom(cs); send(session, "left", Map.of()); }
            case "leave_and_find"    -> {
                cleanupRoom(cs);
                ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor();
                exec.schedule(() -> { try { tryMatch(session, cs); } catch (Exception ignored) {} exec.shutdown(); }, 800, TimeUnit.MILLISECONDS);
            }
            case "send_message"      -> handleChatMessage(session, cs, msg);
            case "typing"            -> { if (cs.currentRoom != null) sendToRoom(cs.currentRoom, cs.sessionId, "typing", Map.of()); }
            case "stop_typing"       -> { if (cs.currentRoom != null) sendToRoom(cs.currentRoom, cs.sessionId, "stop_typing", Map.of()); }
            case "signal"            -> { String to = (String) msg.get("to"); if (to != null) sendToSession(to, "signal", Map.of("from", cs.sessionId, "data", msg.get("data"))); }
            case "call_friend"       -> handleCallFriend(cs, msg);
            case "call_answer"       -> { String to = (String) msg.get("to"); sendToSession(to, "call_answered", Map.of("from", cs.sessionId, "data", msg.get("data"))); }
            case "call_reject"       -> { String to = (String) msg.get("to"); sendToSession(to, "call_rejected", Map.of("by", cs.username)); }
            case "call_ice"          -> { String to = (String) msg.get("to"); sendToSession(to, "call_ice", Map.of("from", cs.sessionId, "data", msg.get("data"))); }
            case "call_end"          -> { String to = (String) msg.get("to"); sendToSession(to, "call_ended", Map.of("by", cs.username)); }
            case "dm"                -> handleDm(cs, msg);
            case "get_dm_history"    -> handleDmHistory(session, cs, msg);
            case "friend_online_check" -> handleFriendOnlineCheck(session, cs);
            case "ai_nudity_detected"  -> {
                String roomId = (String) msg.get("roomId");
                if (roomId != null) {
                    if (!cs.isGuest) userService.addStrike(cs.username);
                    sendToRoom(roomId, cs.sessionId, "nudity_alert", Map.of());
                }
            }
        }
    }

    // ── Matchmaking ──

    private synchronized void tryMatch(WebSocketSession session, ChatSession cs) throws IOException {
        // clean dead entries from queue
        waitingQueue.removeIf(sid -> !sessions.containsKey(sid) || !sessions.get(sid).isOpen());

        if (waitingQueue.isEmpty()) {
            waitingQueue.add(session.getId());
            send(session, "waiting", Map.of());
            return;
        }

        String partnerSid = waitingQueue.poll();
        if (partnerSid.equals(session.getId())) {
            send(session, "waiting", Map.of());
            return;
        }

        WebSocketSession partnerSession = sessions.get(partnerSid);
        ChatSession partnerCs = chatSessions.get(partnerSid);
        if (partnerSession == null || !partnerSession.isOpen() || partnerCs == null) {
            tryMatch(session, cs);
            return;
        }

        String room = "r_" + uid();
        cs.currentRoom      = room; cs.partnerId = partnerSid; cs.partnerName = partnerCs.username;
        partnerCs.currentRoom = room; partnerCs.partnerId = session.getId(); partnerCs.partnerName = cs.username;

        postService.incrementMatches();

        send(partnerSession, "matched", Map.of(
                "room", room, "role", "caller",
                "partner", session.getId(), "partnerName", cs.username,
                "partnerLang", cs.userLang, "partnerAvatar", cs.userAvatar,
                "partnerLocation", cs.location != null ? cs.location : Map.of(),
                "isGuest", cs.isGuest));

        send(session, "matched", Map.of(
                "room", room, "role", "callee",
                "partner", partnerSid, "partnerName", partnerCs.username,
                "partnerLang", partnerCs.userLang, "partnerAvatar", partnerCs.userAvatar,
                "partnerLocation", partnerCs.location != null ? partnerCs.location : Map.of(),
                "isGuest", partnerCs.isGuest));
    }

    private void cleanupRoom(ChatSession cs) {
        if (cs.currentRoom == null) return;
        sendToRoom(cs.currentRoom, cs.sessionId, "partner_left", Map.of());
        ChatSession partnerCs = chatSessions.get(cs.partnerId);
        if (partnerCs != null) { partnerCs.currentRoom = null; partnerCs.partnerId = null; partnerCs.partnerName = null; }
        cs.currentRoom = null; cs.partnerId = null; cs.partnerName = null;
    }

    // ── Message handling ──

    private void handleChatMessage(WebSocketSession session, ChatSession cs, Map<String, Object> msg) {
        String text   = (String) msg.get("text");
        String roomId = (String) msg.get("roomId");
        if (text == null || roomId == null || !roomId.equals(cs.currentRoom)) return;

        String clean   = text.length() > 1000 ? text.substring(0, 1000) : text;
        boolean flagged = hasBad(clean, PROFANITY) || hasBad(clean, NUDITY_KW);
        postService.incrementMessages();

        sendToRoom(roomId, cs.sessionId, "receive_message", Map.of(
                "from", cs.sessionId, "senderName", cs.username,
                "text", clean, "flagged", flagged, "ts", System.currentTimeMillis()));

        if (flagged) send(session, "content_warning",
                Map.of("message", "⚠️ Message flagged. Repeated violations lead to a ban."));
    }

    private void handleCallFriend(ChatSession cs, Map<String, Object> msg) {
        String toUsername = (String) msg.get("toUsername");
        String sessionId  = userSessionIndex.get(toUsername);
        if (sessionId != null && sessions.containsKey(sessionId)) {
            sendToSession(sessionId, "incoming_call", Map.of(
                    "from", cs.username, "avatar", cs.userAvatar,
                    "callType", msg.getOrDefault("callType", "video"),
                    "callerId", cs.sessionId,
                    "offerData", msg.getOrDefault("offerData", Map.of())));
        } else {
            WebSocketSession self = sessions.get(cs.sessionId);
            if (self != null) send(self, "call_failed", Map.of("reason", "User is offline"));
        }
    }

    private void handleDm(ChatSession cs, Map<String, Object> msg) {
        String toUsername = (String) msg.get("toUsername");
        String text = (String) msg.get("text");
        if (text == null) return;
        String truncated = text.length() > 1000 ? text.substring(0, 1000) : text;

        UserProfile myP   = userService.getProfile(cs.username);
        UserProfile themP = userService.getProfile(toUsername);

        myP.getDmHistory().computeIfAbsent(toUsername, k -> new java.util.ArrayList<>())
                .add(new UserProfile.DirectMessage(cs.username, truncated));
        themP.getDmHistory().computeIfAbsent(cs.username, k -> new java.util.ArrayList<>())
                .add(new UserProfile.DirectMessage(cs.username, truncated));

        long ts = System.currentTimeMillis();
        if (isOnline(toUsername)) {
            sendToUser(toUsername, "dm", Map.of("from", cs.username, "avatar", cs.userAvatar, "text", truncated, "ts", ts));
        } else {
            themP.getNotifications().add(new UserProfile.Notification("dm", cs.username, cs.userAvatar, truncated.substring(0, Math.min(60, truncated.length()))));
        }
    }

    private void handleDmHistory(WebSocketSession session, ChatSession cs, Map<String, Object> msg) {
        String withUsername = (String) msg.get("withUsername");
        List<UserProfile.DirectMessage> history = userService.getProfile(cs.username).getDmHistory()
                .getOrDefault(withUsername, List.of());
        send(session, "dm_history", Map.of("withUsername", withUsername, "messages", history));
    }

    private void handleFriendOnlineCheck(WebSocketSession session, ChatSession cs) {
        UserProfile p = userService.getProfile(cs.username);
        Map<String, Boolean> statuses = new HashMap<>();
        p.getFriends().forEach(f -> statuses.put(f, isOnline(f)));
        send(session, "friend_statuses", statuses);
    }

    // ── Utilities ──

    public boolean isOnline(String username) {
        String sid = userSessionIndex.get(username);
        return sid != null && sessions.containsKey(sid) && sessions.get(sid).isOpen();
    }

    public int getOnlineCount() {
        return sessions.size();
    }

    public void sendToUser(String username, String type, Map<String, Object> data) {
        String sid = userSessionIndex.get(username);
        if (sid != null) sendToSession(sid, type, data);
    }

    public void broadcastAll(String type, Map<String, Object> data) {
        sessions.values().forEach(s -> send(s, type, data));
    }

    private void broadcastOnlineCount() {
        broadcastAll("online_count", Map.of("count", sessions.size()));
    }

    private void sendToRoom(String room, String excludeSessionId, String type, Map<String, Object> data) {
        chatSessions.forEach((sid, cs) -> {
            if (room.equals(cs.currentRoom) && !sid.equals(excludeSessionId)) {
                WebSocketSession s = sessions.get(sid);
                if (s != null) send(s, type, data);
            }
        });
    }

    private void sendToSession(String sessionId, String type, Map<String, Object> data) {
        WebSocketSession s = sessions.get(sessionId);
        if (s != null) send(s, type, data);
    }

    private void send(WebSocketSession session, String type, Object data) {
        if (session == null || !session.isOpen()) return;
        try {
            Map<String, Object> envelope = new HashMap<>(data instanceof Map ? (Map<String, Object>) data : Map.of());
            envelope.put("type", type);
            String json = mapper.writeValueAsString(envelope);
            synchronized (session) {
                session.sendMessage(new TextMessage(json));
            }
        } catch (IOException e) {
            // session closed mid-send — ignore
        }
    }

    private String extractParam(String query, String key) {
        if (query == null) return null;
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) return kv[1];
        }
        return null;
    }
}
