package inventory.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.dao.entity.Voucher;
import inventory.model.ShopProductView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.*;

/**
 * Trợ lý AI tư vấn mua hàng & dịch vụ dành riêng cho khách hàng trên trang /shop.
 * Tách biệt hoàn toàn với AiChatService nội bộ kho — chỉ sử dụng giá bán công khai,
 * tình trạng còn/hết hàng, bảo hành và mã giảm giá đang mở.
 */
@Service
public class ShopAiService {
    private static final Logger log = LoggerFactory.getLogger(ShopAiService.class);

    private volatile HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ShopCatalogService catalogService;
    private final VoucherService voucherService;

    @Value("${app.ai.api-url}")
    private String apiUrl;

    @Value("${app.ai.api-key:}")
    private String apiKey;

    @Value("${app.ai.model:gemini-2.5-flash}")
    private String model;

    private volatile String resolvedModel;

    public ShopAiService(ObjectMapper objectMapper,
                         ShopCatalogService catalogService,
                         VoucherService voucherService) {
        this.objectMapper = objectMapper;
        this.catalogService = catalogService;
        this.voucherService = voucherService;
    }

    public String askShoppingAdvisor(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return "Xin chào! Bạn đang tìm mua iPhone, iPad, MacBook hay phụ kiện nào? Hãy cho tôi biết ngân sách hoặc nhu cầu của bạn nhé.";
        }

        List<ShopProductView> products = safeLoadCatalog();
        List<Voucher> vouchers = safeLoadVouchers();

        if (apiKey == null || apiKey.isBlank()) {
            return buildLocalAdvisorReply(userMessage, products, vouchers);
        }

        String targetModel = (resolvedModel != null && !resolvedModel.isBlank()) ? resolvedModel : model;
        String sysPrompt = buildSystemPrompt(products, vouchers);

