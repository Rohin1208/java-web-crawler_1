package com.crawler;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.Scanner;
import java.util.Set;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.CompletionService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

public class Main {

        private static final int MAX_PAGES = 20;
        private static final int MAX_DISCOVERED_URLS = 300;
        private static final long DELAY_MS = 500;

        private static final int THREAD_COUNT = 4;

        private static final AtomicLong LAST_REQUEST_TIME = new AtomicLong(0);

        private static final String USER_AGENT = "StudentWebCrawler/1.0 (contact: your-email@example.com)";

        private static final String[] BLOCKED_EXTENSIONS = {
                        ".png", ".jpg", ".jpeg", ".gif", ".svg", ".webp", ".ico",
                        ".pdf", ".zip", ".gz", ".css", ".js",
                        ".mp3", ".mp4", ".avi", ".woff", ".woff2", ".ttf"
        };

        private static final String BLOCKED_NAMESPACES = "(?i)/wiki/(Special|Template|Template_talk|Wikipedia|Talk|User|"
                        + "User_talk|Help|Category|File|Portal|Draft|Module|MediaWiki|"
                        + "Book|TimedText):.*";

        private static final HttpClient client = HttpClient.newBuilder()
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(Duration.ofSeconds(10))
                        .build();

        private record FetchResult(
                        HttpResponse<String> response,
                        long responseTimeMs) {
        }

        private record PageFetch(
                        CrawlCandidate candidate,
                        FetchResult result) {
        }

        public static void main(String[] args) {
                try (Scanner scanner = new Scanner(System.in)) {
                        System.out.println("Enter starting URL:");

                        String startUrl = normalizeUrl(scanner.nextLine().trim());

                        if (startUrl == null) {
                                System.out.println("Invalid URL!");
                                return;
                        }

                        System.out.println("Enter search topic:");

                        String topic = scanner.nextLine().trim();

                        if (topic.isEmpty()) {
                                System.out.println("Topic cannot be empty!");
                                return;
                        }

                        String startHost = URI.create(startUrl).getHost();//en.wikipedia.org

                        System.out.println("\nStarting crawler...");
                        System.out.println("Starting URL: " + startUrl);
                        System.out.println("Domain: " + startHost);
                        System.out.println("Search Topic: " + topic);

                        crawl(startUrl, startHost, topic);
                }
        }

        //This method is responsible for fetching the webpage from the internet.
        private static FetchResult fetchPage(String url)
                        throws IOException, InterruptedException {

                HttpRequest request = HttpRequest.newBuilder()
                                .uri(URI.create(url))
                                .timeout(Duration.ofSeconds(15))
                                .header("User-Agent", USER_AGENT)
                                .header("Accept", "text/html")
                                .GET()
                                .build();

                waitForRequestSlot();//Before sending the HTTP request, the crawler calls the rate-limiting mechanism

                long requestStart = System.nanoTime();//System.nanoTime() is used for measuring elapsed time.

                HttpResponse<String> response = client.send(
                                request,
                                HttpResponse.BodyHandlers.ofString());

                long responseTimeMs = (System.nanoTime() - requestStart) / 1_000_000;

                return new FetchResult(response, responseTimeMs);
        }

        //This method controls when requests can begin.
        //each thread starts after 500 ms of 1 thread
        private static void waitForRequestSlot() throws InterruptedException {
                while (true) {
                        long now = System.nanoTime();
                        long previous = LAST_REQUEST_TIME.get();

                        long nextAllowed = Math.max(
                                        now,
                                        previous + Duration.ofMillis(DELAY_MS).toNanos());

                        if (LAST_REQUEST_TIME.compareAndSet(previous, nextAllowed)) {
                                long waitNanos = nextAllowed - now;

                                if (waitNanos > 0) {
                                        long millis = waitNanos / 1_000_000;
                                        int nanos = (int) (waitNanos % 1_000_000);

                                        Thread.sleep(millis, nanos);
                                }

                                return;
                        }
                }
        }

        private static void crawl(String startUrl, String startHost, String topic) {
                try (DatabaseManager db = new DatabaseManager()) {

                        if (!db.ping()) {
                                System.out.println("Database connection failed!");
                                return;
                        }

                        System.out.println("Database connected successfully!");

                        crawl(startUrl, startHost, topic, db);

                } catch (SQLException e) {
                        System.out.println("Database error: " + e.getMessage());
                        e.printStackTrace();
                }
        }

