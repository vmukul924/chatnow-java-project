package com.chatnow.model;

import lombok.Data;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

@Data
public class Post {

    private String id;
    private String author;
    private String avatar;
    private String content;
    private long ts;
    private final List<String> likes    = new CopyOnWriteArrayList<>();
    private final List<Comment> comments = new CopyOnWriteArrayList<>();

    @Data
    public static class Comment {
        private String id;
        private String author;
        private String avatar;
        private String text;
        private long ts;
    }
}
