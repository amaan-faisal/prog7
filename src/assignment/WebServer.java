package assignment;

import java.util.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.*;

/**
 * A very ugly and basic implementation of an HTTP web server which provides a search bar and
 * responds to simple search queries.
 *
 * Run this file to run the actual web-server.
 */
public class WebServer {

  /**
   * main method to start a server.
   * Loads a WebIndex from the default save location.
   */
  public static void main(String[] args) throws Exception {
    WebIndex index;
    try {
      index = (WebIndex) Index.load("index.db");
    } catch (IOException | ClassNotFoundException | ClassCastException e) {
      System.err.println("Error: could not load index.db, run WebCrawler first (" + e + ")");
      System.exit(1);
      return;
    }
    WebServer server = new WebServer(WebQueryEngine.fromIndex(index));

    server.serve();
  }

  private WebQueryEngine engine;

  public WebServer(WebQueryEngine wqe) {
    engine = wqe;
  }

  /**
   * Open the server to incoming connections, loop and respond.
   */
  public void serve() throws IOException {
    int port = 1989;
    try (ServerSocket serverSocket = new ServerSocket(port)) {
      System.err.println("Running server on port: " + port);

      // repeatedly wait for connections, and process
      while (true) {
        //try with resources closes the socket even if the request blows up, and the catch
        //means one bad request doesnt take the whole server down
        try (Socket clientSocket = serverSocket.accept()) {
          clientSocket.setSoTimeout(10000);
          handle(clientSocket);
        } catch (Exception e) {
          System.err.println("Warning: request failed (" + e + ")");
        }
      }
    }
  }

  /**
   * Reads one request off the socket and writes back the matching page.
   */
  private void handle(Socket clientSocket) throws IOException {
    BufferedReader in = new BufferedReader(
        new InputStreamReader(clientSocket.getInputStream(), StandardCharsets.UTF_8));
    BufferedWriter out = new BufferedWriter(
        new OutputStreamWriter(clientSocket.getOutputStream(), StandardCharsets.UTF_8));

    HttpRequest request = parseRequest(in);
    //browsers sometimes open a connection and send nothing, nothing to answer then
    if (request == null) {
      return;
    }

    // The most basic of routing tables
    switch (request.url) {
      case "/search":
        renderSearchResults(out, request.params);
        break;
      case "/":
      default:
        renderHomepage(out);
    }
    out.flush();
  }

  /**
   * This is going to serve the page that shows results of querying the WebIndex.
   */
  private void renderSearchResults(BufferedWriter out,
      HashMap<String, String> params) {
    String content = "<TITLE>Results</TITLE>" +
      "<body> <div style='width:800px; margin:0 auto;'>" +
      "<a href='/'>" + layoutLogo() + "</a>";

    // Probably add a disclaimer about file links
    Collection<Page> results = engine.query(params.get("query"));

    if (results.size() > 0) {
      content += "<p>Here are the results of your query.<br> " +
        "Some browsers don't follow file:// links " +
        "for security reasons so you'll have to paste the link " +
        "into the URL bar instead of clicking it.</p>";
    } else {
      content += "<p>Your query returned no results.</p>";
    }
    content += "<ul>\n";
    for (Page p : results) {
      content += "<li>" + layoutPageContent(p) + "</li>\n";
    }
    content += "</ul>\n" + "</div> </body>";

    renderResponse(out, content);
  }

  /**
   * This will render our snazzy homepage.
   */
  private void renderHomepage(BufferedWriter out) {
    String content = "<TITLE>Home</TITLE>" +
      "<body> <div style='width:800px; margin:0 auto;'>" + layoutLogo() +
      "<form id='form' method='get' action='search' style='width: 50%; margin:0 auto;'>" +
      "<input name='query' class='element text medium' style='width: 100%;' type='text' maxlength='255' value=''/>" +
      "</form> <br>" +
      "<button type='submit' form='form' value='Submit' style='display: block; margin:0 auto;'>Search</button>" +
      "</div> </body>";

    renderResponse(out, content);
  }

