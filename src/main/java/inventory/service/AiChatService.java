package inventory.service;


import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

@Service
public class AiChatService {
    private final HttpClient httpClient = HttpClient.newHttpClient();//gui cac yeu cau mang ra interrnet
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${app.ai.api-url}")
    private String apiUrl;

    @Value("${app.ai.api-key}")
    private String apiKey;

    @Value("${app.ai.model}")
    private String model;

    public String ask(String userMessage) {
        try {
            Map<String, Object> body = Map.of(
                    "model", model,
                    "temperature", 0.3,//chi so sang tao
                    "messages", List.of(
                            Map.of(
                                    "role", "system",
                                    "content", systemPrompt()
                            ),
                            Map.of(
                                    "role", "user",
                                    "content", userMessage
                            )
                    )
            );

            String jsonBody = objectMapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()  // thiet lap request gui di
                    .uri(URI.create(apiUrl))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)//chung minh quyen dung dich vu
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("AI API trả lỗi: " + response.statusCode());
            }

            JsonNode root = objectMapper.readTree(response.body());
            return root.path("choices")
                    .path(0)
                    .path("message")
                    .path("content")
                    .asText("Xin lỗi, tôi chưa thể trả lời câu hỏi này.");

        } catch (Exception ex) {
            throw new IllegalStateException("Không thể kết nối tới AI. Vui lòng thử lại sau.", ex);
        }
    }

    private String systemPrompt() {
        return "Bạn là trợ lý AI của hệ thống Quản lý kho.\n" +
                "Hãy trả lời bằng tiếng Việt, ngắn gọn, dễ hiểu.\n" +
                "Chỉ hướng dẫn người dùng sử dụng phần mềm quản lý kho.\n" +
                "Các chức năng chính gồm:\n" +
                "- Quản lý danh mục\n" +
                "- Quản lý sản phẩm\n" +
                "- Nhập kho\n" +
                "- Xuất kho\n" +
                "- Tồn kho\n" +
                "- Quản lý người dùng\n" +
                "- Xuất Excel\n" +
                "Nếu người dùng hỏi ngoài phạm vi hệ thống, hãy lịch sự nói rằng bạn chỉ hỗ trợ nghiệp vụ quản lý kho.";
    }
}