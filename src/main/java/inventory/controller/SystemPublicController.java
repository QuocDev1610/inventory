package inventory.controller;

import inventory.model.ShopProductView;
import inventory.service.ShopCatalogService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Public operational & SEO endpoints for live domain deployments:
 * - /health (monitoring & container healthcheck)
 * - /robots.txt (crawler rules)
 * - /sitemap.xml (dynamic catalog sitemap using live domain)
 */
@Controller
public class SystemPublicController {
    private final ShopCatalogService catalogService;

    public SystemPublicController(ShopCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("service", "inventory-pro-store");
        body.put("timestamp", Instant.now().toString());
        return ResponseEntity.ok(body);
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    @ResponseBody
    public String robotsTxt(HttpServletRequest request) {
        String baseUrl = resolveBaseUrl(request);
        return "User-agent: *\n"
                + "Allow: /shop\n"
                + "Allow: /shop/product/\n"
                + "Allow: /shop/warranty\n"
                + "Disallow: /dashboard\n"
                + "Disallow: /home\n"
                + "Disallow: /order/\n"
                + "Disallow: /voucher/\n"
                + "Disallow: /service-ticket/\n"
                + "Disallow: /product-info/\n"
                + "Disallow: /user/\n"
                + "Disallow: /role/\n"
                + "Disallow: /api/\n"
                + "Disallow: /checkout\n"
                + "Disallow: /my-orders\n\n"
                + "Sitemap: " + baseUrl + "/sitemap.xml\n";
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    @ResponseBody
    public String sitemapXml(HttpServletRequest request) {
        String baseUrl = resolveBaseUrl(request);
        String today = LocalDate.now().toString();
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        appendUrl(xml, baseUrl + "/shop", today, "daily", "1.0");
        appendUrl(xml, baseUrl + "/shop/warranty", today, "weekly", "0.8");

        List<ShopProductView> products = catalogService.browseProducts("", null, "default");
        for (ShopProductView v : products) {
            if (v.getProduct() != null && v.getProduct().getId() != null) {
                appendUrl(xml, baseUrl + "/shop/product/" + v.getProduct().getId(), today, "weekly", "0.9");
            }
        }
        xml.append("</urlset>\n");
        return xml.toString();
    }

    private void appendUrl(StringBuilder sb, String loc, String lastmod, String freq, String priority) {
        sb.append("  <url>\n")
          .append("    <loc>").append(escapeXml(loc)).append("</loc>\n")
          .append("    <lastmod>").append(lastmod).append("</lastmod>\n")
          .append("    <changefreq>").append(freq).append("</changefreq>\n")
          .append("    <priority>").append(priority).append("</priority>\n")
          .append("  </url>\n");
    }

    private String resolveBaseUrl(HttpServletRequest req) {
        String fwdProto = req.getHeader("X-Forwarded-Proto");
        String fwdHost = req.getHeader("X-Forwarded-Host");
        String scheme = (fwdProto != null && !fwdProto.isBlank()) ? fwdProto.split(",")[0].trim() : req.getScheme();
        if (fwdHost != null && !fwdHost.isBlank()) {
            return scheme + "://" + fwdHost.split(",")[0].trim();
        }
        String host = req.getServerName();
        int port = req.getServerPort();
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return defaultPort ? (scheme + "://" + host) : (scheme + "://" + host + ":" + port);
    }

    private String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