  /**
   * This method is going to try and create the logo on the page by loading
   * an image file. It tries to open the image on each request instead of
   * holding onto it, which isn't ideal.
   */
  private String layoutLogo() {
    try {
      //readAllBytes reads the whole file and closes it, the old version leaked a file handle
      //every request and crashed on an empty file
      String base64String = Base64.getEncoder().encodeToString(
          Files.readAllBytes(Paths.get("csboogle.png")));

      return "<img src='data:image/png;base64," + base64String +
        "' style='display: block; margin:0 auto;'>";
    } catch (IOException e) {
      // Guess we can't show the image
      return "<h1>TSoogle</h1>";
    }
  }

  /**
   * We'll use this to get the HTML that represents our Page object.
   * It might be better to Encapsulate this within the Page class itself.
   */
  private String layoutPageContent(Page p) {
    String url = escape(String.valueOf(p.getURL()));
    return "<a href='" + url + "'>" + url + "</a>";
  }

  /**
   * Escapes text so a url with quotes or brackets in it cant break the html.
   */
  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("'", "&#39;").replace("\"", "&quot;");
  }

  /**
   * This method pretends to be a real webserver by sending valid HTTP headers
   * in front of the content that we're responding with.
   */
  private void renderResponse(BufferedWriter out, String content) {
    try {
      //length has to be in bytes not chars or non ascii pages get cut off
      out.write("HTTP/1.0 200 OK\r\n" +
          "Date: Fri, 31 Dec 1999 23:59:59 GMT\r\n" +
          "Server: 314H/0.1\r\n" +
          "Content-Type: text/html; charset=utf-8\r\n" +
          "Content-Length: " + content.getBytes(StandardCharsets.UTF_8).length + "\r\n" +
          "Expires: Sat, 01 Jan 2000 00:59:59 GMT\r\n" +
          "Last-modified: Fri, 09 Aug 1996 14:21:40 GMT\r\n" +
          "\r\n" +
          content);
    } catch (IOException e) {
      // An error with this request might not need to bring down the server
      e.printStackTrace(System.err);
    }
  }

  /**
   * This holds the parts of a request we might care about.
   */
  private class HttpRequest {
    public final String method, url;
    public final HashMap<String, String> headers, params;

    HttpRequest(String u, String m,
        HashMap<String, String> h,
        HashMap<String, String> p) {
      url = u;
      method = m;
      headers = h;
      params = p;
    }
  }

  /**
   * Returns a HttpRequest object containing the information from the next
   * section of the input stream, or null if we can't understand it.
   */
  private HttpRequest parseRequest(BufferedReader reader) throws IOException {
    String method = "", url = "";
    HashMap<String, String> headers = new HashMap<>(), params = new HashMap<>();

    String initial = reader.readLine();
    if (initial == null || initial.length() == 0 ||
        Character.isWhitespace(initial.charAt(0))) {
      // Bad things
      return null;
    } else {
      String[] cmd = initial.split("\\s");
      if (cmd.length < 3) {
        // Not enough to parse
        return null;
      } else {
        method = cmd[0];

        // If we have a page request
        if (cmd[0].equals("GET") || cmd[0].equals("HEAD")) {
          int idx = cmd[1].indexOf('?');
          if (idx < 0) {
            // There aren't any params
            url = decode(cmd[1]);
          } else {
            url = decode(cmd[1].substring(0, idx));
            String[] prms = cmd[1].substring(idx+1).split("&");

            // Store the params in the map, limit 2 so an = inside the value is kept
            for (String param: prms) {
              String[] temp = param.split("=", 2);
              if (temp.length == 2) {
                params.put(decode(temp[0]), decode(temp[1]));
              }
            }
          }

          // Read the headers into the map, null means the client hung up early
          String line = reader.readLine();
          while (line != null && !line.equals("")) {
            idx = line.indexOf(':');
            if (idx >= 0) {
              headers.put(line.substring(0, idx).toLowerCase(),
                  line.substring(idx+1).trim());
            }
            line = reader.readLine();
          }
        } else {
          // Non-GET request, which we aren't handling right now
          // If you want your server to respond to POST with a
          // JSON API then you'll need parsing code here
          return null;
        }
      }
    }

    return new HttpRequest(url, method, headers, params);
  }

  /**
   * Decodes %xx escapes as utf-8 (what browsers send). A bad escape like %zz used to throw and
   * kill the server, now the raw text is used instead.
   */
  private static String decode(String s) {
    try {
      return URLDecoder.decode(s, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return s;
    }
  }
}