        try {
            HttpResponse<String> response = sendChatRequest(targetModel, sysPrompt, userMessage.trim());
            if (response.statusCode() == 404) {
                String discovered = discoverAvailableModel(targetModel);
                if (discovered != null && !discovered.equals(targetModel)) {
                    response = sendChatRequest(discovered, sysPrompt, userMessage.trim());
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        this.resolvedModel = discovered;
                    }
                }
            }
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(response.body());
                return root.path("choices").path(0).path("message").path("content")
                        .asText(buildLocalAdvisorReply(userMessage, products, vouchers));
            }
            log.warn("Shop AI API returned HTTP {}, using local advisor fallback", response.statusCode());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Shop AI request interrupted, using local fallback");
        } catch (IOException ex) {
            log.warn("Shop AI network issue: {}, using local fallback", ex.getMessage());
        }
        return buildLocalAdvisorReply(userMessage, products, vouchers);
    }

    private HttpClient getHttpClient() {
        HttpClient client = this.httpClient;
        if (client == null) {
            synchronized (this) {
                client = this.httpClient;
                if (client == null) {
                    client = HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(10))
                            .build();
                    this.httpClient = client;
                }
            }
        }
        return client;
    }

    private HttpResponse<String> sendChatRequest(String targetModel, String sysPrompt, String userMsg)
            throws IOException, InterruptedException {
        Map<String, Object> body = Map.of(
                "model", targetModel,
                "temperature", 0.35,
                "messages", List.of(
                        Map.of("role", "system", "content", sysPrompt),
                        Map.of("role", "user", "content", userMsg)
                )
        );
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        return getHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String discoverAvailableModel(String failedModel) {
        try {
            int idx = apiUrl.indexOf("/chat/completions");
            if (idx <= 0) return null;
            String modelsUrl = apiUrl.substring(0, idx) + "/models";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(modelsUrl))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", "Bearer " + apiKey)
                    .GET()
                    .build();
            HttpResponse<String> res = getHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() < 200 || res.statusCode() >= 300) return null;
            JsonNode data = objectMapper.readTree(res.body()).path("data");
            if (data.isArray()) {
                for (JsonNode item : data) {
                    String id = item.path("id").asText("");
                    if (id.contains("gemini") && id.contains("flash") && !id.equals(failedModel)) {
                        return id.startsWith("models/") ? id.substring("models/".length()) : id;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String buildSystemPrompt(List<ShopProductView> products, List<Voucher> vouchers) {
        NumberFormat nf = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là chuyên viên tư vấn bán hàng & chăm sóc khách hàng của cửa hàng Inventory Pro Store (chuyên iPhone, iPad, MacBook & phụ kiện Apple chính hãng). ")
          .append("Trả lời bằng tiếng Việt lịch sự, ngắn gọn, rõ ràng, tư vấn đúng nhu cầu & ngân sách. ")
          .append("TUYỆT ĐỐI KHÔNG đề cập tới giá nhập, tồn kho nội bộ chi tiết hay báo cáo quản trị; chỉ nói Còn hàng / Sắp hết / Tạm hết hàng.\n")
          .append("Chính sách cửa hàng: Từ iPhone 15 trở xuống chỉ bán máy Like New 99% (zin nguyên bản, pin > 90%, kiểm định 32 bước); từ iPhone 16 trở đi (iPhone 16/17/18), iPad, MacBook và phụ kiện là hàng Mới 100% nguyên seal VN/A. Thanh toán COD, VietQR hoặc trả góp 0% (đơn từ 3 triệu, 3/6/12 tháng); bảo hành 6–12 tháng; Flash Sale Giờ Vàng giữ suất tối đa 15 phút.\n\n")
          .append("DANH MỤC SẢN PHẨM ĐANG BÁN:\n");

        for (ShopProductView v : products) {
            sb.append("- ").append(v.getProduct().getName())
              .append(" [Mã: ").append(v.getProduct().getCode()).append("]")
              .append(" | Danh mục: ").append(v.getCategoryName())
              .append(" | Tình trạng: ").append(v.isLikeNewProduct() ? "Like New 99% (zin nguyên bản, pin > 90%, kiểm định 32 bước)" : "Mới 100% nguyên seal VN/A")
              .append(" | Giá niêm yết: ").append(nf.format(v.getSellPrice())).append(" ₫");
            if (v.isFlashSaleEnabled()) {
                if (v.isFlashSaleSoldOut()) {
                    sb.append(" | FLASH SALE: Đã bán hết suất");
                } else {
                    sb.append(" | ⚡ FLASH SALE: ").append(nf.format(v.getFlashSaleDisplayPrice())).append(" ₫")
                      .append(" (Còn ").append(v.getFlashSaleRemaining()).append("/").append(v.getFlashSaleQty())
                      .append(" suất, giữ tối đa 15 phút)");
                }
            }
            sb.append(" | Trạng thái: ").append(v.isInStock() ? (v.isLowStock() ? "Sắp hết hàng" : "Còn hàng") : "Tạm hết hàng")
              .append(" | Bảo hành: ").append(v.getWarrantyMonths()).append(" tháng");
            if (v.getReviewCount() > 0) {
                sb.append(" | Đánh giá: ").append(v.getAvgRating()).append("/5 (").append(v.getReviewCount()).append(" lượt)");
            }
            sb.append("\n");
        }

        if (!vouchers.isEmpty()) {
            sb.append("\nMÃ GIẢM GIÁ (VOUCHER) ĐANG MỞ:\n");
            for (Voucher vc : vouchers) {
                sb.append("- Mã ").append(vc.getCode()).append(": ").append(vc.getName())
                  .append(" (Đơn tối thiểu ").append(nf.format(vc.getMinOrderAmount())).append(" ₫)\n");
            }
        }
        return sb.toString();
    }

    private String buildLocalAdvisorReply(String question, List<ShopProductView> products, List<Voucher> vouchers) {
        String q = question.toLowerCase(Locale.ROOT);
        NumberFormat nf = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
        StringBuilder sb = new StringBuilder();

        if (q.contains("flash") || q.contains("giờ vàng") || q.contains("giữ suất") || q.contains("15 phút") || q.contains("deal")) {
            List<ShopProductView> flashList = new ArrayList<>();
            for (ShopProductView v : products) {
                if (v.isFlashSaleEnabled()) flashList.add(v);
            }
            if (flashList.isEmpty()) {
                return "Hiện chương trình Flash Sale Giờ Vàng đang chuẩn bị mở đợt mới. Bạn có thể áp dụng mã Voucher trên trang chủ /shop để nhận ưu đãi ngay!";
            }
            sb.append("Các thiết bị đang chạy **Flash Sale Giờ Vàng** tại Inventory Pro Store:\n");
            for (ShopProductView v : flashList) {
                sb.append("- **").append(v.getProduct().getName()).append("** — ");
                if (v.isFlashSaleSoldOut() || !v.isInStock()) {
                    sb.append("Đã bán hết suất Flash Sale (giá niêm yết ").append(nf.format(v.getSellPrice())).append(" ₫)\n");
                } else {
                    sb.append("**").append(nf.format(v.getFlashSaleDisplayPrice())).append(" ₫**")
                      .append(" (giá gốc ").append(nf.format(v.getSellPrice())).append(" ₫, còn ")
                      .append(v.getFlashSaleRemaining()).append("/").append(v.getFlashSaleQty()).append(" suất)\n");
                }
            }
            sb.append("\nLưu ý: Khi bấm giữ suất Flash Sale, hệ thống giữ giá ưu đãi cho bạn **tối đa 15 phút** (quá 15 phút chưa đặt đơn suất sẽ tự động hoàn lại).");
            return sb.toString();
        }

        if (q.contains("voucher") || q.contains("giảm giá") || q.contains("khuyến mãi") || q.contains("mã")) {
            if (vouchers.isEmpty()) {
                return "Hiện cửa hàng chưa có mã giảm giá công khai nào. Bạn có thể theo dõi banner trang chủ để cập nhật ưu đãi mới nhất!";
            }
            sb.append("Các mã giảm giá đang áp dụng tại Inventory Pro Store (nhấn trực tiếp vào mã để sao chép):\n");
            for (Voucher v : vouchers) {
                sb.append("- **").append(v.getCode()).append("** — ").append(v.getName())
                  .append(" (Đơn tối thiểu ").append(nf.format(v.getMinOrderAmount())).append(" ₫)\n");
            }
            sb.append("Bạn chỉ cần nhập mã ngay tại trang Giỏ hàng hoặc Thanh toán để được giảm trực tiếp.");
            return sb.toString();
        }

        if (q.contains("bảo hành") || q.contains("đổi trả") || q.contains("sửa") || q.contains("dịch vụ")) {
            return "Tất cả thiết bị Apple (iPhone, iPad, MacBook) tại cửa hàng được bảo hành chính hãng 12 tháng, phụ kiện bảo hành 6–12 tháng.\n"
                    + "Bạn có thể vào mục 'Bảo hành & Dịch vụ' (/shop/warranty) để tra cứu hạn bảo hành bằng Mã đơn hàng + SĐT hoặc gửi phiếu yêu cầu hỗ trợ kỹ thuật trực tuyến.";
        }

        if (q.contains("thanh toán") || q.contains("qr") || q.contains("cod") || q.contains("giao hàng")) {
            return "Cửa hàng hỗ trợ 2 hình thức thanh toán tiện lợi:\n"
                    + "1) COD — Thanh toán tiền mặt khi nhận hàng.\n"
                    + "2) Chuyển khoản VietQR — Hệ thống tự tạo mã QR đúng số tiền và mã đơn để bạn quét nhanh.\n"
                    + "Sau khi đặt hàng, bạn theo dõi tiến độ giao hàng ngay tại mục 'Đơn hàng của tôi'.";
        }

        if (q.contains("like new") || q.contains("likenew") || q.contains("máy cũ") || q.contains("99%") || q.contains("tình trạng")) {
            sb.append("Quy định tình trạng máy tại Inventory Pro Store:\n")
              .append("- **iPhone 15 trở xuống** (iPhone 15/15 Pro/15 Pro Max, 14, 13, 12, 11, 8...): **Like New 99%** — Zin nguyên bản, pin > 90%, kiểm định 32 bước kỹ thuật.\n")
              .append("- **Từ iPhone 16 trở đi** (iPhone 16, 17, 18), iPad, MacBook & Phụ kiện Apple: **Mới 100% nguyên seal VN/A**.\n\n");
            int cnt = 0;
            for (ShopProductView v : products) {
                if (!v.isLikeNewProduct() || !v.isInStock()) continue;
                if (cnt++ >= 4) break;
                sb.append("- **").append(v.getProduct().getName()).append("** (Like New 99%) — ")
                  .append(nf.format(v.isHasFlashDiscount() && !v.isFlashSaleSoldOut() ? v.getFlashSaleDisplayPrice() : v.getSellPrice())).append(" ₫\n");
            }
            return sb.toString();
        }

        // Lọc theo danh mục/từ khóa sản phẩm cụ thể
        List<ShopProductView> matched = new ArrayList<>();
        for (ShopProductView v : products) {
            String hay = (v.getProduct().getName() + " " + v.getCategoryName() + " " + v.getProduct().getCode()).toLowerCase(Locale.ROOT);
            if ((q.contains("iphone") && hay.contains("iphone"))
                    || (q.contains("ipad") && hay.contains("ipad"))
                    || ((q.contains("macbook") || q.contains("laptop")) && hay.contains("macbook"))
                    || ((q.contains("phụ kiện") || q.contains("sạc") || q.contains("ốp")) && (hay.contains("phụ kiện") || hay.contains("sạc") || hay.contains("ốp")))) {
                matched.add(v);
            }
        }

        if (matched.isEmpty()) {
            // Mặc định gợi ý top sản phẩm đang còn hàng
            for (ShopProductView v : products) {
                if (v.isInStock()) matched.add(v);
                if (matched.size() >= 4) break;
            }
        }

        if (matched.isEmpty()) {
            return "Hiện các sản phẩm đang được cập nhật tồn kho. Bạn vui lòng xem thêm tại trang Gian hàng /shop nhé!";
        }

        sb.append("Gợi ý sản phẩm phù hợp đang có tại cửa hàng:\n");
        int count = 0;
        for (ShopProductView v : matched) {
            if (count++ >= 5) break;
            sb.append("- ").append(v.getProduct().getName())
              .append(v.isLikeNewProduct() ? " [Like New 99%]" : " [Mới 100%]")
              .append(" — ").append(nf.format(v.isHasFlashDiscount() && !v.isFlashSaleSoldOut() ? v.getFlashSaleDisplayPrice() : v.getSellPrice())).append(" ₫")
              .append(v.isHasFlashDiscount() && !v.isFlashSaleSoldOut() ? " (⚡ Flash Sale -" + v.getFlashDiscountPercent() + "%)" : "")
              .append(" (").append(v.isInStock() ? "Còn hàng" : "Tạm hết hàng")
              .append(", BH ").append(v.getWarrantyMonths()).append(" tháng)\n");
        }
        if (!vouchers.isEmpty()) {
            sb.append("\nMẹo tiết kiệm: Nhấn để chép mã **").append(vouchers.get(0).getCode())
              .append("** và áp dụng tại Giỏ hàng nhé!");
        }
        return sb.toString();
    }

    private List<ShopProductView> safeLoadCatalog() {
        try {
            return catalogService.browseProducts("", null, "default");
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<Voucher> safeLoadVouchers() {
        try {
            return voucherService.findActivePublicVouchers();
        } catch (Exception ex) {
            return List.of();
        }
    }
}
