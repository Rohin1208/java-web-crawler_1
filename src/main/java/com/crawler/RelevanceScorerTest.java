//This test file checks whether RelevanceScorer produces sensible scores for different scenarios.
package com.crawler;

import java.util.List;
import java.util.Map;

public class RelevanceScorerTest {

    private static ContentExtractor.PageContent createPage(
            String title, String description, List<String> headings,
            List<String> paragraphs) {

        return new ContentExtractor.PageContent(
                "https://example.com",
                title,
                description,
                Map.of(),
                headings,
                paragraphs,
                List.of(),
                List.of()
        );
    }

    private static void test(String name, String topic,
            ContentExtractor.PageContent content) {

        double result = RelevanceScorer.score(topic, content);

        System.out.printf("%-40s Score: %.2f%n", name, result);
    }

    public static void main(String[] args) {

        // Test 1: Direct AI match
        test("Direct AI match",
                "Artificial Intelligence",
                createPage(
                        "Artificial Intelligence Explained",
                        "Understanding intelligent systems",
                        List.of("Introduction to Artificial Intelligence"),
                        List.of("AI is transforming technology.")
                ));

        // Test 2: Related AI terminology
        test("Related AI terminology",
                "Artificial Intelligence",
                createPage(
                        "Machine Learning Explained",
                        "How neural networks work",
                        List.of("Deep Learning"),
                        List.of("Machine learning is changing technology.")
                ));

        // Test 3: Climate change
        test("Climate related terminology",
                "Climate Change",
                createPage(
                        "Environmental Research",
                        "The impact of greenhouse gases",
                        List.of("Carbon emissions"),
                        List.of("Global warming is a major concern.")
                ));

        // Test 4: Sports
        test("Sports related terminology",
                "Sports",
                createPage(
                        "Football Championship",
                        "Latest football results",
                        List.of("Premier League"),
                        List.of("Cricket and tennis are popular sports.")
                ));

        // Test 5: Web development
        test("Web development terminology",
                "Web Development",
                createPage(
                        "Modern JavaScript Frameworks",
                        "Building applications with React",
                        List.of("Frontend development"),
                        List.of("HTML and CSS are essential web technologies.")
                ));

        // Test 6: Completely unrelated content
        test("Unrelated content",
                "Artificial Intelligence",
                createPage(
                        "History of Dinosaurs",
                        "Discovering ancient fossils",
                        List.of("The Megalosaurus"),
                        List.of("Dinosaurs lived millions of years ago.")
                ));

        // Test 7: Empty topic
        test("Empty topic",
                "",
                createPage(
                        "Artificial Intelligence",
                        "Machine learning and AI",
                        List.of("Deep Learning"),
                        List.of("Neural networks.")
                ));

        // Test 8: Exact match vs related match
        double exact = RelevanceScorer.score(
                "Artificial Intelligence",
                createPage(
                        "Artificial Intelligence",
                        "",
                        List.of(),
                        List.of()
                ));

        double related = RelevanceScorer.score(
                "Artificial Intelligence",
                createPage(
                        "Machine Learning",
                        "",
                        List.of(),
                        List.of()
                ));

        System.out.printf("%nExact title score: %.2f%n", exact);
        System.out.printf("Related title score: %.2f%n", related);

        System.out.println("\nTesting completed.");
    }
}
