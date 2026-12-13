package assignment;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;


public class WebCrawlerTest {

    @TempDir
    static Path site;

    private static WebIndex index;
    private static WebQueryEngine engine;

    @BeforeAll
    public static void setupAll() throws IOException {
        write("index.html",
                "<html><head><title>Zookeeper Homepage</title>"
                + "<style>body { color: hiddenstyle; }</style></head>"
                + "<body><p>Welcome to the Zoo! The quick brown fox jumps.</p>"
                + "<a href=\"animals.html\">Animals</a> "
                + "<a href=\"animals.html?from=home\">Animals again</a> "
                + "<a href='sub/deep.html#top'>Deep</a> "
                + "<a href=\"missing.html\">Broken</a> "
                + "<a href=\"picture.jpg\">Image</a> "
                + "<a href=\"http://www.example.com/page.html\">External</a>"
                + "</body></html>");

        write("animals.html",
                "<html><body><h1>Animals</h1>"
                + "<p>The brown bear and the quick fox are friends.</p>"
                + "<script>var secretscript = 1;</script>"
                + "<p>WEALTH and FAME</p>"
                + "<a href=\"index.html\">back home</a> <a href=\"./animals.html\">self</a>"
                + "</body></html>");

        write("sub/deep.html",
                "<html><body><p>Deep page about <b>happiness</b>, fox&nbsp;news and Q&A.</p>"
                + "<a href=\"../other.html\">Other</a></body></html>");

        write("other.html",
                "<html><body><p>Wealth without fame. Ice cream.</p></body></html>");

        write("picture.jpg", "not really an image");

        index = (WebIndex) WebCrawler.crawl(List.of(site.resolve("index.html").toUri().toURL()));
        engine = WebQueryEngine.fromIndex(index);
    }

