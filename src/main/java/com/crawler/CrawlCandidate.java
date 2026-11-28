package com.crawler;

public class CrawlCandidate {

    private final String url;
    private final String anchorText;
    private final double priorityScore;
    private final long order;

    public CrawlCandidate(String url, String anchorText, double priorityScore, long order) {
        this.url = url;
        this.anchorText = anchorText;
        this.priorityScore = priorityScore;
        this.order = order;
    }

    public String url() {
        return url;
    }

    public String anchorText() {
        return anchorText;
    }

    public double priorityScore() {
        return priorityScore;
    }

    public long order() {
        return order;
    }
}