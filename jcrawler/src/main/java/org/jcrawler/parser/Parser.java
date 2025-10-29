package org.jcrawler.parser;

import java.sql.PreparedStatement;
import java.sql.SQLException;

import org.jcrawler.db.Db;
import org.jcrawler.hashset.HashSet;
import org.jcrawler.queue.Queue;
import org.jcrawler.utils.IgnorableTokens;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

public class Parser implements Runnable {

    Queue<String> frontierQueue;
    Queue<Document> parserQueue;
    HashSet hashSet = new HashSet();

    public Parser(Queue fq, Queue pq, HashSet hs) {
        frontierQueue = fq;
        parserQueue = pq;
        hashSet = hs;
    }

    @Override
    public void run() {
        while (true) {//runs infinitely until stopped
            try {
                Document doc = parserQueue.take();
                Elements links = doc.select("a");//extracts all the <a> tags
                Elements headers = doc.select("h1, h2, h3");//extracts all the header tags
                Db dbConnection= new Db();
                String insertQuery= "INSERT OR IGNORE INTO crawler_data (token, url) VALUES (?, ?)";
                PreparedStatement pstmt= dbConnection.con.prepareStatement(insertQuery);
                /*converts headers into tokens and inserts it into the crawler_data table */
                for (Element header : headers) {
                    String h = header.text();
                    String[] tokens = h.split(" ");
                    for(String token: tokens){
                        if(!IgnorableTokens.includes(token.toLowerCase())){//excludes all tokens in the ignorableTokens array
                            pstmt.setString(1, token.toLowerCase());
                            pstmt.setString(2, doc.location());
                            pstmt.executeUpdate();
                        }
                    }
                }

                /*
                    Dump all the links fetched from the current parsed page if all of them cannot fit into the frontier queue. 
                    This ensures that the crawler and the parser donot get into a deadlock by preventing both the parser and 
                    frontier queues from getting full at the same time.
                */
                if(frontierQueue.availableCapacity() < links.size()) continue;

                for (Element link : links) {
                    String linkHref = link.attr("abs:href");
                    /*extracts all the url from the <a>tags that starts with http or https and insert it into the frontierQueue */
                    if (!(hashSet.contains(linkHref)) && !(linkHref.equals(" ") || linkHref.equals("")) && (linkHref.startsWith("http://") || linkHref.startsWith("https://"))) {
                        frontierQueue.put(linkHref);
                    }
                }
            } catch (SQLException e) {
                System.err.println("SQL error(parser): " + e.getMessage());
            }
        }
    }
}
