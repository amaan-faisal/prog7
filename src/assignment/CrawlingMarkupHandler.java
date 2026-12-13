package assignment;

import java.util.*;
import java.net.*;
import org.attoparser.simple.*;

/**
 * A markup handler which is called by the Attoparser markup parser as it parses the input;
 * responsible for building the actual web index.
 *
 * TODO: Implement this!
*/
//the handler splits visible text into words and adds each word to WebIndex
//with its position on the page, collects targets of links resolved against page's own URL so that crawwler 
//can visit them later, each url only handed to crawler once

public class CrawlingMarkupHandler extends AbstractSimpleMarkupHandler {

    private final WebIndex index = new WebIndex();

    private final Set<String> seen = new HashSet<>();

    private List<URL> found = new ArrayList<>();

    private URL currentURL;
    private int pageId;
    private int position;            
    private int skipDepth;           
    private final StringBuilder word = new StringBuilder();     
    private final StringBuilder entity = new StringBuilder();   
    private boolean inEntity;        

    //starts handler w/ empty index and no urls seen yet
    public CrawlingMarkupHandler() {}


    //adds url to crawl that was given directly, returned by next call to newURLs()
    public void addStartURL(URL url) {
        if (url == null) {
            return;
        }
        URL clean = normalize(url);
        if (seen.add(clean.toString())) {
            found.add(clean);
        }
    }


    //tells handler which page is to be parsed, must be called before each page
    public void setCurrentURL(URL url) {
        currentURL = url;
    }


   //returns complete index that has been crawled so far
    public Index getIndex() {
        return index;
    }

   //returns any new urls found to crawler
    public List<URL> newURLs() {
        List<URL> result = found;
        found = new ArrayList<>();
        return result;
    }


    //when parser first starts reading a document
    @Override
    public void handleDocumentStart(long startTimeNanos, int line, int col) {
        pageId = index.addPage(currentURL);
        position = 0;
        skipDepth = 0;
        inEntity = false;
        word.setLength(0);
        entity.setLength(0);
    }

    //when parser finishes reading a document
    @Override
    public void handleDocumentEnd(long endTimeNanos, long totalTimeNanos, int line, int col) {
        endText();
    }


    //called at start of any tag
    @Override
    public void handleOpenElement(String elementName, Map<String, String> attributes, int line, int col) {
        openElement(elementName, attributes);
    }


    //for tags written as self closing
    @Override
    public void handleStandaloneElement(String elementName, Map<String, String> attributes,
                                        boolean minimized, int line, int col) {
        if (!isInline(elementName)) {
            endText();
        }
        findLink(elementName, attributes);
    }


    //called for tags the parser opens on its own like missing <body>
    @Override
    public void handleAutoOpenElement(String elementName, Map<String, String> attributes, int line, int col) {
        openElement(elementName, attributes);
    }


    //called at end of any tag
    @Override
    public void handleCloseElement(String elementName, int line, int col) {
        closeElement(elementName);
    }


    //called when parser closes tag on its own like an unclosed <p>
    @Override
    public void handleAutoCloseElement(String elementName, int line, int col) {
        closeElement(elementName);
    }

    //called whenever chars are found inside a tag, parser may split text of a single tag into several chunks, so a word can be cut in half between two calls
    @Override
    public void handleText(char[] ch, int start, int length, int line, int col) {
        if (skipDepth > 0) {
            return;
        }
        for (int i = start; i < start + length; i++) {
            processChar(ch[i]);
        }
    }

    //finishes text before tag, tracks script/style and checks for links
    private void openElement(String name, Map<String, String> attributes) {
        if (!isInline(name)) {
            endText();
        }
        if (isSkipped(name)) {
            skipDepth++;
        }
        findLink(name, attributes);
    }

    //finishes text and stops skipping when script/style closes
    private void closeElement(String name) {
        if (!isInline(name)) {
            endText();
        }
        if (isSkipped(name) && skipDepth > 0) {
            skipDepth--;
        }
    }

