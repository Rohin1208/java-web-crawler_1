package com.crawler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class CrawlerApp extends Application {

    private static final int HARD_PAGE_LIMIT = 20;
    private static final double RELEVANT_THRESHOLD = 0.5;
    private static final Pattern PAGES_CRAWLED = Pattern.compile("^Pages successfully crawled: (\\d+)$");
    private static final String[] LOGGED_PREFIXES = {
            "Starting", "Domain:", "Search Topic:", "Crawl Scope:", "Database", "Could not",
            "Error", "Crawler", "Crawling completed", "Invalid", "Topic cannot"
    };

    private record Row(String url, String title, String type, double relevance) {
    }

    private TextField urlField;
    private TextField topicField;
    private Spinner<Integer> maxPagesSpinner;
    private Button startButton;
    private Button stopButton;
    private Label pagesValue;
    private Label discoveredValue;
    private Label relevantValue;
    private Label pendingValue;
    private ProgressBar progressBar;
    private TextArea logArea;
    private Label statusLabel;
    private final ObservableList<Row> rows = FXCollections.observableArrayList();

    private Thread worker;
    private volatile boolean crawling;
    private volatile boolean stopRequested;
    private boolean limitReached;

    private int maxPages;
    private int pagesCrawled;
    private int discovered;
    private int relevantCount;
    private boolean inContent;
    private boolean inDiagnostics;
    private String pageUrl;
    private String pageTitle;
    private String pageType;

    @Override
    public void start(Stage stage) {
        Label title = new Label("Java Web Crawler");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        Label subtitle = new Label("Website crawling and content analysis");
        subtitle.setStyle("-fx-text-fill: #6b7280;");
        VBox header = new VBox(2, title, subtitle);

        urlField = new TextField();
        urlField.setPromptText("https://en.wikipedia.org/wiki/Artificial_intelligence");

        topicField = new TextField();
        topicField.setPromptText("Artificial Intelligence");

        maxPagesSpinner = new Spinner<>(1, HARD_PAGE_LIMIT, HARD_PAGE_LIMIT);
        maxPagesSpinner.setEditable(true);
        maxPagesSpinner.setPrefWidth(140);
        maxPagesSpinner.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                maxPagesSpinner.increment(0);
            }
        });

        TextField delayField = new TextField("500");
        delayField.setDisable(true);
        delayField.setPrefWidth(140);
        delayField.setTooltip(new Tooltip("Fixed by DELAY_MS in Main.java"));

        HBox limits = new HBox(16,
                field("Max Pages (up to " + HARD_PAGE_LIMIT + ")", maxPagesSpinner),
                field("Crawl Delay (ms)", delayField));

        VBox form = new VBox(12,
                field("Starting URL", urlField),
                field("Search Topic", topicField),
                limits);

        startButton = new Button("Start Crawl");
        startButton.setStyle("-fx-background-color: #2563eb; -fx-text-fill: white; -fx-font-weight: bold;");
        startButton.setDefaultButton(true);
        startButton.setOnAction(e -> startCrawl());

        stopButton = new Button("Stop Crawl");
        stopButton.setDisable(true);
        stopButton.setOnAction(e -> stopCrawl());

        HBox buttons = new HBox(10, startButton, stopButton);

        pagesValue = new Label("0");
        discoveredValue = new Label("0");
        relevantValue = new Label("0");
        pendingValue = new Label("-");

        HBox stats = new HBox(12,
                statCard("Pages Crawled", pagesValue),
                statCard("URLs Discovered", discoveredValue),
                statCard("Relevant Pages", relevantValue),
                statCard("Pending URLs", pendingValue));

        progressBar = new ProgressBar(0);
        progressBar.setMaxWidth(Double.MAX_VALUE);

        TableView<Row> table = buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.setPrefRowCount(7);
        logArea.setStyle("-fx-font-family: 'Consolas', 'Monospaced'; -fx-font-size: 12px;");

        statusLabel = new Label("Idle");
        statusLabel.setStyle("-fx-text-fill: #6b7280;");

        VBox root = new VBox(12,
                header,
                form,
                buttons,
                sectionTitle("Crawl Statistics"),
                stats,
                progressBar,
                sectionTitle("Crawl Results"),
                table,
                sectionTitle("Logs"),
                logArea,
                statusLabel);
        root.setPadding(new Insets(18));

        stage.setTitle("Java Web Crawler");
        stage.setScene(new Scene(root, 980, 860));
        stage.setMinWidth(760);
        stage.setMinHeight(640);
        stage.show();
    }

    @Override
    public void stop() {
        stopRequested = true;
        if (worker != null) {
            worker.interrupt();
        }
    }

    private TableView<Row> buildTable() {
        TableColumn<Row, String> urlColumn = new TableColumn<>("URL");
        urlColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().url()));
        urlColumn.setPrefWidth(380);

        TableColumn<Row, String> titleColumn = new TableColumn<>("Title");
        titleColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().title()));
        titleColumn.setPrefWidth(280);

        TableColumn<Row, String> typeColumn = new TableColumn<>("Type");
        typeColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().type()));
        typeColumn.setPrefWidth(120);

        TableColumn<Row, Double> relevanceColumn = new TableColumn<>("Relevance");
        relevanceColumn.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().relevance()));
        relevanceColumn.setPrefWidth(90);
        relevanceColumn.setSortType(TableColumn.SortType.DESCENDING);
        relevanceColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : String.format(Locale.ROOT, "%.2f", value));
            }
        });

        TableView<Row> table = new TableView<>();
        table.getColumns().add(urlColumn);
        table.getColumns().add(titleColumn);
        table.getColumns().add(typeColumn);
        table.getColumns().add(relevanceColumn);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Results will appear here as pages are crawled."));
        table.setMinHeight(160);

        SortedList<Row> sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.getSortOrder().add(relevanceColumn);

        return table;
    }

    private VBox field(String caption, Node input) {
        Label label = new Label(caption);
        label.setStyle("-fx-font-weight: bold;");
        if (input instanceof TextField textField) {
            textField.setMaxWidth(Double.MAX_VALUE);
        }
        return new VBox(4, label, input);
    }

    private Label sectionTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        label.setPadding(new Insets(6, 0, 0, 0));
        return label;
    }

    private VBox statCard(String caption, Label value) {
        Label captionLabel = new Label(caption);
        captionLabel.setStyle("-fx-text-fill: #6b7280;");
        value.setStyle("-fx-font-size: 26px; -fx-font-weight: bold;");
        VBox card = new VBox(2, captionLabel, value);
        card.setPadding(new Insets(12, 16, 12, 16));
        card.setStyle("-fx-background-color: #f3f4f6; -fx-background-radius: 8;");
        card.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private void startCrawl() {
        String url = urlField.getText().trim();
        String topic = topicField.getText().trim();

        if (!url.toLowerCase(Locale.ROOT).startsWith("http://") && !url.toLowerCase(Locale.ROOT).startsWith("https://")) {
            statusLabel.setText("Enter a valid http(s) starting URL");
            return;
        }
        if (topic.isEmpty()) {
            statusLabel.setText("Enter a search topic");
            return;
        }

        maxPagesSpinner.increment(0);
        maxPages = maxPagesSpinner.getValue();

        resetRun();
        setRunning(true);
        statusLabel.setText("Crawling...");
        appendLog("> Crawl started");

        crawling = true;
        stopRequested = false;
        limitReached = false;

        worker = new Thread(() -> {
            InputStream originalIn = System.in;
            PrintStream originalOut = System.out;
            LogStream logStream = new LogStream(line -> Platform.runLater(() -> handleLine(line)));
            PrintStream capturedOut = new PrintStream(logStream, true, StandardCharsets.UTF_8);

            try {
                String input = url + System.lineSeparator() + topic + System.lineSeparator();
                System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
                System.setOut(capturedOut);
                Main.main(new String[0]);
            } catch (Throwable t) {
                capturedOut.println("Crawler failed: " + t);
            } finally {
                logStream.finish();
                System.setIn(originalIn);
                System.setOut(originalOut);
                crawling = false;
                Platform.runLater(() -> {
                    setRunning(false);
                    if (limitReached) {
                        statusLabel.setText("Finished (page limit reached)");
                    } else if (stopRequested) {
                        statusLabel.setText("Stopped");
                    } else {
                        statusLabel.setText("Finished");
                    }
                });
            }
        }, "crawler-worker");

        worker.setDaemon(true);
        worker.start();
    }

    private void stopCrawl() {
        if (worker != null) {
            stopRequested = true;
            worker.interrupt();
            statusLabel.setText("Stopping...");
        }
    }

    private void resetRun() {
        rows.clear();
        logArea.clear();
        pagesCrawled = 0;
        discovered = 0;
        relevantCount = 0;
        inContent = false;
        inDiagnostics = false;
        pageUrl = null;
        pageTitle = null;
        pageType = null;
        pagesValue.setText("0");
        discoveredValue.setText("0");
        relevantValue.setText("0");
        pendingValue.setText("-");
        progressBar.setProgress(0);
    }

    private void handleLine(String line) {
        if (line.startsWith("========== EXTRACTED CONTENT")) {
            inContent = true;
            pageUrl = null;
            pageTitle = null;
            pageType = null;
            return;
        }

        if (inContent) {
            if (pageUrl == null && line.startsWith("URL: ")) {
                pageUrl = line.substring(5).trim();
            } else if (pageTitle == null && line.startsWith("Title: ")) {
                pageTitle = line.substring(7).trim();
            } else if (line.startsWith("Detected Content Type: ")) {
                pageType = line.substring(23).trim();
                inContent = false;
            }
            return;
        }

        if (line.startsWith("========== LINK DISCOVERY DIAGNOSTICS")) {
            inDiagnostics = true;
            return;
        }

        if (inDiagnostics) {
            if (line.startsWith("New links considered: ")) {
                inDiagnostics = false;
                appendLog("> " + line.substring(22).trim() + " new links queued");
            }
            return;
        }

        if (line.startsWith("Discovered: ")) {
            discovered++;
            discoveredValue.setText(String.valueOf(discovered));
            return;
        }

        if (line.startsWith("Crawling: ")) {
            appendLog("> Fetching " + line.substring(10).trim());
            return;
        }

        if (line.startsWith("Relevance Score: ")) {
            recordResult(line.substring(17).trim());
            return;
        }

        Matcher matcher = PAGES_CRAWLED.matcher(line);
        if (matcher.matches()) {
            pagesCrawled = Integer.parseInt(matcher.group(1));
            pagesValue.setText(String.valueOf(pagesCrawled));
            progressBar.setProgress(Math.min(1.0, (double) pagesCrawled / maxPages));
            if (!stopRequested && pagesCrawled >= maxPages) {
                limitReached = true;
                stopRequested = true;
                appendLog("> Page limit reached");
                if (worker != null) {
                    worker.interrupt();
                }
            }
            return;
        }

        if (line.startsWith("Pending URLs: ")) {
            pendingValue.setText(line.substring(14).trim());
            return;
        }

        for (String prefix : LOGGED_PREFIXES) {
            if (line.startsWith(prefix)) {
                appendLog("> " + line.trim());
                return;
            }
        }
    }

    private void recordResult(String scoreText) {
        double score;
        try {
            score = Double.parseDouble(scoreText);
        } catch (NumberFormatException e) {
            return;
        }

        String title = pageTitle == null || pageTitle.isBlank() ? "(no title)" : pageTitle;
        String url = pageUrl == null ? "" : pageUrl;
        String type = pageType == null ? "" : pageType;

        rows.add(new Row(url, title, type, score));

        if (score >= RELEVANT_THRESHOLD) {
            relevantCount++;
            relevantValue.setText(String.valueOf(relevantCount));
        }

        appendLog(String.format(Locale.ROOT, "> %s | Relevance: %.2f", title, score));
    }

    private void appendLog(String text) {
        logArea.appendText(text + System.lineSeparator());
    }

    private void setRunning(boolean running) {
        startButton.setDisable(running);
        stopButton.setDisable(!running);
        urlField.setDisable(running);
        topicField.setDisable(running);
        maxPagesSpinner.setDisable(running);
    }

    private static class LogStream extends OutputStream {

        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private final Consumer<String> sink;

        LogStream(Consumer<String> sink) {
            this.sink = sink;
        }

        @Override
        public synchronized void write(int b) {
            if (b == '\n') {
                emit();
            } else {
                buffer.write(b);
            }
        }

        synchronized void finish() {
            if (buffer.size() > 0) {
                emit();
            }
        }

        private void emit() {
            String line = buffer.toString(StandardCharsets.UTF_8);
            buffer.reset();
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            sink.accept(line);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}