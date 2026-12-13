Name: Ayan Bhardwaj and Amaan Faisal
EID: ab88957 and amf5765 
Email: ayan.bhardwaj@utexas.edu and amaanfaisal@utexas.edu
Time: 
<<<<<<< HEAD
Monday 11/30: Amaan - 3 hours on crawler traversal and URL handling; Ayan - 3 hours on index design and position storage.
Tuesday 12/01: Amaan - 3 hours on HTML callbacks and text handling; Ayan - 3 hours on tokenization and query parsing.
Thursday 12/03: Amaan - 2 hours on crawler and phrase tests; Ayan - 2 hours on Boolean evaluation and phrase searching.
Saturday 12/05: Amaan - 2 hours on integration and serialization checks; Ayan - 2 hours on invalid-query tests and parser extensions.
Thursday 12/10: Amaan - 2 hours on sample-site testing and the report; Ayan - 2 hours on performance analysis and the report.
Slip days: 1
Collaborators: N/A
Comments: N/A
=======
Slip days: 2
Collaborators:
Comments:
>>>>>>> 345c5a9 (Final project fixes)

We provide some skeleton code to get you started.  It is incomplete and not of the highest quality.
Your assignment submission, naturally, will be complete and of the highest quality.

== INCLUDED FILES ==

README.txt                 This file
WebCrawler.java            This is some sample code that crawls pages; run this to run the crawler
CrawlingMarkupHandler.java Your Crawler code goes here
Index.java                 A class with serialization code
WebIndex.java              Your index goes here
WebServer.java             Sample code for a simple server; run this to run the webserver
WebQueryEngine.java        Your query engine goes here
Page.java                  A wrapper class for page results
tsoogle.png                Part of the web interface
attoparser-*.jar           A library used for crawling
superspoof.zip             A small website for you to test with
rhf.zip                    A larger website to aid in testing

== CRAWLER INSTRUCTIONS ==

First, make sure you add the attoparser library to your classpath! Then, you can run the WebCrawler
class, providing it ABSOLUTE URLS, on the two provided testing websites. Absolute URLS are prefixed
by "file://", and look something like this:

file://<absolute-path-to-file>

For example, on the command line, using linux:

java -cp attoparser-2.0.0.BETA2.jar:bin assignment.WebCrawler file:///<path-to-project>/superspoof/index.html

This should run your crawler and save an index to "index.db"!

== WEBSERVER INSTRUCTIONS ==

To run the webserver, run the assignment.WebServer class; this will load your previously generated
index.db file from your crawler, and then set up an HTTP webserver you can connect to in your
browser:

java -cp attoparser-2.0.0.BETA2.jar:bin assignment.WebServer

The program will output "listening on port 1989"; to see the actual website, go to

localhost:1989

in your browser; the UI should show up promptly.