    //checks if tag has text we dont want in index
    private static boolean isSkipped(String name) {
        return name.equalsIgnoreCase("script") || name.equalsIgnoreCase("style");
    }

    //formatting tags that dont split a word, butter<b>fly</b> is one word. every other tag (p, br,
    //div, li...) makes whitespace on the page so it ends the word, butter<p>fly is two words
    private static final Set<String> INLINE = new HashSet<>(Arrays.asList(
            "a", "abbr", "b", "bdi", "bdo", "big", "cite", "code", "data", "del", "dfn", "em", "font",
            "i", "ins", "kbd", "mark", "q", "s", "samp", "small", "span", "strike", "strong", "sub",
            "sup", "time", "tt", "u", "var", "blink", "nobr"));

    //checks if tag is a formatting tag that keeps the word going
    private static boolean isInline(String name) {
        return INLINE.contains(name.toLowerCase());
    }


    //handles one char of page text, builds up words and skips html entities like &amp; and &nbsp; 
    private void processChar(char c) {
        if (inEntity) {
            if (c == ';') {
                inEntity = false;
                entity.setLength(0);
                return;
            }
            if ((Character.isLetterOrDigit(c) || c == '#') && entity.length() < 10) {
                entity.append(c);
                return;
            }
            replayEntity();
        }

        if (Character.isLetterOrDigit(c)) {
            word.append(Character.toLowerCase(c));
        } else {
            endWord();
            if (c == '&') {
                inEntity = true;
            }
        }
    }

    //puts unfinished entity back through as normal text
    private void replayEntity() {
        inEntity = false;
        String saved = entity.toString();
        entity.setLength(0);
        for (char c : saved.toCharArray()) {
            processChar(c);
        }
    }


    //finishes any word or entity in progress, for whenever text is interrupted by a tag
    private void endText() {
        if (inEntity) {
            replayEntity();
        }
        endWord();
    }

    //adds finished word to index and moves to next position
    private void endWord() {
        if (word.length() > 0) {
            index.addWord(word.toString(), pageId, position);
            position++;
            word.setLength(0);
        }
    }

    //if element is a link, euques its target to be crawled
    private void findLink(String name, Map<String, String> attributes) {
        if (!name.equalsIgnoreCase("a") || attributes == null) {
            return;
        }
        String href = getAttribute(attributes, "href");
        if (href != null) {
            addLink(href.trim());
        }
    }

    //gets attribute ignoring capitals, null if not there
    private static String getAttribute(Map<String, String> attributes, String key) {
        for (Map.Entry<String, String> e : attributes.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }


    //resolves link against current page and queues it unless already seen or not something to crawl
    //only follows links to html pages on the same site as page we are on
    private void addLink(String href) {
        if (currentURL == null) {
            return;
        }
        URL url;
        try {
            url = normalize(new URL(currentURL, href));
        } catch (MalformedURLException e) {
            return; 
        }

        if (!url.getProtocol().equals(currentURL.getProtocol())
                || !url.getHost().equals(currentURL.getHost())) {
            return;
        }
        String path = url.getPath().toLowerCase();
        if (!path.endsWith(".html") && !path.endsWith(".htm")) {
            return;
        }

        if (seen.add(url.toString())) {
            found.add(url);
        }
    }


    //puts url into a standard form so same page always has same url, removes #section part and simplifies paths
    //?query part is removed for local files since it is ignored when file is opened
    private static URL normalize(URL url) {
        try {
            URI uri = url.toURI().normalize();
            String query = uri.getScheme().equalsIgnoreCase("file") ? null : uri.getQuery();
            return new URI(uri.getScheme(), uri.getAuthority(), uri.getPath(), query, null).toURL();
        } catch (URISyntaxException | MalformedURLException | IllegalArgumentException e) {
            return url;
        }
    }
}