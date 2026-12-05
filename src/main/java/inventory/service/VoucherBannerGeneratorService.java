package inventory.service;

import inventory.dao.entity.Voucher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Tự động tạo ảnh Banner Voucher PNG chuẩn độ phân giải cao (900x320)
 * bằng Java Graphics2D với 5 chủ đề giao diện Apple / Lễ hội Giáng Sinh.
 */
@Service
public class VoucherBannerGeneratorService {
    private static final Logger log = LoggerFactory.getLogger(VoucherBannerGeneratorService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Value("${app.upload.dir:D:/upload}")
    private String uploadDir;

    public byte[] renderVoucherBannerPng(Voucher voucher) {
        int w = 900;
        int h = 320;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            String theme = voucher != null ? voucher.getBannerTheme().toUpperCase(Locale.ROOT) : "APPLE_BLUE";
            Color[] palette = resolvePalette(theme);
            Color bgStart = palette[0];
            Color bgEnd = palette[1];
            Color accent = palette[2];
            Color accentSoft = palette[3];
            Color badgeText = palette[4];

            // Outer rounded card clip
            RoundRectangle2D.Double cardShape = new RoundRectangle2D.Double(0, 0, w, h, 36, 36);
            g.setClip(cardShape);

            // Base rich diagonal gradient
            g.setPaint(new GradientPaint(0, 0, bgStart, w, h, bgEnd));
            g.fillRect(0, 0, w, h);

            // Ambient glowing bokeh orbs
            g.setPaint(new RadialGradientPaint(
                    new Point(w - 110, 50), 260f,
                    new float[]{0f, 1f},
                    new Color[]{new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 110), new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 0)}
            ));
            g.fillRect(0, 0, w, h);

            g.setPaint(new RadialGradientPaint(
                    new Point(140, h - 20), 230f,
                    new float[]{0f, 1f},
                    new Color[]{new Color(accentSoft.getRed(), accentSoft.getGreen(), accentSoft.getBlue(), 85), new Color(accentSoft.getRed(), accentSoft.getGreen(), accentSoft.getBlue(), 0)}
            ));
            g.fillRect(0, 0, w, h);

            // Subtle architectural grid lines
            g.setColor(new Color(255, 255, 255, 13));
            g.setStroke(new BasicStroke(1f));
            for (int gx = 40; gx < w; gx += 44) {
                g.drawLine(gx, 0, gx, h);
            }
            for (int gy = 40; gy < h; gy += 44) {
                g.drawLine(0, gy, w, gy);
            }

            // Extra festive snowflakes for CHRISTMAS_RED theme
            if ("CHRISTMAS_RED".equals(theme)) {
                drawSnowflakeDecor(g, 795, 62, 18, new Color(255, 255, 255, 70));
                drawSnowflakeDecor(g, 848, 128, 11, new Color(254, 240, 138, 90));
                drawSnowflakeDecor(g, 245, 52, 12, new Color(255, 255, 255, 65));
                drawSnowflakeDecor(g, 755, 255, 14, new Color(255, 255, 255, 55));
            }

            // Left Discount Stub Panel (x: 0..292)
            int stubX = 292;
            g.setColor(new Color(255, 255, 255, 18));
            g.fillRect(0, 0, stubX, h);