    private static void write(String name, String content) throws IOException {
        Path file = site.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static Set<String> query(String q) {
        Set<String> names = new HashSet<>();
        for (Page p : engine.query(q)) {
            String path = p.getURL().getPath();
            names.add(path.substring(path.lastIndexOf('/') + 1));
        }
        return names;
    }

    private static Set<String> pages(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }


    //make sure we get all 4 pages without crawling any twice
    @Test
    public void testCrawlerFindsEveryReachablePageOnce() {
        Set<String> urls = new HashSet<>();
        for (int id = 0; id < index.pageCount(); id++) {
            assertTrue(urls.add(index.getURL(id).toString()), "page crawled twice: " + index.getURL(id));
        }
        assertEquals(4, index.pageCount());
    }

    //check that links into subfolders and back out still work
    @Test
    public void testCrawlerFollowsRelativeLinksInSubfolders() {
        assertEquals(pages("deep.html"), query("happiness"));
        assertEquals(pages("other.html"), query("cream"));
    }

    //script and style stuff should stay out of the index
    @Test
    public void testScriptAndStyleAreNotIndexed() {
        assertTrue(query("secretscript").isEmpty());
        assertTrue(query("hiddenstyle").isEmpty());
    }

    //words in the page title should be searchable too
    @Test
    public void testTitleIsIndexed() {
        assertEquals(pages("index.html"), query("zookeeper"));
    }

    //skip html entities but keep the words around them
    @Test
    public void testEntitiesAreSeparatorsNotWords() {
        assertTrue(query("nbsp").isEmpty());
        assertEquals(pages("deep.html"), query("\"fox news\""));
        assertEquals(pages("deep.html"), query("\"q a\""));
    }


    //mixing up capitals should give the same results
    @Test
    public void testSingleWordIsCaseInsensitive() {
        assertEquals(pages("animals.html", "other.html"), query("wealth"));
        assertEquals(pages("animals.html", "other.html"), query("WeAlTh"));
    }

    //both words have to show up on the same page
    @Test
    public void testAnd() {
        assertEquals(pages("index.html", "animals.html"), query("(brown & fox)"));
        assertEquals(pages(), query("(happiness & cream)"));
    }

    //either word is enough for a page to match
    @Test
    public void testOr() {
        assertEquals(pages("deep.html", "other.html"), query("(happiness | cream)"));
    }

    //check that queries inside other queries work together
    @Test
    public void testNested() {
        assertEquals(pages("animals.html", "other.html", "deep.html"),
                query("((wealth & fame) | happiness)"));
        assertEquals(pages("animals.html"), query("((wealth & fame) & (bear | zoo))"));
    }

    //a word that shows up nowhere should give nothing back
    @Test
    public void testUnknownWord() {
        assertTrue(query("hoojiedoober").isEmpty());
    }


    //leave out pages with the word after the !
    @Test
    public void testNotWord() {
        assertEquals(pages("index.html", "deep.html"), query("!wealth"));
        assertEquals(pages("other.html"), query("(wealth & !bear)"));
        assertEquals(pages("other.html"), query("(!bear & wealth)"));
    }

    //flip a whole query and check that doing it twice cancels out
    @Test
    public void testNotQuery() {
        assertEquals(pages("index.html", "deep.html"), query("!(wealth | cream)"));
        assertEquals(pages("deep.html", "other.html"), query("!!(happiness | cream)"));
    }


    //phrase words need to be right next to each other in the right order
    @Test
    public void testPhrase() {
        assertEquals(pages("index.html"), query("\"quick brown fox\""));
        assertTrue(query("\"brown quick\"").isEmpty());
    }

    //tags between words shouldnt break a phrase match
    @Test
    public void testPhraseAcrossTags() {
        assertEquals(pages("deep.html"), query("\"about happiness fox\""));
    }


    //terms next to each other should work like putting & between them
    @Test
    public void testImplicitAnd() {
        assertEquals(pages("index.html", "animals.html"), query("brown fox"));
        assertEquals(pages("animals.html"), query("brown fox bear"));
        assertEquals(pages("animals.html"), query("\"brown bear\" (fame | cream)"));
        assertEquals(pages("index.html"), query("fox !bear !happiness"));
    }


    //bad or empty queries should just give no results
    @Test
    public void testInvalidQueriesReturnNothing() {
        for (String q : new String[] {"", "   ", "(fox & brown", "fox)", "fox &", "(fox brown & )",
                "\"fox brown", "\"\"", "!", "()", "(& fox)"}) {
            assertTrue(engine.query(q).isEmpty(), "expected no results for: " + q);
        }
        assertTrue(engine.query(null).isEmpty());
    }

    //leaving out parentheses should still follow ! then & then |
    @Test
    public void testParenthesesAreOptional() {
        assertEquals(query("(brown & fox)"), query("brown & fox"));
        assertEquals(pages("animals.html", "other.html", "deep.html"), query("wealth & fame | happiness"));
        assertEquals(pages("index.html", "deep.html"), query("!bear & fox | happiness"));
        assertEquals(pages("deep.html"), query("happiness | wealth & bear & !fame"));
    }
    
    //operators should work with or without spaces around them
    @Test
    public void testOperatorsWithoutSpaces() {
        assertEquals(query("(brown & fox)"), query("(brown&fox)"));
        assertEquals(query("(happiness | cream)"), query("(happiness|cream)"));
        assertEquals(query("!wealth"), query("! wealth"));
    }

    //punctuation should split words just like spaces do
    @Test
    public void testPunctuationInQuerySplitsWords() {
        assertEquals(pages("deep.html"), query("fox-news"));
        assertEquals(query("\"fox news\""), query("\"fox, news\""));
    }

    //quotes around one word shouldnt change the results
    @Test
    public void testOneWordPhraseMatchesWord() {
        assertEquals(query("fox"), query("\"fox\""));
    }

    //leave out pages that have the whole phrase
    @Test
    public void testNegatedPhrase() {
        assertEquals(pages("animals.html", "deep.html", "other.html"), query("!\"quick brown fox\""));
    }

    //the starting page should be first in the index
    @Test
    public void testCrawlStartsAtFirstURL() {
        assertTrue(index.getURL(0).getPath().endsWith("/index.html"));
    }

    //giving the same starting url twice shouldnt crawl it twice
    @Test
    public void testSameStartURLTwiceIsCrawledOnce() throws IOException {
        URL start = site.resolve("other.html").toUri().toURL();
        WebIndex small = (WebIndex) WebCrawler.crawl(List.of(start, start));
        assertEquals(1, small.pageCount());
    }

    //saving and loading the index should keep the results the same
    @Test
    public void testSavedIndexGivesSameResults() throws Exception {
        String file = site.resolve("test.db").toString();
        index.save(file);
        WebQueryEngine loaded = WebQueryEngine.fromIndex((WebIndex) Index.load(file));
        for (String q : new String[] {"fox", "(wealth & !bear)", "\"quick brown fox\"", "!(wealth | cream)"}) {
            assertEquals(engine.query(q).size(), loaded.query(q).size(), "different results for: " + q);
        }
    }

    //a bad query shouldnt mess up the next good one
    @Test
    public void testValidQueryWorksAfterInvalidOne() {
        assertTrue(engine.query("(fox &").isEmpty());
        assertTrue(engine.query(")))").isEmpty());
        assertEquals(pages("deep.html", "other.html"), query("(happiness | cream)"));
    }

    //weird characters and huge queries should give results or nothing, never an exception
    @Test
    public void testStrangeQueriesDontThrow() {
        StringBuilder nots = new StringBuilder();
        StringBuilder words = new StringBuilder();
        for (int i = 0; i < 100000; i++) {
            nots.append('!');
            words.append("fox ");
        }
        for (String q : new String[] {"\uFFFD", "\uD83D\uDE00", "%zz", "\u0000fox", "caf\u00e9", "\t\n",
                "&&||!!", "\"fox", "fox\"", nots + "fox", words.toString()}) {
            assertNotNull(assertDoesNotThrow(() -> engine.query(q)), "null result for: " + q);
        }
        assertEquals(query("fox"), query("\u0000fox"));
        assertEquals(query("fox"), query("!!!!fox"));
    }

    //query should still be case insensitive for non english letters
    @Test
    public void testUnicodeCaseMatchesCrawler() throws IOException {
        Path dir = site.resolve("unicode");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("u.html"), "<html><body>\u00c9COLE na\u00efve</body></html>");
        WebQueryEngine e = WebQueryEngine.fromIndex(
                (WebIndex) WebCrawler.crawl(List.of(dir.resolve("u.html").toUri().toURL())));
        assertEquals(1, e.query("\u00e9cole").size());
        assertEquals(1, e.query("\"\u00c9cole NA\u00cfVE\"").size());
    }

