package com.chatnow.controller;

import com.chatnow.model.UserProfile;
import com.chatnow.security.JwtTokenProvider;
import com.chatnow.service.UserService;
import com.chatnow.websocket.ChatWebSocketHandler;
import io.jsonwebtoken.Claims;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Mirrors profile, friend, follow, and notification endpoints from server.js
 */
@RestController
@RequestMapping("/api")
public class ProfileController {

    private final UserService userService;
    private final JwtTokenProvider jwt;
    private final ChatWebSocketHandler wsHandler;

    public ProfileController(UserService userService, JwtTokenProvider jwt,
                             ChatWebSocketHandler wsHandler) {
        this.userService = userService;
        this.jwt = jwt;
        this.wsHandler = wsHandler;
    }

    // ── PROFILE ──

    @GetMapping("/profile/{username}")
    public ResponseEntity<?> getProfile(@PathVariable String username) {
        UserProfile p = userService.getProfile(username);
        return ResponseEntity.ok(Map.of(
                "username",       username,
                "avatar",         p.getAvatar(),
                "language",       p.getLanguage(),
                "bio",            p.getBio(),
                "joinedAt",       p.getJoinedAt(),
                "friendCount",    p.getFriends().size(),
                "followerCount",  p.getFollowers().size(),
                "followingCount", p.getFollowing().size(),
                "postCount",      p.getPostIds().size(),
                "isOnline",       wsHandler.isOnline(username),
                "isGuest",        p.isGuest()
        ));
    }

    @PostMapping("/profile/update")
    public ResponseEntity<?> updateProfile(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        UserProfile p = userService.getProfile(jwt.getUsername(claims));
        if (body.containsKey("bio"))    p.setBio(body.get("bio").substring(0, Math.min(150, body.get("bio").length())));
        if (body.containsKey("avatar")) p.setAvatar(body.get("avatar"));
        return ResponseEntity.ok(Map.of("success", true));
    }

    // ── FRIENDS ──

    @PostMapping("/friend/request")
    public ResponseEntity<?> friendRequest(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        if (jwt.isGuest(claims)) return ResponseEntity.status(403).body(Map.of("error", "Guests cannot add friends"));

        String me = jwt.getUsername(claims);
        String toUser = body.get("toUsername");
        if (me.equals(toUser)) return ResponseEntity.badRequest().body(Map.of("error", "Cannot add yourself"));

        UserProfile myP   = userService.getProfile(me);
        UserProfile themP = userService.getProfile(toUser);

        if (myP.getFriends().contains(toUser)) return ResponseEntity.badRequest().body(Map.of("error", "Already friends"));
        if (myP.getSentRequests().contains(toUser)) return ResponseEntity.badRequest().body(Map.of("error", "Request already sent"));

        myP.getSentRequests().add(toUser);
        themP.getFriendRequests().add(new UserProfile.FriendRequest(me, jwt.getAvatar(claims)));
        themP.getNotifications().add(new UserProfile.Notification("freq", me, jwt.getAvatar(claims), null));

        wsHandler.sendToUser(toUser, "friend_request", Map.of("from", me, "avatar", jwt.getAvatar(claims)));
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/friend/accept")
    public ResponseEntity<?> friendAccept(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        String me = jwt.getUsername(claims);
        String from = body.get("fromUsername");

        UserProfile myP   = userService.getProfile(me);
        UserProfile themP = userService.getProfile(from);

        myP.getFriendRequests().removeIf(r -> r.getFrom().equals(from));
        if (!myP.getFriends().contains(from)) myP.getFriends().add(from);
        themP.getSentRequests().remove(me);
        if (!themP.getFriends().contains(me)) themP.getFriends().add(me);
        themP.getNotifications().add(new UserProfile.Notification("facc", me, jwt.getAvatar(claims), null));

        wsHandler.sendToUser(from, "friend_accepted", Map.of("by", me, "avatar", jwt.getAvatar(claims)));
        return ResponseEntity.ok(Map.of("success", true, "friends", myP.getFriends()));
    }

    @PostMapping("/friend/decline")
    public ResponseEntity<?> friendDecline(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        UserProfile myP = userService.getProfile(jwt.getUsername(claims));
        myP.getFriendRequests().removeIf(r -> r.getFrom().equals(body.get("fromUsername")));
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/friend/remove")
    public ResponseEntity<?> friendRemove(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        String me   = jwt.getUsername(claims);
        String them = body.get("username");
        userService.getProfile(me).getFriends().remove(them);
        userService.getProfile(them).getFriends().remove(me);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @GetMapping("/friends/{token}")
    public ResponseEntity<?> getFriends(@PathVariable String token) {
        Claims claims = jwt.verifyToken(token);
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        UserProfile myP = userService.getProfile(jwt.getUsername(claims));
        List<Map<String, Object>> list = myP.getFriends().stream().map(f -> {
            UserProfile p = userService.getProfile(f);
            return Map.<String, Object>of("username", f, "avatar", p.getAvatar(), "online", wsHandler.isOnline(f));
        }).collect(Collectors.toList());

        return ResponseEntity.ok(Map.of("friends", list, "requests", myP.getFriendRequests()));
    }

    // ── FOLLOW ──

    @PostMapping("/follow")
    public ResponseEntity<?> follow(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null || jwt.isGuest(claims))
            return ResponseEntity.status(403).body(Map.of("error", "Not allowed"));

        String me = jwt.getUsername(claims);
        String them = body.get("username");
        UserProfile myP   = userService.getProfile(me);
        UserProfile themP = userService.getProfile(them);

        if (!myP.getFollowing().contains(them)) {
            myP.getFollowing().add(them);
            themP.getFollowers().add(me);
        }
        wsHandler.sendToUser(them, "new_follower", Map.of("from", me, "avatar", jwt.getAvatar(claims)));
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/unfollow")
    public ResponseEntity<?> unfollow(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        String me = jwt.getUsername(claims);
        String them = body.get("username");
        userService.getProfile(me).getFollowing().remove(them);
        userService.getProfile(them).getFollowers().remove(me);
        return ResponseEntity.ok(Map.of("success", true));
    }

    // ── NOTIFICATIONS ──

    @GetMapping("/notifications/{token}")
    public ResponseEntity<?> getNotifications(@PathVariable String token) {
        Claims claims = jwt.verifyToken(token);
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        List<UserProfile.Notification> all = userService.getProfile(jwt.getUsername(claims)).getNotifications();
        int from = Math.max(0, all.size() - 50);
        List<UserProfile.Notification> recent = new java.util.ArrayList<>(all.subList(from, all.size()));
        java.util.Collections.reverse(recent);
        return ResponseEntity.ok(Map.of("notifications", recent));
    }

    @PostMapping("/notifications/read")
    public ResponseEntity<?> markRead(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        userService.getProfile(jwt.getUsername(claims)).getNotifications()
                .forEach(n -> n.setRead(true));
        return ResponseEntity.ok(Map.of("success", true));
    }
}
