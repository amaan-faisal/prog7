package assignment;
import java.util.*;

/**
 * A query engine which holds an underlying web index and can answer textual queries with a
 * collection of relevant pages.
 *
 * TODO: Implement this!
 */

//a query engine that holds a WebIndex and answers text queries with a list of matching pages.
//a query is first split into tokens (words, "phrases" and the symbols & | ! ( )), then the shunting
//yard algorithm turns the tokens into a tree, and finally each node of the tree is evaluated to the
//set of page ids that match it. The query language is the assignment's grammar: words, "phrases",
//!negation, (a & b), (a | b), and words written next to each other count as an implicit AND.
//parentheses are optional, ! binds tightest, then &, then |. Negation works on any term, not just a
//single word. A word is a run of letters and digits in lower case, the same rule the crawler uses,
//and an invalid query matches no pages.
public class WebQueryEngine {

    private final WebIndex index;

    //keeps index to use for searches
    private WebQueryEngine(WebIndex index) {
        this.index = index;
    }

    /**
     * Returns a WebQueryEngine that uses the given Index to constructe answers to queries.
     *
     * @param index The WebIndex this WebQueryEngine should use.
     * @return A WebQueryEngine ready to be queried.
     */
    public static WebQueryEngine fromIndex(WebIndex index) {
        //null index just acts like an empty one so query never crashes
        return new WebQueryEngine(index == null ? new WebIndex() : index);
    }

    /**
     * Returns a Collection of URLs (as Strings) of web pages satisfying the query expression.
     * Pages are returned in the order they were crawled.
     *
     * @param query A query expression.
     * @return A collection of web pages satisfying the query.
     */
    public Collection<Page> query(String query) {
        List<Page> results = new ArrayList<>();
        if (query == null) {
            return results;
        }

        List<Integer> ids;
        try {
            ids = new ArrayList<>(parse(query).evaluate(index));
        } catch (QueryException | StackOverflowError e) {
            //bad query, or one so long the tree is too deep to evaluate
            return results;
        }
        Collections.sort(ids);
        for (int id : ids) {
            results.add(new Page(index.getURL(id)));
        }
        return results;
    }

        //LEXING

    enum TokenType { WORD, PHRASE, AND, OR, NOT, LEFT_PAREN, RIGHT_PAREN }

    static class Token {
        final TokenType type;
        final List<String> words;     // one word for WORD, all the words for PHRASE, null otherwise

        //stores token type and any words that go with it
        Token(TokenType type, List<String> words) {
            this.type = type;
            this.words = words;
        }
    }


