package assignment;

import java.net.URL;
import java.util.*;

/**
 * A web-index which efficiently stores information about pages. Serialization is done automatically
 * via the superclass "Index" and Java's Serializable interface.
 *
 * TODO: Implement this!
 */


 //implement: a positional inverted index.
 //every crawled page given int id, index in the pages list, so the rest of the
 //index only stores small ints instead of repeating URL objects

 //for every word we store a map from page id to the list of positions where that word occurs
 //on the page 
 //positions are added while page is parsed front to back so each list is sorted
 
 //key set of a word's map answers single word queries in O(1) and the
 //positions let us answer phrase queries by checking that the words occur next to each other

 //a word is a maximal run of letters and digits converted to lower case

public class WebIndex extends Index {

    private static final long serialVersionUID = 1L;

    //page id map to URL of that page
    private final List<URL> pages = new ArrayList<>();

    //word map to page id and sorted positions of the word on that page
    private final Map<String, Map<Integer, List<Integer>>> postings = new HashMap<>();

    //registers new page w/ id
    public int addPage(URL url) {
        pages.add(url);
        return pages.size() - 1;
    }


    //adds word's position on page, makes map and list if needed
    public void addWord(String word, int pageId, int position) {
        postings.computeIfAbsent(word, w -> new HashMap<>())
                .computeIfAbsent(pageId, id -> new ArrayList<>())
                .add(position);
    }


    //return num pages in index
    public int pageCount() {
        return pages.size();
    }

    //get url of page w/ given id
    public URL getURL(int pageId) {
        return pages.get(pageId);
    }


    //get read-only set of page ids containing the word
    public Set<Integer> pagesWith(String word) {
        Map<Integer, List<Integer>> entry = postings.get(word);
        if (entry == null) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(entry.keySet());
    }


    //return ids of every page on which given words appear consecutively
    public Set<Integer> pagesWithPhrase(List<String> words) {
        Set<Integer> result = new HashSet<>();
        if (words == null || words.isEmpty()) {
            return result;
        }

        List<Map<Integer, List<Integer>>> entries = new ArrayList<>();
        for (String word : words) {
            Map<Integer, List<Integer>> entry = postings.get(word);
            if (entry == null) {
                return result;
            }
            entries.add(entry);
        }

        int rarest = 0;
        for (int i = 1; i < entries.size(); i++) {
            if (entries.get(i).size() < entries.get(rarest).size()) {
                rarest = i;
            }
        }

        for (Map.Entry<Integer, List<Integer>> e : entries.get(rarest).entrySet()) {
            int page = e.getKey();
            for (int pos : e.getValue()) {
                // if the rarest word is at pos, the phrase would have to start at pos - rarest
                if (phraseStartsAt(entries, page, pos - rarest)) {
                    result.add(page);
                    break;
                }
            }
        }
        return result;
    }


    //check whether word i of phrase occurs at position start + i on page for every i
    private boolean phraseStartsAt(List<Map<Integer, List<Integer>>> entries, int page, int start) {
        for (int i = 0; i < entries.size(); i++) {
            List<Integer> positions = entries.get(i).get(page);
            if (positions == null || Collections.binarySearch(positions, start + i) < 0) {
                return false;
            }
        }
        return true;
    }
}