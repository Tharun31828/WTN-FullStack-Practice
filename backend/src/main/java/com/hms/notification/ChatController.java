package com.hms.notification;

import com.hms.notification.ChatService.ConversationDto;
import com.hms.notification.ChatService.MessageDto;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    @GetMapping("/conversations")
    public List<ConversationDto> listConversations() {
        return chatService.listMyConversations();
    }

    @PostMapping("/conversations")
    public ConversationDto startConversation(@Valid @RequestBody StartConversationRequest req) {
        return chatService.startOrGetConversation(req.targetUserId(), req.subject());
    }

    @GetMapping("/conversations/{id}/messages")
    public List<MessageDto> messages(@PathVariable String id) {
        return chatService.getMessages(id);
    }

    @PostMapping("/conversations/{id}/messages")
    public MessageDto sendRest(@PathVariable String id, @Valid @RequestBody SendMessageRequest req) {
        return chatService.sendMessage(id, req.body(), SecurityUtils.currentUser());
    }

    // STOMP real-time WebSocket endpoint: /app/chat/{conversationId}
    @MessageMapping("/chat/{conversationId}")
    public void sendWs(@DestinationVariable String conversationId,
                       SendMessageRequest req,
                       Principal principal) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof UserPrincipal up) {
            chatService.sendMessage(conversationId, req.body(), up);
        }
    }

    public record StartConversationRequest(@NotBlank String targetUserId, String subject) {}
    public record SendMessageRequest(@NotBlank String body) {}
}
