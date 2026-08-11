package inventory.controller;

import inventory.model.AiChatResponse;
import inventory.model.AlRequests;
import inventory.service.AiChatService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {
   @Autowired
   private AiChatService aiChatService;

    @PostMapping("/chat")
    public ResponseEntity<?> chat(@Valid @RequestBody AlRequests request) {
        String answer = aiChatService.ask(request.getMessage());
        return ResponseEntity.ok(new AiChatResponse(answer));
    }
}