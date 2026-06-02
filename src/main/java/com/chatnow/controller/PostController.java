package com.chatnow.controller;

import com.chatnow.model.Post;
import com.chatnow.model.Report;
import com.chatnow.model.UserProfile;
import com.chatnow.security.JwtTokenProvider;
import com.chatnow.service.PostService;
import com.chatnow.service.TranslationService;
import com.chatnow.service.UserService;
import com.chatnow.websocket.ChatWebSocketHandler;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * Covers: /api/post/*, /api/feed, /api/translate, /api/report,
 *         /api/location, /api/stats, /api/admin/reports
 */
@RestController
@RequestMapping("/api")
public class PostController {

    private final UserService userService;
    private final PostService postService;
    private final TranslationService translationService;
    private final JwtTokenProvider jwt;
    private final ChatWebSocketHandler wsHandler;

    @Value("${app.admin.key}")
    private String adminKey;

    public PostController(UserService userService, PostService postService,
                          TranslationService translationService, JwtTokenProvider jwt,
                          ChatWebSocketHandler wsHandler) {
        this.userService = userService;
        this.postService = postService;
        this.translationService = translationService;
        this.jwt = jwt;
        this.wsHandler = wsHandler;
    }

    // ── POSTS ──

    @PostMapping("/post/create")
    public ResponseEntity<?> createPost(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        String content = body.get("content");
        if (content == null || content.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "Content required"));

        String username = jwt.getUsername(claims);
        UserProfile p = userService.getProfile(username);
        Post post = postService.createPost(username, p.getAvatar(), content);
        p.getPostIds().add(post.getId());
        return ResponseEntity.ok(Map.of("success", true, "post", post));
    }

    @PostMapping("/post/like")
    public ResponseEntity<?> likePost(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        Map<String, Object> result = postService.toggleLike(body.get("postId"), jwt.getUsername(claims));
        if (result == null) return ResponseEntity.status(404).body(Map.of("error", "Not found"));
        return ResponseEntity.ok(Map.of("success", true, "likes", result.get("likes"), "liked", result.get("liked")));
    }

    @PostMapping("/post/comment")
    public ResponseEntity<?> comment(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));
        String username = jwt.getUsername(claims);
        UserProfile p = userService.getProfile(username);
        Post.Comment c = postService.addComment(body.get("postId"), username, p.getAvatar(), body.get("text"));
        if (c == null) return ResponseEntity.status(404).body(Map.of("error", "Not found"));
        return ResponseEntity.ok(Map.of("success", true, "comment", c));
    }

    @GetMapping("/feed")
    public ResponseEntity<?> feed() {
        return ResponseEntity.ok(Map.of("posts", postService.getFeed()));
    }

    // ── TRANSLATE ──

    @PostMapping("/translate")
    public ResponseEntity<?> translate(@RequestBody Map<String, String> body) {
        String text = body.get("text");
        String from = body.get("from");
        String to   = body.get("to");
        String translated = translationService.translate(text, from, to);
        return ResponseEntity.ok(Map.of("translated", translated != null ? translated : text));
    }

    // ── REPORT ──

    @PostMapping("/report")
    public ResponseEntity<?> report(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("reporterToken"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("error", "Unauthorized"));

        Report r = postService.addReport(
                jwt.getUsername(claims),
                body.get("reportedUsername"),
                body.get("reason"),
                body.get("details"));

        Object strikeResult = userService.addStrike(body.get("reportedUsername"));
        if ("banned".equals(strikeResult)) {
            wsHandler.broadcastAll("user_banned", Map.of("username", body.get("reportedUsername")));
        }
        return ResponseEntity.ok(Map.of("success", true, "reportId", r.getId()));
    }

    // ── LOCATION ──

    @GetMapping("/location")
    public ResponseEntity<?> location(HttpServletRequest request) {
        try {
            String forwarded = request.getHeader("X-Forwarded-For");
            String ip = forwarded != null ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
            RestTemplate rt = new RestTemplate();
            @SuppressWarnings("unchecked")
            Map<String, Object> data = rt.getForObject(
                    "http://ip-api.com/json/" + ip + "?fields=country,countryCode,city", Map.class);
            if (data != null && data.containsKey("country")) {
                return ResponseEntity.ok(Map.of(
                        "country",     data.get("country"),
                        "countryCode", data.get("countryCode"),
                        "city",        data.getOrDefault("city", "")));
            }
        } catch (Exception ignored) {}
        return ResponseEntity.ok(Map.of("country", "Unknown", "countryCode", "XX", "city", ""));
    }

    // ── STATS ──

    @GetMapping("/stats")
    public ResponseEntity<?> stats() {
        return ResponseEntity.ok(Map.of(
                "onlineUsers",    wsHandler.getOnlineCount(),
                "totalMatches",   postService.getTotalMatches(),
                "totalMessages",  postService.getTotalMessages()));
    }

    // ── ADMIN ──

    @GetMapping("/admin/reports")
    public ResponseEntity<?> adminReports(@RequestParam String key) {
        if (!adminKey.equals(key)) return ResponseEntity.status(403).body(Map.of("error", "Forbidden"));
        return ResponseEntity.ok(Map.of(
                "reports",     postService.getReports(),
                "bannedUsers", userService.getBanned(),
                "stats",       Map.of("totalMatches", postService.getTotalMatches(),
                                      "totalMessages", postService.getTotalMessages())));
    }
}
