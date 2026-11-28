package com.crawler;

import java.sql.SQLException;

public class DatabaseTest {

    public static void main(String[] args) {

        try (DatabaseManager db = new DatabaseManager()) {

            System.out.println("Database connected successfully!");

            // Test 1: Save a crawled page
            db.savePage(
                    "https://example.com",
                    "Example Domain",
                    "Example website for testing",
                    "GENERAL",
                    200,
                    150,
                    0.85
            );

            System.out.println("Page saved successfully!");

            // Test 2: Save a discovered URL
            db.saveDiscoveredUrl(
                    "https://example.com/about",
                    "https://example.com",
                    "About Us",
                    0.75
            );

            System.out.println("Discovered URL saved successfully!");

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}