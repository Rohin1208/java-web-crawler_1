package com.crawler;

import java.net.URI;
import java.util.List;
import java.util.Map;

public class UrlRelevanceEstimator {

    private static final double MAX_PROXY_SCORE = 0.35 + 0.20;
    private static final double LINK_WEIGHT = 0.7;
// 70% importance is given to the relevance of the link itself.
// That means the URL path and anchor text are the main indicators of relevance.
    private static final double PARENT_WEIGHT = 0.3;
// 30% importance is given to the relevance of the page that discovered this link.
    public static double estimate(String topic, String url, String anchorText) {
        String anchor = anchorText == null ? "" : anchorText.trim();

        ContentExtractor.PageContent proxy = new ContentExtractor.PageContent(
                url,
                anchor,
                "",
                Map.of(),
                List.of(pathOf(url)),
                List.of(),
                List.of(),
                List.of());

        double score = RelevanceScorer.score(topic, proxy) / MAX_PROXY_SCORE;

        return Math.max(0.0, Math.min(1.0, score));
    }

    public static double estimate(String topic, String url, String anchorText, double parentRelevance) {
        double linkScore = estimate(topic, url, anchorText);
        double parent = Math.max(0.0, Math.min(1.0, parentRelevance));

        return Math.max(0.0, Math.min(1.0, LINK_WEIGHT * linkScore + PARENT_WEIGHT * parent));
    }

    private static String pathOf(String url) {
        try {
            String path = URI.create(url).getPath();
            return path == null ? "" : path;
        } catch (Exception e) {
            return "";
        }
    }
}