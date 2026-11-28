package com.crawler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.swing.text.html.HTML;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class ContentExtractor {

    private static final String BOILERPLATE =
            "script, style, noscript, nav, footer, aside, "
            + "form, button, iframe, svg, canvas";
//Defines HTML elements that usually contain unnecessary content, such as navigation bars, scripts, forms and footers, so they can be removed before extracting content.

    public record PageContent(
            String url,
            String title,
            String description,
            Map<String, String> metadata,
            List<String> headings,
            List<String> paragraphs,
            List<String> images,
            List<String> links,
            Map<String, String> linkAnchors) {

        public PageContent(
                String url,
                String title,
                String description,
                Map<String, String> metadata,
                List<String> headings,
                List<String> paragraphs,
                List<String> images,
                List<String> links) {
            this(url, title, description, metadata, headings, paragraphs, images, links, Map.of());
        }
    }


// The main function of this class. It takes the downloaded HTML document and its URL, then extracts all the useful information.

// Its workflow:
// 1. Clones the document so the original HTML isn't modified.
// 2. Extracts metadata from the webpage.
// 3. Gets the title using clean.title().
// 4. Gets the description from metadata, prioritizing description and then og:description.
// 5. Chooses the content area — prefers <main> or <article>, otherwise falls back to <body>.
// 6. Removes unwanted elements such as scripts, navigation and footers.
// 7. Extracts headings from H1 to H6.
// 8. Extracts paragraphs longer than 30 characters.
// 9. Extracts images using src or, if missing, data-src.
// 10. Extracts links with valid HTTP or HTTPS URLs and stores their anchor text.
// 11. Returns a PageContent object containing everything extracte
    public static PageContent extract(Document document, String pageUrl) {
        Document clean = document.clone();

        Map<String, String> metadata = extractMetadata(clean);
        String title = clean.title().trim();

        String description = metadata.getOrDefault("description", "");
        if (description.isBlank()) {
            description = metadata.getOrDefault("og:description", "");
        }

        Element root = clean.selectFirst("main, article");
        boolean scoped = root != null;

        if (root == null) {
            root = clean.body();
        }
        if (root == null) {
            root = clean;
        }

        root.select(scoped ? BOILERPLATE : BOILERPLATE + ", header").remove();

        List<String> headings = new ArrayList<>();
        for (Element heading : root.select("h1, h2, h3, h4, h5, h6")) {
            String text = heading.text().trim();
            if (!text.isBlank()) {
                headings.add(text);
            }
        }

        List<String> paragraphs = new ArrayList<>();
        for (Element paragraph : root.select("p")) {
            String text = paragraph.text().trim();
            if (text.length() > 30) {
                paragraphs.add(text);
            }
        }

        Set<String> images = new LinkedHashSet<>();
        for (Element image : root.select("img")) {
            String src = image.absUrl("src");
            if (src.isBlank()) {
                src = image.absUrl("data-src");
            }
            if (!src.isBlank()) {
                images.add(src);
            }
        }

        Set<String> links = new LinkedHashSet<>();
        Map<String, String> linkAnchors = new LinkedHashMap<>();
        for (Element anchor : root.select("a[href]")) {
            String href = anchor.absUrl("href").trim();
            String lower = href.toLowerCase(Locale.ROOT);
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                links.add(href);
                linkAnchors.merge(href, anchorText(anchor), (existing, incoming) -> existing.isBlank() ? incoming : existing);
            }
        }

        return new PageContent(
                pageUrl,
                title,
                description,
                metadata,
                headings,
                paragraphs,
                new ArrayList<>(images),
                new ArrayList<>(links),
                linkAnchors);
    }

//Extracts the text associated with a link.
// It checks in this order:
// 1. Visible text of the link.
// 2. aria-label if visible text is missing.
// 3. title attribute if both are missing.
    private static String anchorText(Element anchor) {
        String text = anchor.text().trim();

        if (text.isBlank()) {
            text = anchor.attr("aria-label").trim();
        }
        if (text.isBlank()) {
            text = anchor.attr("title").trim();
        }

        return text;
    }

    private static Map<String, String> extractMetadata(Document document) {
        Map<String, String> metadata = new LinkedHashMap<>();

        for (Element meta : document.select("meta[name], meta[property], meta[itemprop]")) {
            String key = meta.hasAttr("name")
                    ? meta.attr("name")
                    : meta.hasAttr("property")
                            ? meta.attr("property")
                            : meta.attr("itemprop");

            String value = meta.attr("content").trim();

            if (!key.isBlank() && !value.isBlank()) {
                metadata.put(key.toLowerCase(Locale.ROOT), value);
            }
        }

        Element canonical = document.selectFirst("link[rel=canonical]");
        if (canonical != null) {
            String url = canonical.absUrl("href");
            if (!url.isBlank()) {
                metadata.put("canonical", url);
            }
        }

        Element html = document.selectFirst("html");
        if (html != null && html.hasAttr("lang")) {
            metadata.put("language", html.attr("lang"));
        }

        return metadata;
    }
}