        private static void crawl(String startUrl, String startHost, String topic, DatabaseManager db) {
                PriorityQueue<CrawlCandidate> queue = new PriorityQueue<>(
                                Comparator.comparingDouble(CrawlCandidate::priorityScore)
                                                .reversed()
                                                .thenComparingLong(CrawlCandidate::order));

                Set<String> discovered = new HashSet<>();//Because it prevents duplicate URLs from being added
                Set<String> visited = new HashSet<>();

                long sequence = 0;
                String scopePrefix = scopePrefixOf(startUrl);

                System.out.println("Crawl Scope: " + startHost + (scopePrefix.isEmpty() ? "/*" : scopePrefix + "/*"));

                queue.add(new CrawlCandidate(startUrl, "", 1.0, sequence++));
                discovered.add(startUrl);
                saveDiscovered(db, startUrl, null, "", 1.0);

                int pagesCrawled = 0;

                while (!queue.isEmpty() && pagesCrawled < MAX_PAGES) {
                        CrawlCandidate candidate = queue.poll();//poll() removes and returns the highest-priority element from the Priority Queue.
                        String currentUrl = candidate.url();

                        if (visited.contains(currentUrl)) {
                                continue;
                        }

                        System.out.println("\n--------------------------------");
                        System.out.println("Crawling: " + currentUrl);
                        System.out.printf(Locale.ROOT, "Estimated Priority: %.2f%n", candidate.priorityScore());

                        if (!candidate.anchorText().isBlank()) {
                                System.out.println("Anchor Text: " + candidate.anchorText());
                        }

                        System.out.println("--------------------------------");

                        try {
                                FetchResult result = fetchPage(currentUrl);

                                HttpResponse<String> response = result.response();

                                long responseTimeMs = result.responseTimeMs();//You display how long the HTTP request took.

                                int statusCode = response.statusCode();
                                System.out.println("Status Code: " + statusCode);
                                System.out.println("Response Time: " + responseTimeMs + " ms");

                                visited.add(currentUrl);

                                if (statusCode < 200 || statusCode >= 300) {
                                        System.out.println("Skipping: unsuccessful response");
                                        continue;
                                }

                                String contentType = response.headers()
                                                .firstValue("Content-Type")
                                                .orElse("");

                                if (!contentType.toLowerCase(Locale.ROOT).contains("text/html")) {
                                        System.out.println("Skipping: not an HTML page");
                                        continue;
                                }

                                URI responseUri = response.uri();//Because your HTTP client automatically follows redirects, response.uri() represents the URI associated with the final response.

                                if (responseUri.getHost() == null
                                                || !responseUri.getHost().equalsIgnoreCase(startHost)) {
                                        System.out.println("Skipping: redirected outside domain");
                                        continue;
                                }

                                String finalUrl = normalizeUrl(responseUri.toString());

                                if (finalUrl == null) {
                                        continue;
                                }

                                if (visited.contains(finalUrl) && !finalUrl.equals(currentUrl)) {
                                        System.out.println("Skipping: redirect target already visited");
                                        continue;
                                }

                                visited.add(finalUrl);
                                discovered.add(finalUrl);

                                Document document = Jsoup.parse(response.body(), responseUri.toString());

                                ContentExtractor.PageContent content = ContentExtractor.extract(document,
                                                responseUri.toString());

                                ContentTypeDetector.ContentType type = ContentTypeDetector.detect(finalUrl, content);
                                double relevance = RelevanceScorer.score(topic, content);

                                pagesCrawled++;

                                savePage(db, finalUrl, content, type, statusCode, responseTimeMs, relevance);//Save the page to PostgreSQL

                                printContent(content);//This method displays the extracted webpage information in the terminal.

                                System.out.println("\nDetected Content Type: " + type);
                                System.out.printf(Locale.ROOT, "Relevance Score: %.2f%n", relevance);

                                int newLinks = 0;

                                for (String link : content.links()) {//You iterate through every link extracted from the current page.
                                        String normalized = normalizeUrl(link);

                                        if (normalized == null) {
                                                continue;
                                        }

                                        URI uri = URI.create(normalized);//This allows you to inspect its host, path and query.
                                        // normalized — a String containing a cleaned-up URL, for example:
                                        // String normalized = "https://example.com/about";
                                        // URI.create(normalized) — takes that string and creates a URI object representing the address.
                                        if (!startHost.equalsIgnoreCase(uri.getHost())) {
                                                continue;
                                        }

                                        if (!isCrawlable(uri) || !inScope(uri, scopePrefix)) {
                                                continue;
                                        }

                                        if (discovered.size() < MAX_DISCOVERED_URLS
                                                        && discovered.add(normalized)) {
                                                String anchorText = content.linkAnchors().getOrDefault(link, "");
                                        //<a href="https://example.com/ai">
                                        //Artificial Intelligence Research
                                        // </a>
                                        // The anchor text is:
                                        // Artificial Intelligence Research
                                                double priority = UrlRelevanceEstimator.estimate(
                                                                topic, normalized, anchorText, relevance);
                                        // Two relevance systems
                                        // RelevanceScorer
                                        // Scores the webpage after you've fetched and extracted its content.
                                        // UrlRelevanceEstimator
                                        // Estimates the priority of a URL before you've fetched the webpage.                                                
                                                queue.add(new CrawlCandidate(normalized, anchorText, priority,
                                                                sequence++));
                                                newLinks++;

                                                saveDiscovered(db, normalized, finalUrl, anchorText, priority);

                                                System.out.println("\nDiscovered: " + normalized);
                                                System.out.printf(Locale.ROOT, "Estimated Priority: %.2f%n", priority);
                                        }
                                }

                                System.out.println("\nNew links discovered: " + newLinks);
                                System.out.println("Queue size: " + queue.size());
                                System.out.println("Pages crawled: " + pagesCrawled);

                                Thread.sleep(DELAY_MS);

                        } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                System.out.println("Crawler interrupted.");
                                break;
                        } catch (Exception e) {
                                System.out.println("Error crawling page: " + e.getMessage());
                        }
                }

