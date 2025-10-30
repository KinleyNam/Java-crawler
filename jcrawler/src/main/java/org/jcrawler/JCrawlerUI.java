package org.jcrawler;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.jcrawler.arraylist.ArrayList;
import org.jcrawler.db.Db;
import org.jcrawler.hashset.HashSet;
import org.jcrawler.queue.Queue;
import org.jsoup.nodes.Document;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class JCrawlerUI extends Application {

    private Queue<String> frontierQueue = new Queue<>();
    private Queue<Document> parserQueue = new Queue<>();
    private HashSet hashSet = new HashSet();
    private TextArea crawlLogArea = new TextArea();

    @Override
    public void start(Stage primaryStage) {

        TabPane tabPane = new TabPane();

        // --- Crawl Tab ---
        Tab crawlTab = new Tab("Crawl");
        VBox crawlLayout = new VBox(10);
        crawlLayout.setPadding(new Insets(10));

        TextField seedUrlsField = new TextField();
        seedUrlsField.setPromptText("Enter seed URLs separated by space");

        Button startCrawlButton = new Button("Start Crawl");
        startCrawlButton.setOnAction(e -> startCrawl(seedUrlsField.getText()));

        crawlLogArea.setEditable(false);
        crawlLogArea.setPrefHeight(300);

        crawlLayout.getChildren().addAll(seedUrlsField, startCrawlButton, crawlLogArea);
        crawlTab.setContent(crawlLayout);

        // --- Search Tab ---
        Tab searchTab = new Tab("Search");
        VBox searchLayout = new VBox(10);
        searchLayout.setPadding(new Insets(10));

        TextField keywordField = new TextField();
        keywordField.setPromptText("Enter keywords");

        Button searchButton = new Button("Search");
        ListView<String> searchResults = new ListView<>();

        searchButton.setOnAction(e -> runSearch(keywordField.getText(), searchResults));

        searchLayout.getChildren().addAll(keywordField, searchButton, searchResults);
        searchTab.setContent(searchLayout);

        tabPane.getTabs().addAll(crawlTab, searchTab);

        Scene scene = new Scene(tabPane, 700, 500);
        primaryStage.setTitle("Jcrawler UI");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    // --- Crawl logic in a background thread ---
    private void startCrawl(String urls) {
        if (urls.trim().isEmpty()) {
            appendLog("No seed URLs provided.");
            return;
        }

        String[] seeds = urls.trim().split("\\s+");

        frontierQueue.clear();
        parserQueue.clear();
        hashSet.clear(); 


        frontierQueue.insertAll(seeds);
        appendLog("Crawler started with seeds: " + String.join(", ", seeds));

        Thread crawlerThread = new Thread(() -> {
            try {
                while (true) {
                    String url = frontierQueue.take();

                    if (hashSet.contains(url)) continue; // skip duplicates
                    appendLog("Crawling: " + url);

                    try {
                        Document doc = org.jsoup.Jsoup.connect(url)
                            .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                            .get();

                        hashSet.add(url);
                        parserQueue.put(doc);
                        appendLog("Crawled: " + doc.location());

                        // Optional: store the URL in your DB urls table
                        Db db = new Db();
                        String insertUrl = "INSERT OR IGNORE INTO urls(url, response, domain) VALUES(?, ?, ?)";
                        PreparedStatement ps = db.con.prepareStatement(insertUrl);
                        ps.setString(1, url);
                        ps.setInt(2, 200); // assuming success
                        ps.setString(3, new java.net.URL(url).getHost());
                        ps.executeUpdate();
                        ps.close();

                    } catch (org.jsoup.HttpStatusException e) {
                        appendLog("Error fetching URL. Status=" + e.getStatusCode() + ", URL=" + url);
                    }
                }
            } catch (Exception ex) {
                appendLog("Crawler Error: " + ex.getMessage());
            }
        });

        Thread parserThread = new Thread(() -> {
            try {
                while (true) {
                    Document doc = parserQueue.take();
                    appendLog("Parsing: " + doc.location());

                    Db db = new Db();
                    String insertToken = "INSERT OR IGNORE INTO crawler_data(token, url) VALUES(?, ?)";
                    PreparedStatement ps = db.con.prepareStatement(insertToken);

                    // Extract headers (tokens)
                    doc.select("h1, h2, h3").forEach(header -> {
                        String[] tokens = header.text().split("\\s+");
                        for (String token : tokens) {
                            if (!org.jcrawler.utils.IgnorableTokens.includes(token.toLowerCase())) {
                                try {
                                    ps.setString(1, token.toLowerCase());
                                    ps.setString(2, doc.location());
                                    ps.executeUpdate();
                                    appendLog("Token saved: " + token + " -> " + doc.location());
                                } catch (SQLException e) {
                                    appendLog("DB Error: " + e.getMessage());
                                }
                            }
                        }
                    });

                    ps.close();

                    // Extract links and add to frontierQueue
                    doc.select("a[href]").forEach(link -> {
                        String linkHref = link.attr("abs:href");
                        if (!hashSet.contains(linkHref)
                                && !linkHref.isBlank()
                                && (linkHref.startsWith("http://") || linkHref.startsWith("https://"))) {
                            frontierQueue.put(linkHref);
                            appendLog("Queued: " + linkHref);
                        }
                    });
                }
            } catch (Exception ex) {
                appendLog("Parser Error: " + ex.getMessage());
            }
        });

        crawlerThread.setDaemon(true);
        parserThread.setDaemon(true);
        crawlerThread.start();
        parserThread.start();
    }


    // --- Search logic ---
    private void runSearch(String keywords, ListView<String> resultsView) {
        if (keywords.trim().isEmpty()) {
            appendLog("No keywords provided.");
            return;
        }

        new Thread(() -> {
            try {
                ArrayList urls = new ArrayList();
                Db db = new Db();
                String query = "SELECT url FROM crawler_data WHERE token=?";
                PreparedStatement pstmt = db.con.prepareStatement(query);

                for (String token : keywords.trim().split("\\s+")) {
                    pstmt.setString(1, token.toLowerCase());
                    ResultSet rs = pstmt.executeQuery();
                    while (rs.next()) {
                        urls.push(rs.getString(1));
                    }
                }

                urls.sort();
                ObservableList<String> sortedResults = FXCollections.observableArrayList();
                for (int i = 0; i < urls.getSize(); i++) {
                    sortedResults.add(urls.getUrl(i) + " (count: " + urls.getCount(i) + ")");
                }


                Platform.runLater(() -> resultsView.setItems(sortedResults));

            } catch (SQLException e) {
                appendLog("SQL Error: " + e.getMessage());
            }
        }).start();
    }

    // --- Append logs safely from background threads ---
    private void appendLog(String message) {
        Platform.runLater(() -> crawlLogArea.appendText(message + "\n"));
    }

    public static void main(String[] args) {
        launch(args);
    }
}
