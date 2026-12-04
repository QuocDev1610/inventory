package inventory.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.model.ApiBusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.*;

@Service
public class AiChatService {
    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ObjectMapper objectMapper;
    private final DashboardService dashboardService;

    @Value("${app.ai.api-url}")
    private String apiUrl;

    @Value("${app.ai.api-key:}")
    private String apiKey;

    @Value("${app.ai.model:gemini-2.5-flash}")
    private String model;

    // Cache model hoạt động gần nhất sau khi tự phát hiện nếu model cấu hình bị 404
    private volatile String resolvedModel;

    public AiChatService(ObjectMapper objectMapper, DashboardService dashboardService) {
        this.objectMapper = objectMapper;
        this.dashboardService = dashboardService;
    }

    public String ask(String userMessage) {
        DashboardService.DashboardSummary summary = safeLoadSummary();


        if (apiKey == null || apiKey.isBlank()) {
            return buildLocalInventoryReply(userMessage, summary);
        }

        String targetModel = (resolvedModel != null && !resolvedModel.isBlank()) ? resolvedModel : model;
        try {
            HttpResponse<String> response = sendChatRequest(targetModel, systemPrompt(summary), userMessage.trim());

            // Nếu model cấu hình cũ (VD gemini-1.5-flash) bị Google trả 404 -> tự tìm model khả dụng từ /openai/models và thử lại
            if (response.statusCode() == 404) {
                log.warn("AI model '{}' returned HTTP 404 ({}). Discovering active Gemini model...",
                        targetModel, response.body());
                String discovered = discoverAvailableChatModel(targetModel);
                if (discovered != null && !discovered.equals(targetModel)) {
                    log.info("Retrying AI chat with active model '{}'", discovered);
                    response = sendChatRequest(discovered, systemPrompt(summary), userMessage.trim());
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        this.resolvedModel = discovered;
                    }
                }
            }

            if (response.statusCode() == 429) {
                throw new ApiBusinessException(HttpStatus.TOO_MANY_REQUESTS,
                        "Trợ lý AI đang quá tải, vui lòng thử lại sau ít phút.");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("AI API error status={} model={} body={}",
                        response.statusCode(), targetModel, response.body());
                throw new ApiBusinessException(HttpStatus.BAD_GATEWAY,
                        "Dịch vụ AI tạm thời lỗi (HTTP " + response.statusCode() + ").");
            }

            JsonNode root = objectMapper.readTree(response.body());
            return root.path("choices").path(0).path("message").path("content")
                    .asText("Xin lỗi, tôi chưa thể trả lời câu hỏi này.");

        } catch (ApiBusinessException ex) {
            throw ex;
        } catch (HttpTimeoutException ex) {
            log.warn("AI request timed out");
            throw new ApiBusinessException(HttpStatus.GATEWAY_TIMEOUT,
                    "Trợ lý AI phản hồi quá chậm. Vui lòng thử lại.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiBusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Yêu cầu AI bị gián đoạn.");
        } catch (IOException ex) {
            log.error("Network error calling AI API", ex);
            throw new ApiBusinessException(HttpStatus.BAD_GATEWAY, "Không thể kết nối tới dịch vụ AI.");
        }
    }

    private HttpResponse<String> sendChatRequest(String targetModel, String sysPrompt, String userMsg)
            throws IOException, InterruptedException {
        Map<String, Object> body = Map.of(
                "model", targetModel,
                "temperature", 0.3,
                "messages", List.of(
                        Map.of("role", "system", "content", sysPrompt),
                        Map.of("role", "user", "content", userMsg)
                )
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(25))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String discoverAvailableChatModel(String failedModel) {
        try {
            String modelsUrl = deriveModelsUrl(apiUrl);
            if (modelsUrl == null) return null;

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(modelsUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + apiKey)
                    .GET()
                    .build();

            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                log.warn("Failed to list AI models status={}", res.statusCode());
                return null;
            }

            JsonNode data = objectMapper.readTree(res.body()).path("data");
            if (!data.isArray()) return null;

            List<String> flashCandidates = new ArrayList<>();
            List<String> geminiCandidates = new ArrayList<>();

            for (JsonNode item : data) {
                String rawId = item.path("id").asText("");
                String cleanId = rawId.startsWith("models/") ? rawId.substring("models/".length()) : rawId;
                String lower = cleanId.toLowerCase(Locale.ROOT);
                if (cleanId.isBlank() || cleanId.equals(failedModel) || !lower.contains("gemini")) {
                    continue;
                }
                if (lower.contains("embedding") || lower.contains("imagen") || lower.contains("veo")
                        || lower.contains("tts") || lower.contains("audio") || lower.contains("robotics")
                        || lower.contains("computer-use")) {
                    continue;
                }
                if (lower.contains("flash")) {
                    flashCandidates.add(cleanId);
                } else {
                    geminiCandidates.add(cleanId);
                }
            }

            // Ưu tiên các model flash mới nhất (sắp xếp giảm dần theo tên version)
            flashCandidates.sort(Comparator.reverseOrder());
            if (!flashCandidates.isEmpty()) {
                return flashCandidates.get(0);
            }
            geminiCandidates.sort(Comparator.reverseOrder());
            return !geminiCandidates.isEmpty() ? geminiCandidates.get(0) : null;
        } catch (Exception ex) {
            log.warn("Auto model discovery error: {}", ex.getMessage());
            return null;
        }
    }

    private String deriveModelsUrl(String completionUrl) {
        if (completionUrl == null || completionUrl.isBlank()) return null;
        if (completionUrl.endsWith("/chat/completions")) {
            return completionUrl.substring(0, completionUrl.length() - "/chat/completions".length()) + "/models";
        }
        return "https://generativelanguage.googleapis.com/v1beta/openai/models";
    }

    private DashboardService.DashboardSummary safeLoadSummary() {
        try {
            return dashboardService.getSummary();
        } catch (Exception ex) {
            log.warn("Could not load warehouse context for AI: {}", ex.getMessage());
            return new DashboardService.DashboardSummary();
        }
    }

    private String systemPrompt(DashboardService.DashboardSummary summary) {
        return "Bạn là trợ lý AI của hệ thống Quản lý kho Inventory Pro.\n"
                + "Hãy trả lời bằng tiếng Việt, ngắn gọn, chính xác.\n"
                + "Các phân hệ hiện có: Tổng quan (/dashboard), Danh mục (/category/list), Sản phẩm (/product-info/list), "
                + "Tồn kho (/product-in-stock/list), Cảnh báo tồn thấp (/stock-alert/list), Nhà cung cấp (/supplier/list), "
                + "Nhập kho (/goods-receipt/list), Xuất kho (/goods-issue/list), Kiểm kê kho (/stock-check/list), "
                + "Lịch sử kho (/history/list), Tài khoản & Phân quyền.\n\n"
                + "Dữ liệu kho hiện tại trong CSDL:\n"
                + formatSnapshot(summary) + "\n"
                + "Nếu câu hỏi ngoài phạm vi quản lý kho, hãy lịch sự từ chối.";
    }

    private String buildLocalInventoryReply(String userMessage, DashboardService.DashboardSummary summary) {
        String q = userMessage != null ? userMessage.trim().toLowerCase(Locale.ROOT) : "";
        StringBuilder sb = new StringBuilder();

        if (q.contains("sắp hết") || q.contains("hết hàng") || q.contains("cảnh báo") || q.contains("nhập bù")) {
            sb.append("Cảnh báo tồn kho hiện tại:\n")
              .append("- Hết hàng (= 0): ").append(summary.outOfStockCount).append(" sản phẩm\n")
              .append("- Dưới định mức tối thiểu: ").append(summary.lowStockCount).append(" sản phẩm\n");

            if (!summary.alertItems.isEmpty()) {
                sb.append("\nDanh sách cần ưu tiên nhập bù:\n");
                int limit = Math.min(5, summary.alertItems.size());
                for (int i = 0; i < limit; i++) {
                    DashboardService.StockAlertItem item = summary.alertItems.get(i);
                    sb.append("• ").append(item.getProduct().getCode())
                      .append(" - ").append(item.getProduct().getName())
                      .append(" (Còn ").append(item.getCurrentQty())
                      .append(" / ngưỡng ").append(item.getMinStock()).append(")\n");
                }
                sb.append("Bạn có thể vào mục Cảnh báo tồn kho (/stock-alert/list) để bấm + Nhập bù nhanh.");
            } else {
                sb.append("Hiện toàn bộ mặt hàng đều đạt định mức an toàn.");
            }
        } else if (q.contains("kiểm kê") || q.contains("điều chỉnh")) {
            sb.append("Quy trình kiểm kê & cân bằng tồn kho:\n")
              .append("1. Mở mục Kiểm kê kho (/stock-check/list) và nhấn + Tạo phiếu kiểm kê.\n")
              .append("2. Chọn sản phẩm cần kiểm: hệ thống tự điền số lượng tồn hiện có.\n")
              .append("3. Nhập số lượng đếm thực tế và lý do chênh lệch -> Lưu để tự động cập nhật Tồn kho & Lịch sử.");
        } else if (q.contains("nhập") || q.contains("xuất") || q.contains("excel")) {
            sb.append("Thao tác Nhập / Xuất kho trong 30 ngày qua:\n")
              .append("- Phiếu nhập: ").append(summary.receiptCount30d).append(" phiếu (/goods-receipt/list)\n")
              .append("- Phiếu xuất: ").append(summary.issueCount30d).append(" phiếu (/goods-issue/list)\n")
              .append("Bạn có thể chọn Nhà cung cấp khi lập phiếu nhập và nhấn Xuất Excel ngay tại trang danh sách.");
        } else {
            sb.append("Tóm tắt tình hình kho hiện tại:\n").append(formatSnapshot(summary));
        }

        sb.append("\n\n(Chế độ tra cứu dữ liệu kho cục bộ — cấu hình GEMINI_API_KEY để bật hội thoại AI nâng cao)");
        return sb.toString();
    }

    private String formatSnapshot(DashboardService.DashboardSummary summary) {
        NumberFormat nf = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN"));
        StringBuilder sb = new StringBuilder();
        sb.append("- Tổng sản phẩm: ").append(summary.totalProducts)
          .append(" | Danh mục: ").append(summary.totalCategories)
          .append(" | Nhà cung cấp: ").append(summary.totalSuppliers).append("\n")
          .append("- Tổng lượng tồn: ").append(nf.format(summary.totalStockUnits)).append(" đơn vị\n")
          .append("- Giá trị hàng tồn: ").append(nf.format(summary.totalStockValue)).append(" ₫\n")
          .append("- Cảnh báo: ").append(summary.outOfStockCount).append(" hết hàng, ")
          .append(summary.lowStockCount).append(" sắp hết\n")
          .append("- Giao dịch 30 ngày: ").append(summary.receiptCount30d).append(" nhập, ")
          .append(summary.issueCount30d).append(" xuất");
        if (!summary.alertItems.isEmpty()) {
            sb.append("\n- Một số mã dưới ngưỡng: ");
            int limit = Math.min(5, summary.alertItems.size());
            for (int i = 0; i < limit; i++) {
                DashboardService.StockAlertItem item = summary.alertItems.get(i);
                if (i > 0) sb.append(", ");
                sb.append(item.getProduct().getCode()).append(" (").append(item.getCurrentQty())
                  .append("/").append(item.getMinStock()).append(")");
            }
        }
        return sb.toString();
    }
}
