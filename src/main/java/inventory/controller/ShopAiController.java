package inventory.controller;

import inventory.model.AiChatResponse;
import inventory.model.AlRequests;
import inventory.model.ApiResponse;
import inventory.service.ShopAiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/shop/ai")
public class ShopAiController {
    private final ShopAiService shopAiService;

    public ShopAiController(ShopAiService shopAiService) {
        this.shopAiService = shopAiService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AiChatResponse>> chat(@Valid @RequestBody AlRequests request) {
        String answer = shopAiService.askShoppingAdvisor(request.getMessage());
        return ResponseEntity.ok(ApiResponse.ok(new AiChatResponse(answer)));
    }
}
