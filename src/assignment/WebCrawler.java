package assignment;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import org.attoparser.simple.*;
import org.attoparser.config.ParseConfiguration;

/**
 * The entry-point for WebCrawler; takes in a list of URLs to start crawling from and saves an index
 * to index.db.
 */
public class WebCrawler {

    /**
    * The WebCrawler's main method starts crawling a set of pages.  You can change this method as
    * you see fit, as long as it takes URLs as inputs and saves an Index at "index.db".
    */
    public static void main(String[] args) {
        // Basic usage information
        if (args.length == 0) {
            System.err.println("Error: No URLs specified.");
            System.exit(1);
        }

        List<URL> startURLs = new ArrayList<>();
        for (String url : args) {
            try {
                startURLs.add(new URL(url));
            } catch (MalformedURLException e) {
                System.err.printf("Error: URL '%s' was malformed and will be ignored!%n", url);
            }
        }

        if (startURLs.isEmpty()) {
            System.err.println("Error: No valid URLs to crawl.");
            System.exit(1);
        }

        try {
            crawl(startURLs).save("index.db");
        } catch (IOException e) {
            System.err.println("Error: Index could not be saved!");
            e.printStackTrace();
            System.exit(1);
        }
    }


    //crawls every page reachable from given urls breadth first, and returns index
    //build; a page that can't be opened or parsed is reported and skipped
    public static Index crawl(List<URL> startURLs) {
        if (startURLs == null) {
            startURLs = Collections.emptyList();
        }
        //create a parser from the attoparser library
        ISimpleMarkupParser parser = new SimpleMarkupParser(ParseConfiguration.htmlConfiguration());
        CrawlingMarkupHandler handler = new CrawlingMarkupHandler();

        for (URL url : startURLs) {
            handler.addStartURL(url);
        }
        Queue<URL> remaining = new LinkedList<>(handler.newURLs());

        while (!remaining.isEmpty()) {
            URL url = remaining.poll();
            handler.setCurrentURL(url);

            //read as utf-8 instead of the platform default so the index is the same on every machine,
            //bad bytes just turn into a replacement char. timeouts so a dead server cant hang the crawl
            try {
                URLConnection conn = url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                try (Reader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    parser.parse(reader, handler);
                }
            } catch (Exception e) {
                System.err.printf("Warning: skipping %s (%s)%n", url, e);
            }

            //add any new urls
            remaining.addAll(handler.newURLs());
        }

        return handler.getIndex();
    }
}