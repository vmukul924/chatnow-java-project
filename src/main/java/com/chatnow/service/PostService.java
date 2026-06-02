package com.chatnow.service;

import com.chatnow.model.Post;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mirrors:
 *   const posts = []
 *   const stats = { totalMatches, totalMessages }
 */
@Service
public class PostService {

    private final List<Post> posts = new CopyOnWriteArrayList<>();
    private final List<com.chatnow.model.Report> reports = new CopyOnWriteArrayList<>();

    private final AtomicLong totalMatches  = new AtomicLong(0);
    private final AtomicLong totalMessages = new AtomicLong(0);
    private final AtomicInteger reportCounter = new AtomicInteger(0);

    private String uid() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** /api/post/create */
    public Post createPost(String author, String avatar, String content) {
        Post post = new Post();
        post.setId(uid());
        post.setAuthor(author);
        post.setAvatar(avatar);
        post.setContent(content.length() > 500 ? content.substring(0, 500) : content);
        post.setTs(System.currentTimeMillis());
        posts.add(0, post);  // unshift equivalent
        return post;
    }

    /** /api/post/like - toggle like */
    public Map<String, Object> toggleLike(String postId, String username) {
        Post post = posts.stream().filter(p -> p.getId().equals(postId)).findFirst()
                .orElse(null);
        if (post == null) return null;

        boolean added;
        if (post.getLikes().contains(username)) {
            post.getLikes().remove(username);
            added = false;
        } else {
            post.getLikes().add(username);
            added = true;
        }
        return Map.of("likes", post.getLikes().size(), "liked", added);
    }

    /** /api/post/comment */
    public Post.Comment addComment(String postId, String author, String avatar, String text) {
        Post post = posts.stream().filter(p -> p.getId().equals(postId)).findFirst()
                .orElse(null);
        if (post == null) return null;

        Post.Comment c = new Post.Comment();
        c.setId(uid());
        c.setAuthor(author);
        c.setAvatar(avatar);
        c.setText(text.length() > 300 ? text.substring(0, 300) : text);
        c.setTs(System.currentTimeMillis());
        post.getComments().add(c);
        return c;
    }

    /** /api/feed */
    public List<Post> getFeed() {
        return posts.size() > 50 ? posts.subList(0, 50) : new ArrayList<>(posts);
    }

    /** Report creation */
    public com.chatnow.model.Report addReport(String reporter, String reportedUsername,
                                               String reason, String details) {
        com.chatnow.model.Report r = new com.chatnow.model.Report();
        r.setId(reportCounter.incrementAndGet());
        r.setReporter(reporter);
        r.setReportedUsername(reportedUsername);
        r.setReason(reason);
        r.setDetails(details != null ? details.substring(0, Math.min(500, details.length())) : "");
        r.setTs(new java.util.Date().toInstant().toString());
        r.setStatus("pending");
        reports.add(r);
        return r;
    }

    public List<com.chatnow.model.Report> getReports() {
        return Collections.unmodifiableList(reports);
    }

    // Stats
    public void incrementMatches()  { totalMatches.incrementAndGet(); }
    public void incrementMessages() { totalMessages.incrementAndGet(); }
    public long getTotalMatches()   { return totalMatches.get(); }
    public long getTotalMessages()  { return totalMessages.get(); }
}
