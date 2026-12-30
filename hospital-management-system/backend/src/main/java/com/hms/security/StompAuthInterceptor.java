package com.hms.security;

import com.hms.notification.ChatConversationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class StompAuthInterceptor implements ChannelInterceptor {
    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final ChatConversationRepository conversationRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) return message;

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
                throw new AccessDeniedException("Missing WebSocket JWT Authorization header");
            }
            String token = authHeader.substring(7);
            if (!jwtService.isValid(token)) {
                throw new AccessDeniedException("Invalid or expired WebSocket JWT");
            }
            UserPrincipal principal = userDetailsService.loadById(jwtService.getUserId(token));
            if (!principal.isEnabled()) {
                throw new AccessDeniedException("Account is disabled");
            }
            accessor.setUser(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String dest = accessor.getDestination();
            if (dest != null && accessor.getUser() instanceof Authentication auth && auth.getPrincipal() instanceof UserPrincipal up) {
                if (dest.startsWith("/topic/notifications/")) {
                    String targetUserId = dest.substring("/topic/notifications/".length());
                    if (!up.getId().equals(targetUserId)) {
                        throw new AccessDeniedException("Cannot subscribe to another user's notifications.");
                    }
                } else if (dest.startsWith("/topic/chat/")) {
                    String convId = dest.substring("/topic/chat/".length());
                    boolean allowed = conversationRepository.findById(convId)
                            .map(c -> c.includesUser(up.getId()))
                            .orElse(false);
                    if (!allowed) {
                        throw new AccessDeniedException("Not authorized to subscribe to this chat conversation.");
                    }
                }
            }
        }
        return message;
    }
}
