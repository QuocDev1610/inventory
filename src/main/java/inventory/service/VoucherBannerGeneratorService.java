package inventory.service;

import inventory.dao.entity.Voucher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.CubicCurve2D;
import java.io.InputStream;
import java.io.IOException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared 900 × 320 artwork for storefront, admin preview and downloadable vouchers. */
@Service
public class VoucherBannerGeneratorService {
    private static final Logger log = LoggerFactory.getLogger(VoucherBannerGeneratorService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Value("${app.upload.dir:D:/upload}")
    private String uploadDir;

    private static final int WIDTH = 900;
    private static final int HEIGHT = 320;
    private static final String FONT = Font.SANS_SERIF;

    private enum Theme {
        TET_RED_GOLD(0x72091F, 0xD51B2E, 0xFFE299, 0xFD9F31, "iphone-17-pro-max-2", "LÌ XÌ TẾT"),
        CHRISTMAS_RED(0x610F36, 0xCA214B, 0xFFE3C4, 0xFF8CA2, "iphone-17-pro-max-1", "GIÁNG SINH"),
        APPLE_BLUE(0x082059, 0x1257CF, 0xC7F8FF, 0x56D4FF, "ipad-air-m2-1", "ƯU ĐÃI"),
        MIDNIGHT_GOLD(0x15111B, 0x4C2B25, 0xFFE2A4, 0xCF8633, "iphone-16-pro-max-1", "ĐẶC QUYỀN"),
        TITANIUM_DARK(0x111526, 0x3D426C, 0xE2DCFF, 0xAEA3FF, "macbook-pro-m4-1", "ƯU ĐÃI");

        final Color start, end, ink, glow;
        final String label;
        final BufferedImage device;

        Theme(int start, int end, int ink, int glow, String asset, String label) {
            this.start = new Color(start);
            this.end = new Color(end);
            this.ink = new Color(ink);
            this.glow = new Color(glow);
            this.label = label;
            this.device = loadDevice(asset);
        }

        static Theme forVoucher(Voucher voucher) {
            try {
                return valueOf(voucher.getBannerTheme().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return APPLE_BLUE;
            }
        }
    }

    private static BufferedImage loadDevice(String asset) {
        String path = "/static/assets/img/cutouts/" + asset + ".png";
        try (InputStream in = VoucherBannerGeneratorService.class.getResourceAsStream(path)) {
            if (in != null) return ImageIO.read(in);
        } catch (IOException ex) {
            log.warn("Cannot read voucher image {}", asset, ex);
        }
        return null;
    }

    public byte[] renderVoucherBannerPng(Voucher voucher) {
        Theme theme = Theme.forVoucher(voucher);
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            drawArtwork(g, theme);
            drawOffer(g, theme, voucher);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(image, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo ảnh voucher", ex);
        } finally {
            g.dispose();
        }
    }

    private static void drawOffer(Graphics2D g, Theme theme, Voucher voucher) {
        String name = voucher.getName() == null ? "" : voucher.getName().trim();
        String title = name.isEmpty() || name.length() > 26 ? theme.label : name.toUpperCase(Locale.ROOT);
        g.setColor(theme.ink);
        text(g, "NOVAAPPLE   /   " + title, 40, 50, 505, 23);
        g.setColor(Color.WHITE);
        text(g, "Giảm", 38, 148, 164, 60);
        g.setColor(theme.ink);
        text(g, voucher.getShortDiscountBadge(), 214, 150, 335, 105);

        String terms = voucher.getOfferConditions();
        g.setColor(Color.WHITE);
        text(g, terms, 41, 200, 507, 31);

        String code = voucher.getCode() == null ? "" : voucher.getCode().trim();
        String expiry = voucher.getEndDate() == null ? "" : "HSD  " + DATE_FMT.format(voucher.getEndDate());
        g.setFont(new Font(FONT, Font.BOLD, 31));
        int width = Math.min(expiry.isEmpty() ? 505 : 295, Math.max(155, g.getFontMetrics().stringWidth(code) + 45));
        g.setColor(theme.ink);
        g.fillRoundRect(40, 231, width, 58, 18, 18);
        g.setColor(theme.start);
        text(g, code, 61, 270, width - 42, 31);
        g.setColor(Color.WHITE);
        text(g, expiry, 59 + width, 268, 490 - width, 22);
    }

    private static void text(Graphics2D g, String value, int x, int y, int width, int size) {
        if (value.isEmpty()) return;
        Font font = new Font(FONT, Font.BOLD, size);
        int measured = g.getFontMetrics(font).stringWidth(value);
        if (measured > width) font = font.deriveFont((float) size * width / measured);
        g.setFont(font);
        g.drawString(value, x, y);
    }

    private static void drawArtwork(Graphics2D g, Theme theme) {
        g.setPaint(new GradientPaint(0, 0, theme.start, WIDTH, HEIGHT, theme.end));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        g.setPaint(new RadialGradientPaint(727, 164, 310, new float[]{0, 1},
                new Color[]{theme.glow, new Color(theme.glow.getRGB() & 0xffffff, true)}));
        g.fillRect(395, 0, 505, HEIGHT);
        g.setColor(new Color(255, 255, 255, 34));
        g.fillOval(573, 13, 294, 294);
        g.setColor(new Color(255, 255, 255, 98));
        g.drawOval(573, 13, 294, 294);
        g.drawOval(559, -1, 322, 322);
        g.setColor(new Color(255, 255, 255, 46));
        for (int i = 0; i < 14; i++) {
            g.draw(new CubicCurve2D.Double(283, 358 + i, 485, 148 + i * 8,
                    625, 469 - i * 4, 958, 153 + i * 8));
        }
        g.setColor(new Color(8, 4, 25, 60));
        g.fillOval(601, 279, 237, 20);
        if (theme.device != null) {
            int height = theme == Theme.TITANIUM_DARK ? 248 : 284;
            int width = Math.round(height * (float) theme.device.getWidth() / theme.device.getHeight());
            Graphics2D layer = (Graphics2D) g.create();
            try {
                layer.rotate(Math.toRadians(theme == Theme.TITANIUM_DARK ? -6 : 9), 721, 160);
                layer.drawImage(theme.device, 721 - width / 2, 160 - height / 2, width, height, null);
            } finally {
                layer.dispose();
            }
        } else {
            g.setColor(theme.ink);
            text(g, "%", 650, 209, 170, 128);
        }
        ornament(g, theme, 581, 86, 19);
        ornament(g, theme, 853, 231, 28);
        ornament(g, theme, 880, 192, 10);
        ornament(g, theme, 864, 46, 14);
        ornament(g, theme, 565, 247, 11);
    }

    private static void ornament(Graphics2D g, Theme theme, int x, int y, int r) {
        Graphics2D shape = (Graphics2D) g.create();
        try {
            shape.translate(x, y);
            shape.setColor(theme.ink);
            if (theme == Theme.TET_RED_GOLD) {
                for (int i = 0; i < 5; i++) {
                    shape.fillOval(-r / 2, -r, r, r);
                    shape.rotate(Math.PI * 2 / 5);
                }
                shape.setColor(theme.end);
                shape.fillOval(-r / 5, -r / 5, r * 2 / 5, r * 2 / 5);
            } else if (theme == Theme.CHRISTMAS_RED) {
                shape.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 6; i++) {
                    shape.drawLine(0, 0, 0, -r);
                    shape.drawLine(0, -r / 2, r / 4, -r * 3 / 4);
                    shape.drawLine(0, -r / 2, -r / 4, -r * 3 / 4);
                    shape.rotate(Math.PI / 3);
                }
            } else {
                int k = r / 4;
                shape.fillPolygon(new int[]{0,k,r,k,0,-k,-r,-k}, new int[]{-r,-k,0,k,r,k,0,-k}, 8);
            }
        } finally {
            shape.dispose();
        }
    }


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

}
