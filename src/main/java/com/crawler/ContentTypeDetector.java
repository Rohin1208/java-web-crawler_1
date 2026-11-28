package com.crawler;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class ContentTypeDetector {
//Defines the 5 possible webpage categories. The label and toString() allow the program to display readable labels.
    public enum ContentType {
        NEWS_ARTICLE("News article"),
        BLOG_POST("Blog post"),
        ARTICLE("Article"),
        PRODUCT_PAGE("Product page"),
        GENERAL("General webpage");

        private final String label;

        ContentType(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final int PRODUCT_THRESHOLD = 3;
    private static final int ARTICLE_THRESHOLD = 2;

    private static final Pattern DATED_PATH = Pattern.compile("/(19|20)\\d{2}/(0?[1-9]|1[0-2])(/|$)");

    private static final List<String> PRODUCT_SEGMENTS = List.of("product", "products", "dp", "item", "itm");
    private static final List<String> NEWS_SEGMENTS = List.of("news", "story", "stories");
    private static final List<String> BLOG_SEGMENTS = List.of("blog", "blogs", "post", "posts");
    private static final List<String> BLOG_HOSTS = List.of(
            "medium.com", "substack.com", "wordpress.com", "blogspot.com", "dev.to", "hashnode.dev");
// DATED_PATH – detects URLs containing a year and month, such as /2025/08/.
// PRODUCT_SEGMENTS – URL segments like product, item, dp.
// NEWS_SEGMENTS – segments like news, story.
// BLOG_SEGMENTS – segments like blog, post.
// BLOG_HOSTS – known blogging platforms such as Medium and Substack.

    public static ContentType detect(String url, ContentExtractor.PageContent content) {
        URI uri = parse(url);
        String host = uri == null || uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri == null || uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        List<String> segments = Arrays.asList(path.split("/"));
        Map<String, String> metadata = content.metadata();

        int product = productScore(segments, metadata);
        int article = articleScore(metadata);
        int news = newsScore(segments, path, metadata);
        int blog = blogScore(segments, host);

        if (product >= PRODUCT_THRESHOLD) {
            return ContentType.PRODUCT_PAGE;
        }

        if (blog > news && article >= 1) {
            return ContentType.BLOG_POST;
        }

        if (news > blog && news + article >= ARTICLE_THRESHOLD) {
            return ContentType.NEWS_ARTICLE;
        }

        if (article >= ARTICLE_THRESHOLD) {
            return ContentType.ARTICLE;
        }

        return ContentType.GENERAL;
    }

    private static int productScore(List<String> segments, Map<String, String> metadata) {
        int score = 0;

        if (metadata.containsKey("product:price:amount") || metadata.containsKey("og:price:amount")) {
            score += 3;
        }
        if (metadata.getOrDefault("og:type", "").toLowerCase(Locale.ROOT).contains("product")) {
            score += 2;
        }
        if (metadata.containsKey("product:price:currency")) {
            score += 1;
        }
        if (containsAny(segments, PRODUCT_SEGMENTS)) {
            score += 1;
        }

        return score;
    }

    private static int articleScore(Map<String, String> metadata) {
        int score = 0;

        if (metadata.containsKey("article:published_time")) {
            score += 1;
        }
        if (metadata.getOrDefault("og:type", "").equalsIgnoreCase("article")) {
            score += 1;
        }
        if (metadata.containsKey("author") || metadata.containsKey("article:author")) {
            score += 1;
        }

        return score;
    }

    private static int newsScore(List<String> segments, String path, Map<String, String> metadata) {
        int score = 0;

        if (containsAny(segments, NEWS_SEGMENTS)) {
            score += 2;
        }
        if (DATED_PATH.matcher(path).find()) {
            score += 1;
        }
        if (metadata.containsKey("news_keywords")) {
            score += 2;
        }

        return score;
    }

    private static int blogScore(List<String> segments, String host) {
        int score = 0;

        if (containsAny(segments, BLOG_SEGMENTS)) {
            score += 2;
        }
        for (String blogHost : BLOG_HOSTS) {
            if (host.equals(blogHost) || host.endsWith("." + blogHost)) {
                score += 2;
                break;
            }
        }

        return score;
    }

    private static boolean containsAny(List<String> segments, List<String> candidates) {
        for (String segment : segments) {
            if (candidates.contains(segment)) {
                return true;
            }
        }
        return false;
    }

    private static URI parse(String url) {
        try {
            return URI.create(url);
        } catch (Exception e) {
            return null;
        }
    }
}