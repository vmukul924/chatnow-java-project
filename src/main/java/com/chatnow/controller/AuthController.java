package com.chatnow.controller;

import com.chatnow.model.UserProfile;
import com.chatnow.security.JwtTokenProvider;
import com.chatnow.service.UserService;
import io.jsonwebtoken.Claims;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

/**
 * Mirrors /api/register, /api/login, /api/guest, /api/verify from server.js
 */
@RestController
@RequestMapping("/api")
public class AuthController {

    private final UserService userService;
    private final JwtTokenProvider jwt;

    public AuthController(UserService userService, JwtTokenProvider jwt) {
        this.userService = userService;
        this.jwt = jwt;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        String language = body.getOrDefault("language", "en");
        String avatar   = body.getOrDefault("avatar", "🎭");

        if (username == null || username.isBlank() || password == null || password.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "Username & password required"));
        if (username.length() < 3 || username.length() > 20)
            return ResponseEntity.badRequest().body(Map.of("error", "Username must be 3-20 chars"));
        if (!username.matches("[a-zA-Z0-9_]+"))
            return ResponseEntity.badRequest().body(Map.of("error", "Letters, numbers, underscores only"));
        if (password.length() < 6)
            return ResponseEntity.badRequest().body(Map.of("error", "Password min 6 chars"));
        if (userService.profileExists(username) ||
                userService.findByUsernameCaseInsensitive(username).isPresent())
            return ResponseEntity.status(409).body(Map.of("error", "Username taken"));

        UserProfile profile = userService.getProfile(username);
        profile.setPassHash(userService.sha(password));
        profile.setUsername(username);
        profile.setLanguage(language);
        profile.setAvatar(avatar);
        profile.setGuest(false);

        String token = jwt.createToken(username, language, avatar, false);
        return ResponseEntity.ok(Map.of(
                "token", token, "username", username,
                "language", language, "avatar", avatar, "isGuest", false));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        if (username == null || password == null)
            return ResponseEntity.badRequest().body(Map.of("error", "Fill all fields"));

        String hashed = userService.sha(password);

        // exact match first
        UserProfile profile = null;
        String resolvedName = username;

        if (userService.profileExists(username)) {
            UserProfile p = userService.getProfile(username);
            if (hashed.equals(p.getPassHash())) profile = p;
        }

        // case-insensitive fallback
        if (profile == null) {
            Optional<UserProfile> found = userService.findByUsernameCaseInsensitive(username);
            if (found.isPresent() && hashed.equals(found.get().getPassHash())) {
                profile = found.get();
                resolvedName = profile.getUsername();
            }
        }

        if (profile == null)
            return ResponseEntity.status(401).body(Map.of("error", "Invalid username or password"));
        if (userService.isBanned(resolvedName))
            return ResponseEntity.status(403).body(Map.of("error", "Account banned"));

        String token = jwt.createToken(resolvedName, profile.getLanguage(), profile.getAvatar(), false);
        return ResponseEntity.ok(Map.of(
                "token", token, "username", resolvedName,
                "language", profile.getLanguage(), "avatar", profile.getAvatar(), "isGuest", false));
    }

    @PostMapping("/guest")
    public ResponseEntity<?> guest(@RequestBody Map<String, String> body) {
        String language = body.getOrDefault("language", "en");
        String username = "Guest_" + (int)(Math.random() * 99999);

        UserProfile profile = userService.getProfile(username);
        profile.setLanguage(language);
        profile.setAvatar("👤");
        profile.setGuest(true);

        String token = jwt.createToken(username, language, "👤", true);
        return ResponseEntity.ok(Map.of(
                "token", token, "username", username,
                "language", language, "avatar", "👤", "isGuest", true));
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestBody Map<String, String> body) {
        Claims claims = jwt.verifyToken(body.get("token"));
        if (claims == null) return ResponseEntity.status(401).body(Map.of("valid", false));
        return ResponseEntity.ok(Map.of(
                "valid", true,
                "username", jwt.getUsername(claims),
                "language", jwt.getLanguage(claims),
                "avatar",   jwt.getAvatar(claims),
                "isGuest",  jwt.isGuest(claims)));
    }
}
