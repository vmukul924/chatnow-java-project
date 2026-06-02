package com.chatnow.service;

import com.chatnow.model.UserProfile;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mirrors the in-memory data structures and helpers from server.js:
 *   - profiles Map
 *   - banned Set
 *   - sha() helper
 *   - addStrike() helper
 *   - getProfile() helper
 */
@Service
public class UserService {

    // profiles Map → username : UserProfile
    private final Map<String, UserProfile> profiles = new ConcurrentHashMap<>();

    // banned Set
    private final Set<String> banned = ConcurrentHashMap.newKeySet();

    /** Equivalent to: const sha = s => crypto.createHash('sha256').update(s).digest('hex') */
    public String sha(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 failed", e);
        }
    }

    /** Equivalent to: function getProfile(username) { ... profiles.set / profiles.get } */
    public UserProfile getProfile(String username) {
        return profiles.computeIfAbsent(username, u -> {
            UserProfile p = new UserProfile();
            p.setUsername(u);
            return p;
        });
    }

    public boolean profileExists(String username) {
        return profiles.containsKey(username);
    }

    /** Case-insensitive username lookup */
    public Optional<UserProfile> findByUsernameCaseInsensitive(String username) {
        return profiles.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(username))
                .map(Map.Entry::getValue)
                .findFirst();
    }

    public boolean isBanned(String username) {
        return banned.contains(username);
    }

    public void ban(String username) {
        banned.add(username);
    }

    /** Equivalent to: function addStrike(username) { p.strikes++; if >= 3 → banned } */
    public Object addStrike(String username) {
        UserProfile p = getProfile(username);
        p.setStrikes(p.getStrikes() + 1);
        if (p.getStrikes() >= 3) {
            ban(username);
            return "banned";
        }
        return p.getStrikes();
    }

    public Set<String> getBanned() {
        return Collections.unmodifiableSet(banned);
    }

    public Map<String, UserProfile> getAllProfiles() {
        return Collections.unmodifiableMap(profiles);
    }
}