    //splits query string into tokens
    //words lower cased, a quoted phrase becomes a single PHRASE token holding its words
    //whitespace and any other char not valid just separates tokens
    static List<Token> tokenize(String query) throws QueryException {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        while (i < query.length()) {
            char c = query.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                int start = i;
                while (i < query.length() && Character.isLetterOrDigit(query.charAt(i))) {
                    i++;
                }
                tokens.add(new Token(TokenType.WORD, List.of(lower(query.substring(start, i)))));
                continue;
            }

            if (c == '"') {
                int end = query.indexOf('"', i + 1);
                if (end < 0) {
                    throw new QueryException("missing closing quote");
                }
                List<String> words = wordsIn(query.substring(i + 1, end));
                if (words.isEmpty()) {
                    throw new QueryException("empty phrase");
                }
                tokens.add(new Token(TokenType.PHRASE, words));
                i = end + 1;
                continue;
            }

            switch (c) {
                case '&': tokens.add(new Token(TokenType.AND, null)); break;
                case '|': tokens.add(new Token(TokenType.OR, null)); break;
                case '!': tokens.add(new Token(TokenType.NOT, null)); break;
                case '(': tokens.add(new Token(TokenType.LEFT_PAREN, null)); break;
                case ')': tokens.add(new Token(TokenType.RIGHT_PAREN, null)); break;
                default: break; // whitespace or punctuation: a separator
            }
            i++;
        }
        return tokens;
    }

    //splits the text inside quotes into lower cased words, using the same word rule as above
    private static List<String> wordsIn(String text) {
        List<String> words = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            if (!Character.isLetterOrDigit(text.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < text.length() && Character.isLetterOrDigit(text.charAt(i))) {
                i++;
            }
            words.add(lower(text.substring(start, i)));
        }
        return words;
    }

    //lower cases one char at a time like the crawler does, String.toLowerCase depends on the
    //locale and can change the length of some unicode words so they wouldnt match the index
    private static String lower(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            sb.append(Character.toLowerCase(s.charAt(i)));
        }
        return sb.toString();
    }

    //PARSING
    //if query doesn't follow grammar
    static class QueryException extends Exception {
        //keeps message saying what went wrong w/ query
        QueryException(String message) {
            super(message);
        }
    }


    //parses whole query string into a tree with the shunting yard algorithm, throws exception if
    //query not valid. words and phrases go straight onto the output stack, operators wait on the
    //operator stack until something with lower or equal precedence or a ')' comes along, then they
    //are popped and combined with the top of the output stack into a tree node.
    //expectOperand tracks whether the next token has to start a term, which catches bad queries
    //like "(& fox)" or "fox &" and tells us when two terms in a row need an implicit AND.
    static Node parse(String query) throws QueryException {
        Deque<Node> output = new ArrayDeque<>();
        Deque<TokenType> operators = new ArrayDeque<>();
        boolean expectOperand = true;

        for (Token t : tokenize(query)) {
            if (!expectOperand && startsTerm(t.type)) {
                pushOperator(TokenType.AND, operators, output);
                expectOperand = true;
            }

            switch (t.type) {
                case WORD:
                    output.push(new WordNode(t.words.get(0)));
                    expectOperand = false;
                    break;

                case PHRASE:
                    output.push(new PhraseNode(t.words));
                    expectOperand = false;
                    break;

                case NOT:
                case LEFT_PAREN:
                    operators.push(t.type);
                    break;

                case AND:
                case OR:
                    if (expectOperand) {
                        throw new QueryException("missing term before " + t.type);
                    }
                    pushOperator(t.type, operators, output);
                    expectOperand = true;
                    break;

                case RIGHT_PAREN:
                    if (expectOperand) {
                        throw new QueryException("missing term before )");
                    }
                    while (!operators.isEmpty() && operators.peek() != TokenType.LEFT_PAREN) {
                        apply(operators.pop(), output);
                    }
                    if (operators.isEmpty()) {
                        throw new QueryException("unmatched )");
                    }
                    operators.pop();
                    break;
            }
        }

        if (expectOperand) {
            throw new QueryException("query ended too early");
        }
        while (!operators.isEmpty()) {
            TokenType op = operators.pop();
            if (op == TokenType.LEFT_PAREN) {
                throw new QueryException("unmatched (");
            }
            apply(op, output);
        }
        return output.pop();
    }

    //checks if token can start a term, used to spot implicit AND
    private static boolean startsTerm(TokenType type) {
        return type == TokenType.WORD || type == TokenType.PHRASE
                || type == TokenType.NOT || type == TokenType.LEFT_PAREN;
    }

    //! binds tightest, then &, then |
    private static int precedence(TokenType op) {
        switch (op) {
            case NOT: return 3;
            case AND: return 2;
            default:  return 1;
        }
    }

    //before pushing & or |, applies every waiting operator that binds at least as tightly
    private static void pushOperator(TokenType op, Deque<TokenType> operators, Deque<Node> output) {
        while (!operators.isEmpty() && operators.peek() != TokenType.LEFT_PAREN
                && precedence(operators.peek()) >= precedence(op)) {
            apply(operators.pop(), output);
        }
        operators.push(op);
    }

    //pops the operator's operands off the output stack and pushes the combined node back
    private static void apply(TokenType op, Deque<Node> output) {
        if (op == TokenType.NOT) {
            Node child = output.pop();
            //!!x is just x, keeps long chains of ! from making a deep tree
            output.push(child instanceof NotNode ? ((NotNode) child).child : new NotNode(child));
            return;
        }
        Node right = output.pop();
        Node left = output.pop();
        output.push(op == TokenType.AND ? new AndNode(left, right) : new OrNode(left, right));
    }

    //QUERY TREE

    //node of the parse tree, evaluate() returns ids of all matching pages
    //callers may modify returned set, every node returns fresh set
    interface Node {
        //returns new set of page ids matching this part of query
        Set<Integer> evaluate(WebIndex index);
    }

    static class WordNode implements Node {
        final String word;

        //keeps word to look up
        WordNode(String word) {
            this.word = word;
        }

        //copies ids of pages containing word so index stays unchanged
        public Set<Integer> evaluate(WebIndex index) {
            return new HashSet<>(index.pagesWith(word));
        }
    }

    static class PhraseNode implements Node {
        final List<String> words;

        //keeps phrase words in order
        PhraseNode(List<String> words) {
            this.words = words;
        }

        //gets pages where phrase words appear next to each other
        public Set<Integer> evaluate(WebIndex index) {
            // a one word phrase is just a word, and doesn't need the position check
            if (words.size() == 1) {
                return new HashSet<>(index.pagesWith(words.get(0)));
            }
            return index.pagesWithPhrase(words);
        }
    }

    static class NotNode implements Node {
        final Node child;

        //keeps part of query to negate
        NotNode(Node child) {
            this.child = child;
        }

        //returns all pages that dont match child
        public Set<Integer> evaluate(WebIndex index) {
            Set<Integer> excluded = child.evaluate(index);
            Set<Integer> result = new HashSet<>();
            for (int id = 0; id < index.pageCount(); id++) {
                if (!excluded.contains(id)) {
                    result.add(id);
                }
            }
            return result;
        }
    }

    static class AndNode implements Node {
        final Node left, right;

        //keeps both sides of AND
        AndNode(Node left, Node right) {
            this.left = left;
            this.right = right;
        }

        //keeps pages matching both sides, uses subtraction if one side is negated
        public Set<Integer> evaluate(WebIndex index) {
            if (right instanceof NotNode && !(left instanceof NotNode)) {
                return difference(left, ((NotNode) right).child, index);
            }
            if (left instanceof NotNode && !(right instanceof NotNode)) {
                return difference(right, ((NotNode) left).child, index);
            }

            Set<Integer> a = left.evaluate(index);
            if (a.isEmpty()) {
                return a; 
            }
            Set<Integer> b = right.evaluate(index);

            if (a.size() <= b.size()) {
                a.retainAll(b);
                return a;
            }
            b.retainAll(a);
            return b;
        }

        //takes out unwanted pages without building full NOT result
        private static Set<Integer> difference(Node keep, Node remove, WebIndex index) {
            Set<Integer> result = keep.evaluate(index);
            if (!result.isEmpty()) {
                result.removeAll(remove.evaluate(index));
            }
            return result;
        }
    }

    static class OrNode implements Node {
        final Node left, right;

        //keeps both sides of OR
        OrNode(Node left, Node right) {
            this.left = left;
            this.right = right;
        }

        //combines pages matching either side, set keeps duplicates out
        public Set<Integer> evaluate(WebIndex index) {
            Set<Integer> a = left.evaluate(index);
            Set<Integer> b = right.evaluate(index);

            if (a.size() >= b.size()) {
                a.addAll(b);
                return a;
            }
            b.addAll(a);
            return b;
        }
    }
}