            // Dashed Perforation Line
            g.setColor(new Color(255, 255, 255, 110));
            float[] dash = {8f, 8f};
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0f, dash, 0f));
            g.drawLine(stubX, 24, stubX, h - 24);
            g.setStroke(new BasicStroke(1f));

            // Top & Bottom Ticket Cutout Notches
            g.setComposite(AlphaComposite.Clear);
            g.fill(new Ellipse2D.Double(stubX - 18, -18, 36, 36));
            g.fill(new Ellipse2D.Double(stubX - 18, h - 18, 36, 36));
            g.setComposite(AlphaComposite.SrcOver);

            // Subtle diagonal highlight shimmer across top-right corner
            Polygon shimmer = new Polygon(
                    new int[]{w - 230, w - 115, w - 20, w - 135},
                    new int[]{0, 0, h, h},
                    4
            );
            g.setColor(new Color(255, 255, 255, 16));
            g.fillPolygon(shimmer);

            // Subtle inner white highlight rim
            g.setColor(new Color(255, 255, 255, 42));
            g.setStroke(new BasicStroke(2f));
            g.draw(new RoundRectangle2D.Double(1, 1, w - 2, h - 2, 34, 34));

            // Pick clean Unicode Vietnamese font
            String uiFont = pickFontName("Segoe UI", "Arial", "SansSerif");
            String monoFont = pickFontName("Consolas", "Courier New", "Monospaced");

            // === LEFT STUB TEXT ===
            String kicker = Voucher.TYPE_PERCENT.equalsIgnoreCase(voucher.getDiscountType()) ? "GIẢM ĐẾN" : "GIẢM NGAY";
            String amountText = voucher.getShortDiscountBadge();
            String subLbl = voucher.getDiscountSubLabel();

            g.setFont(new Font(uiFont, Font.BOLD, 16));
            g.setColor(accentSoft);
            drawCenteredString(g, kicker, 0, stubX, 96);

            int amtSize = amountText.length() > 4 ? 64 : 78;
            g.setFont(new Font(uiFont, Font.BOLD, amtSize));
            g.setColor(Color.WHITE);
            drawCenteredString(g, amountText, 0, stubX, 178);

            // Sub-label pill
            g.setFont(new Font(uiFont, Font.BOLD, 15));
            FontMetrics fmSub = g.getFontMetrics();
            int subW = fmSub.stringWidth(subLbl) + 32;
            int subX = (stubX - subW) / 2;
            g.setColor(new Color(255, 255, 255, 26));
            g.fill(new RoundRectangle2D.Double(subX, 206, subW, 34, 34, 34));
            g.setColor(new Color(255, 255, 255, 70));
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Double(subX, 206, subW, 34, 34, 34));
            g.setColor(Color.WHITE);
            drawCenteredString(g, subLbl, subX, subW, 229);

            // === RIGHT CONTENT AREA (x: 332..860) ===
            int rx = 332;
            int maxW = w - rx - 38;

            // Brand eyebrow pill
            String brandTag = "CHRISTMAS_RED".equals(theme)
                    ? "INVENTORY PRO STORE  ·  ƯU ĐÃI GIÁNG SINH VN/A"
                    : "INVENTORY PRO STORE  ·  VOUCHER CHÍNH HÃNG VN/A";
            g.setFont(new Font(uiFont, Font.BOLD, 13));
            g.setColor(accentSoft);
            g.drawString(brandTag, rx, 56);

            // Voucher Program Name (wrapped up to 2 lines cleanly)
            String title = voucher.getName() != null ? voucher.getName().trim() : "Ưu đãi Apple chính hãng";
            g.setFont(new Font(uiFont, Font.BOLD, 28));
            g.setColor(Color.WHITE);
            drawWrappedText(g, title, rx, 102, maxW, 36, 2);

            // Condition & Validity Row
            String cond = voucher.getMinOrderShortLabel();
            String validUntil = voucher.getEndDate() != null
                    ? "HSD: " + voucher.getEndDate().format(DATE_FMT)
                    : "Không giới hạn ngày";
            String quotaTxt = "Còn " + voucher.getRemainingCount() + " lượt";

            g.setFont(new Font(uiFont, Font.PLAIN, 16));
            g.setColor(new Color(226, 232, 240, 235));
            g.drawString(cond + "   •   " + validUntil + "   •   " + quotaTxt, rx, 186);

            // Code Box + CTA Badge
            String code = voucher.getCode() != null ? voucher.getCode().trim().toUpperCase(Locale.ROOT) : "APPLE";
            g.setFont(new Font(monoFont, Font.BOLD, 24));
            FontMetrics fmCode = g.getFontMetrics();
            int codeBoxW = Math.max(210, fmCode.stringWidth(code) + 46);
            int codeBoxH = 54;
            int codeBoxY = 222;

            // Frosted White Code Pill (centered code text)
            g.setColor(new Color(255, 255, 255, 242));
            g.fill(new RoundRectangle2D.Double(rx, codeBoxY, codeBoxW, codeBoxH, 16, 16));
            g.setColor(badgeText);
            drawCenteredString(g, code, rx, codeBoxW, codeBoxY + 35);

            // "NHẬP MÃ TẠI GIỎ HÀNG" micro hint on the right
            int hintX = rx + codeBoxW + 18;
            if (hintX + 120 < w - 24) {
                g.setFont(new Font(uiFont, Font.BOLD, 14));
                g.setColor(Color.WHITE);
                g.drawString("Áp dụng tại Giỏ hàng", hintX, codeBoxY + 24);
                g.setFont(new Font(uiFont, Font.PLAIN, 13));
                g.setColor(new Color(226, 232, 240, 210));
                g.drawString("Thanh toán COD & VietQR", hintX, codeBoxY + 44);
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tạo ảnh banner voucher: " + ex.getMessage(), ex);
        } finally {
            g.dispose();
        }
    }

    /**
     * Generates and persists the Voucher Banner PNG file under uploadDir/voucher-banners/
     * and returns the cache-busted public banner URL.
     */
    public String generateAndStoreBanner(Voucher voucher) {
        if (voucher == null) return "";
        byte[] png = renderVoucherBannerPng(voucher);
        String safeCode = (voucher.getCode() != null ? voucher.getCode() : "VOUCHER")
                .replaceAll("[^A-Za-z0-9_-]", "")
                .toUpperCase(Locale.ROOT);
        if (safeCode.isEmpty()) safeCode = "VOUCHER";

        try {
            Path dir = Paths.get(uploadDir, "voucher-banners").toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path file = dir.resolve("voucher-" + safeCode + ".png");
            Files.write(file, png);
        } catch (Exception ex) {
            log.warn("Could not write voucher banner PNG to disk (will still serve dynamically): {}", ex.getMessage());
        }

        long ts = System.currentTimeMillis();
        if (voucher.getId() != null && voucher.getId() > 0) {
            return "/api/shop/voucher/banner/" + voucher.getId() + ".png?v=" + ts;
        }
        return "/upload/voucher-banners/voucher-" + safeCode + ".png?v=" + ts;
    }

    private Color[] resolvePalette(String theme) {
        switch (theme) {
            case "CHRISTMAS_RED":
                return new Color[]{
                        new Color(127, 29, 29),   // deep crimson
                        new Color(185, 28, 28),   // festive red
                        new Color(251, 191, 36),  // warm gold glow
                        new Color(254, 240, 138), // soft gold text
                        new Color(153, 27, 27)    // code text
                };
            case "EMERALD_TECH":
                return new Color[]{
                        new Color(6, 78, 59),     // deep pine emerald
                        new Color(13, 148, 136),  // vibrant teal
                        new Color(52, 211, 153),  // mint glow
                        new Color(167, 243, 208), // soft mint text
                        new Color(4, 120, 87)     // code text
                };
            case "MIDNIGHT_GOLD":
                return new Color[]{
                        new Color(11, 18, 34),    // obsidian navy
                        new Color(30, 41, 59),    // slate midnight
                        new Color(245, 158, 11),  // luxury amber gold
                        new Color(253, 230, 138), // champagne text
                        new Color(15, 23, 42)     // code text
                };
            case "TITANIUM_DARK":
                return new Color[]{
                        new Color(24, 24, 27),    // space black
                        new Color(63, 63, 70),    // titanium grey
                        new Color(212, 191, 165), // desert titanium glow
                        new Color(231, 229, 228), // stone light text
                        new Color(24, 24, 27)     // code text
                };
            case "APPLE_BLUE":
            default:
                return new Color[]{
                        new Color(7, 20, 44),     // deep keynote blue
                        new Color(0, 113, 227),   // Apple Blue
                        new Color(56, 189, 248),  // sky glow
                        new Color(186, 230, 253), // sky light text
                        new Color(0, 113, 227)    // code text
                };
        }
    }

    private void drawSnowflakeDecor(Graphics2D g, int cx, int cy, int r, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx - r, cy, cx + r, cy);
        g.drawLine(cx, cy - r, cx, cy + r);
        int d = (int) Math.round(r * 0.7);
        g.drawLine(cx - d, cy - d, cx + d, cy + d);
        g.drawLine(cx - d, cy + d, cx + d, cy - d);
    }

    private void drawCenteredString(Graphics2D g, String text, int x, int boxWidth, int baselineY) {
        FontMetrics fm = g.getFontMetrics();
        int tx = x + (boxWidth - fm.stringWidth(text)) / 2;
        g.drawString(text, tx, baselineY);
    }

    private void drawWrappedText(Graphics2D g, String text, int x, int y, int maxW, int lineH, int maxLines) {
        FontMetrics fm = g.getFontMetrics();
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        int lineCount = 0;
        for (int i = 0; i < words.length; i++) {
            String candidate = line.length() == 0 ? words[i] : line + " " + words[i];
            if (fm.stringWidth(candidate) <= maxW) {
                line.setLength(0);
                line.append(candidate);
            } else {
                lineCount++;
                if (lineCount >= maxLines) {
                    String clipped = line.toString();
                    while (clipped.length() > 3 && fm.stringWidth(clipped + "…") > maxW) {
                        clipped = clipped.substring(0, clipped.length() - 1);
                    }
                    g.drawString(clipped + "…", x, y + (lineCount - 1) * lineH);
                    return;
                }
                g.drawString(line.toString(), x, y + (lineCount - 1) * lineH);
                line.setLength(0);
                line.append(words[i]);
            }
        }
        if (line.length() > 0 && lineCount < maxLines) {
            g.drawString(line.toString(), x, y + lineCount * lineH);
        }
    }

    private String pickFontName(String... preferred) {
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String pref : preferred) {
            for (String av : available) {
                if (av.equalsIgnoreCase(pref)) return av;
            }
        }
        return Font.SANS_SERIF;
    }
}
