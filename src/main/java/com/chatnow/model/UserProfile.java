package com.chatnow.model;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class UserProfile {

    private String username;
    private String passHash;
    private String bio = "";
    private String avatar = "👤";
    private String language = "en";
    private boolean guest = false;
    private long joinedAt = System.currentTimeMillis();
    private int strikes = 0;

    private final List<String> friends              = Collections.synchronizedList(new ArrayList<>());
    private final List<FriendRequest> friendRequests = Collections.synchronizedList(new ArrayList<>());
    private final List<String> sentRequests         = Collections.synchronizedList(new ArrayList<>());
    private final List<String> followers            = Collections.synchronizedList(new ArrayList<>());
    private final List<String> following            = Collections.synchronizedList(new ArrayList<>());
    private final List<String> postIds              = Collections.synchronizedList(new ArrayList<>());
    private final List<Notification> notifications  = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, List<DirectMessage>> dmHistory = new ConcurrentHashMap<>();

    // Getters & Setters
    public String getUsername()              { return username; }
    public void setUsername(String v)        { this.username = v; }
    public String getPassHash()              { return passHash; }
    public void setPassHash(String v)        { this.passHash = v; }
    public String getBio()                   { return bio; }
    public void setBio(String v)             { this.bio = v; }
    public String getAvatar()                { return avatar; }
    public void setAvatar(String v)          { this.avatar = v; }
    public String getLanguage()              { return language; }
    public void setLanguage(String v)        { this.language = v; }
    public boolean isGuest()                 { return guest; }
    public void setGuest(boolean v)          { this.guest = v; }
    public long getJoinedAt()                { return joinedAt; }
    public void setJoinedAt(long v)          { this.joinedAt = v; }
    public int getStrikes()                  { return strikes; }
    public void setStrikes(int v)            { this.strikes = v; }

    public List<String> getFriends()                           { return friends; }
    public List<FriendRequest> getFriendRequests()             { return friendRequests; }
    public List<String> getSentRequests()                      { return sentRequests; }
    public List<String> getFollowers()                         { return followers; }
    public List<String> getFollowing()                         { return following; }
    public List<String> getPostIds()                           { return postIds; }
    public List<Notification> getNotifications()               { return notifications; }
    public Map<String, List<DirectMessage>> getDmHistory()     { return dmHistory; }

    // ── Inner classes ──

    public static class FriendRequest {
        private String from;
        private String avatar;
        private long ts;

        public FriendRequest(String from, String avatar) {
            this.from = from;
            this.avatar = avatar;
            this.ts = System.currentTimeMillis();
        }
        public String getFrom()   { return from; }
        public String getAvatar() { return avatar; }
        public long getTs()       { return ts; }
    }

    public static class Notification {
        private String type;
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
        public String getType()    { return type; }
        public String getFrom()    { return from; }
        public String getAvatar()  { return avatar; }
        public String getText()    { return text; }
        public long getTs()        { return ts; }
        public boolean isRead()    { return read; }
        public void setRead(boolean v) { this.read = v; }
    }

    public static class DirectMessage {
        private String from;
        private String text;
        private long ts;

        public DirectMessage(String from, String text) {
            this.from = from;
            this.text = text;
            this.ts = System.currentTimeMillis();
        }
        public String getFrom() { return from; }
        public String getText() { return text; }
        public long getTs()     { return ts; }
    }
}
