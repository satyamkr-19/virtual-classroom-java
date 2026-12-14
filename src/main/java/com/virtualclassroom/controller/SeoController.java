package com.virtualclassroom.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;
import java.util.List;

/**
 * Exposes /sitemap.xml for Google Search Console indexing.
 */
@RestController
public class SeoController {

    private final String configuredSiteUrl;

    public SeoController(@Value("${app.site-url:}") String configuredSiteUrl) {
        this.configuredSiteUrl = configuredSiteUrl == null ? "" : configuredSiteUrl.trim().replaceAll("/+$", "");
    }

    /**
     * Generates a standards-compliant XML sitemap for public landing and entry routes.
     */
    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap(HttpServletRequest request) {
        String baseUrl = ServletUriComponentsBuilder.fromRequestUri(request)
                .replacePath(null)
                .build()
                .toUriString();
        if ((baseUrl == null || baseUrl.contains("localhost") || baseUrl.contains("127.0.0.1"))
                && !configuredSiteUrl.isBlank()) {
            baseUrl = configuredSiteUrl;
        }
        String today = LocalDate.now().toString();
        List<String[]> urls = List.of(
                new String[]{"/", "weekly", "1.0"},
                new String[]{"/login", "monthly", "0.8"},
                new String[]{"/register", "monthly", "0.8"},
                new String[]{"/contact", "monthly", "0.7"}
        );

        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String[] entry : urls) {
            xml.append("  <url>\n")
               .append("    <loc>").append(baseUrl).append(entry[0]).append("</loc>\n")
               .append("    <lastmod>").append(today).append("</lastmod>\n")
               .append("    <changefreq>").append(entry[1]).append("</changefreq>\n")
               .append("    <priority>").append(entry[2]).append("</priority>\n")
               .append("  </url>\n");
        }
        xml.append("</urlset>");
        return xml.toString();
    }
}
