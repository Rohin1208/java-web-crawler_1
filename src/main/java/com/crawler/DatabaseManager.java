package com.crawler;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
//Connects to PostgreSQL and initializes prepared statements for saving crawled pages and discovered URLs.
public class DatabaseManager implements AutoCloseable {

    private static final String DEFAULT_URL = "jdbc:postgresql://localhost:5432/crawler_db";

    private static final String UPSERT_PAGE = """
            INSERT INTO crawled_pages
                (url, title, description, content_type, http_status, response_time_ms, relevance_score)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (url) DO UPDATE SET
                title = EXCLUDED.title,
                description = EXCLUDED.description,
                content_type = EXCLUDED.content_type,
                http_status = EXCLUDED.http_status,
                response_time_ms = EXCLUDED.response_time_ms,
                relevance_score = EXCLUDED.relevance_score,
                crawled_at = CURRENT_TIMESTAMP
            """;

    private static final String INSERT_DISCOVERED = """
            INSERT INTO discovered_urls (url, discovered_from, anchor_text, priority_score)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (url) DO NOTHING
            """;

    private final Connection connection;
    private final PreparedStatement pageStatement;
    private final PreparedStatement discoveredStatement;

    public DatabaseManager() throws SQLException {
        String url = valueOf("DB_URL", DEFAULT_URL);
        String user = valueOf("DB_USER", System.getProperty("user.name"));
        String password = valueOf("DB_PASSWORD", "");

        connection = DriverManager.getConnection(url, user, password);
        pageStatement = connection.prepareStatement(UPSERT_PAGE);
        discoveredStatement = connection.prepareStatement(INSERT_DISCOVERED);
    }

    //Checks whether the database connection is working by executing SELECT 1. Returns true if successful, otherwise false.
    public boolean ping() {
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT 1")) {
            return result.next();
        } catch (SQLException e) {
            return false;
        }
    }
//Inserts a crawled page into the database or updates the existing record if the URL already exists.
    public void savePage(
            String url,
            String title,
            String description,
            String contentType,
            int httpStatus,
            long responseTimeMs,
            double relevanceScore) throws SQLException {

        pageStatement.setString(1, clean(url));
        setNullableString(pageStatement, 2, clean(title));
        setNullableString(pageStatement, 3, clean(description));
        setNullableString(pageStatement, 4, clean(contentType));
        pageStatement.setInt(5, httpStatus);
        pageStatement.setLong(6, responseTimeMs);
        pageStatement.setDouble(7, relevanceScore);
        pageStatement.executeUpdate();
    }
//)	Saves a newly discovered URL, along with where it was found, its anchor text and priority score. Avoids duplicate URLs.
    public void saveDiscoveredUrl(
            String url,
            String discoveredFrom,
            String anchorText,
            double priorityScore) throws SQLException {

        discoveredStatement.setString(1, clean(url));
        setNullableString(discoveredStatement, 2, clean(discoveredFrom));
        setNullableString(discoveredStatement, 3, clean(anchorText));
        discoveredStatement.setDouble(4, priorityScore);
        discoveredStatement.executeUpdate();
    }
//	Closes the prepared statements and database connection when the manager is no longer needed.
    @Override
    public void close() {
        closeQuietly(pageStatement);
        closeQuietly(discoveredStatement);
        closeQuietly(connection);
    }
//Sets a SQL parameter to either a string value or SQL NULL, depending on whether the value is null.
    private static void setNullableString(PreparedStatement statement, int index, String value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }
//	Removes null (\u0000) characters from strings to prevent database insertion errors.
    private static String clean(String value) {
        return value == null ? null : value.replace("\u0000", "");
    }
//	Retrieves a configuration value from an environment variable, or uses a fallback value if it's missing or blank.
    private static String valueOf(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
//	Closes a resource without throwing an exception if closing it fails.
    private static void closeQuietly(AutoCloseable resource) {
        try {
            resource.close();
        } catch (Exception ignored) {
        }
    }
}