                System.out.println("\n========== CRAWL SUMMARY ==========");
                System.out.println("Pages successfully crawled: " + pagesCrawled);
                System.out.println("URLs discovered: " + discovered.size());
                System.out.println("URLs visited: " + visited.size());
                System.out.println("URLs remaining in queue: " + queue.size());
                System.out.println("Crawling completed.");
        }

        private static void savePage(
                        DatabaseManager db,
                        String url,
                        ContentExtractor.PageContent content,
                        ContentTypeDetector.ContentType type,
                        int statusCode,
                        long responseTimeMs,
                        double relevance) {
                try {
                        db.savePage(
                                        url,
                                        content.title(),
                                        content.description(),
                                        type.name(),
                                        statusCode,
                                        responseTimeMs,
                                        relevance);

                        System.out.println("Page saved to PostgreSQL!");
                } catch (SQLException e) {
                        System.out.println("Could not save page: " + e.getMessage());
                }
        }

        private static void saveDiscovered(
                        DatabaseManager db,
                        String url,
                        String discoveredFrom,
                        String anchorText,
                        double priority) {
                try {
                        db.saveDiscoveredUrl(url, discoveredFrom, anchorText, priority);
                } catch (SQLException e) {
                        System.out.println("Could not save discovered URL: " + e.getMessage());
                }
        }

        private static void printContent(ContentExtractor.PageContent content) {
                System.out.println("\n========== EXTRACTED CONTENT ==========");

                System.out.println("URL: " + content.url());
                System.out.println("Title: " + content.title());
                System.out.println("Description: " + content.description());

                System.out.println("\nMETADATA:");
                content.metadata().forEach((key, value) -> System.out.println(key + " : " + value));

                System.out.println("\nHEADINGS:");
                content.headings().forEach(System.out::println);

                System.out.println("\nPARAGRAPHS:");
                content.paragraphs().forEach(System.out::println);

                System.out.println("\nIMAGES:");
                content.images().forEach(System.out::println);

                System.out.println("\nLinks found on page: " + content.links().size());
        }

        static String normalizeUrl(String url) {
                try {
                        URI uri = URI.create(url).normalize();

                        String scheme = uri.getScheme();

                        if (scheme == null
                                        || (!scheme.equalsIgnoreCase("http")
                                                        && !scheme.equalsIgnoreCase("https"))) {
                                return null;
                        }

                        if (uri.getHost() == null || uri.getUserInfo() != null) {
                                return null;
                        }

                        String path = uri.getPath();

                        if (path == null || path.isEmpty()) {
                                path = "/";
                        }

                        URI cleanUri = new URI(
                                        scheme.toLowerCase(Locale.ROOT),
                                        null,
                                        uri.getHost().toLowerCase(Locale.ROOT),
                                        uri.getPort(),
                                        path,
                                        uri.getQuery(),
                                        null);

                        String normalized = cleanUri.toASCIIString();

                        if (path.length() > 1 && normalized.endsWith("/")) {
                                normalized = normalized.substring(0, normalized.length() - 1);
                        }

                        return normalized;

                } catch (Exception e) {
                        return null;
                }
        }

        private static String scopePrefixOf(String startUrl) {
                String path = URI.create(startUrl).getPath();

                if (path == null || path.isEmpty() || path.equals("/")) {
                        return "";
                }

                String[] segments = path.toLowerCase(Locale.ROOT).split("/");

                if (segments.length > 1 && !segments[1].isEmpty()) {
                        return "/" + segments[1];
                }

                return "";
        }

        private static boolean inScope(URI uri, String scopePrefix) {
                if (scopePrefix.isEmpty()) {
                        return true;
                }

                String path = uri.getPath();

                if (path == null) {
                        return false;
                }

                String lowerPath = path.toLowerCase(Locale.ROOT);

                return lowerPath.equals(scopePrefix) || lowerPath.startsWith(scopePrefix + "/");
        }

        private static boolean isCrawlable(URI uri) {
                if (uri.getQuery() != null) {
                        return false;
                }

                String path = uri.getPath();

                if (path == null) {
                        return true;
                }

                String lowerPath = path.toLowerCase(Locale.ROOT);

                for (String extension : BLOCKED_EXTENSIONS) {
                        if (lowerPath.endsWith(extension)) {
                                return false;
                        }
                }

                return !path.matches(BLOCKED_NAMESPACES);
        }
}