    //an engine with no index should just find nothing
    @Test
    public void testNullIndex() {
        WebQueryEngine empty = WebQueryEngine.fromIndex(null);
        assertTrue(empty.query("fox").isEmpty());
        assertTrue(empty.query("!fox").isEmpty());
    }

    //missing or null start urls get skipped and the rest still get crawled
    @Test
    public void testBadStartURLsAreSkipped() throws IOException {
        assertEquals(0, ((WebIndex) WebCrawler.crawl(null)).pageCount());
        List<URL> starts = new ArrayList<>();
        starts.add(null);
        starts.add(site.resolve("nope.html").toUri().toURL());
        starts.add(site.resolve("other.html").toUri().toURL());
        WebIndex small = (WebIndex) WebCrawler.crawl(starts);
        assertEquals(1, small.pageCount());
        assertTrue(small.getURL(0).getPath().endsWith("/other.html"));
    }

    //formatting tags like <a> and <b> dont split a word, tags that make whitespace like <p> and <br> do
    @Test
    public void testFormattingTagsDontSplitWords() throws IOException {
        Path dir = site.resolve("splice");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("s.html"), "<html><body><p>butter<a></a>fly<p>"
                + "pea<b>nut</b> <a>sun<p></p>set</a> cup<br>cake</body></html>");
        WebQueryEngine e = WebQueryEngine.fromIndex(
                (WebIndex) WebCrawler.crawl(List.of(dir.resolve("s.html").toUri().toURL())));
        assertEquals(1, e.query("butterfly").size());
        assertEquals(1, e.query("peanut").size());
        assertTrue(e.query("butter").isEmpty());
        assertEquals(1, e.query("\"sun set\"").size());
        assertTrue(e.query("sunset").isEmpty());
        assertEquals(1, e.query("\"cup cake\"").size());
    }
}
