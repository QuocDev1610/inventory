package inventory.controller;

import inventory.model.AiChatResponse;
import inventory.model.AlRequests;
import inventory.model.ApiResponse;
import inventory.service.AiChatService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {
    private final AiChatService aiChatService;

    public AiChatController(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AiChatResponse>> chat(@Valid @RequestBody AlRequests request) {
        String answer = aiChatService.ask(request.getMessage());
        return ResponseEntity.ok(ApiResponse.ok(new AiChatResponse(answer)));
    }
}