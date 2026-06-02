package com.chatnow.model;

import lombok.Data;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory user profile — mirrors the profile object from Node.js server.js.
 * All fields are thread-safe collections (ConcurrentHashMap / synchronizedList).
 */
@Data
public class UserProfile {

    private String username;
    private String passHash;
    private String bio = "";
    private String avatar = "👤";
    private String language = "en";
    private boolean guest = false;
    private long joinedAt = System.currentTimeMillis();
    private int strikes = 0;

    // Social graph
    private final List<String> friends         = Collections.synchronizedList(new ArrayList<>());
    private final List<FriendRequest> friendRequests = Collections.synchronizedList(new ArrayList<>());
    private final List<String> sentRequests    = Collections.synchronizedList(new ArrayList<>());
    private final List<String> followers       = Collections.synchronizedList(new ArrayList<>());
    private final List<String> following       = Collections.synchronizedList(new ArrayList<>());

    // Posts
    private final List<String> postIds         = Collections.synchronizedList(new ArrayList<>());

    // Notifications
    private final List<Notification> notifications = Collections.synchronizedList(new ArrayList<>());

    // DM history: key = partner username
    private final Map<String, List<DirectMessage>> dmHistory = new ConcurrentHashMap<>();

    @Data
    public static class FriendRequest {
        private String from;
        private String avatar;
        private long ts;

        public FriendRequest(String from, String avatar) {
            this.from = from;
            this.avatar = avatar;
            this.ts = System.currentTimeMillis();
        }
    }

    @Data
    public static class Notification {
        private String type;  // freq, facc, dm, etc.
        private String from;
        private String avatar;
        private String text;
        private long ts;
        private boolean read = false;

        public Notification(String type, String from, String avatar, String text) {
            this.type = type;
            this.from = from;
            this.avatar = avatar;
            this.text = text;
            this.ts = System.currentTimeMillis();
        }
    }

    @Data
    public static class DirectMessage {
        private String from;
        private String text;
        private long ts;

        public DirectMessage(String from, String text) {
            this.from = from;
            this.text = text;
            this.ts = System.currentTimeMillis();
        }
    }
}
