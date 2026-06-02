package com.chatnow.model;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class Post {

    private String id;
    private String author;
    private String avatar;
    private String content;
    private long ts;
    private final List<String> likes     = new CopyOnWriteArrayList<>();
    private final List<Comment> comments = new CopyOnWriteArrayList<>();

    public String getId()              { return id; }
    public void setId(String v)        { this.id = v; }
    public String getAuthor()          { return author; }
    public void setAuthor(String v)    { this.author = v; }
    public String getAvatar()          { return avatar; }
    public void setAvatar(String v)    { this.avatar = v; }
    public String getContent()         { return content; }
    public void setContent(String v)   { this.content = v; }
    public long getTs()                { return ts; }
    public void setTs(long v)          { this.ts = v; }
    public List<String> getLikes()     { return likes; }
    public List<Comment> getComments() { return comments; }

    public static class Comment {
        private String id;
        private String author;
        private String avatar;
        private String text;
        private long ts;

        public String getId()            { return id; }
        public void setId(String v)      { this.id = v; }
        public String getAuthor()        { return author; }
        public void setAuthor(String v)  { this.author = v; }
        public String getAvatar()        { return avatar; }
        public void setAvatar(String v)  { this.avatar = v; }
        public String getText()          { return text; }
        public void setText(String v)    { this.text = v; }
        public long getTs()              { return ts; }
        public void setTs(long v)        { this.ts = v; }
    }
}
