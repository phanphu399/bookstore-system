package com.bookstore.ai.conversation;

import com.bookstore.ai.advisor.AiAdvisorResponse;
import com.bookstore.audit.AuditService;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiConversationServiceTest {

    @Mock
    private AiConversationRepository conversationRepository;

    @Mock
    private AiMessageRepository messageRepository;

    @Mock
    private AuditService auditService;

    private AiConversationService conversationService;

    @BeforeEach
    void setUp() {
        conversationService = new AiConversationService(
                conversationRepository,
                messageRepository,
                new ObjectMapper(),
                auditService
        );
    }

    @Test
    @DisplayName("User thường xoá hội thoại thành công khi sở hữu hội thoại")
    void delete_userOwnsConversation_success() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiConversation conv = new AiConversation();
        conv.setUserId(userId);

        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.of(conv));

        conversationService.delete(userId, false, convId);

        verify(conversationRepository).delete(conv);
    }

    @Test
    @DisplayName("User thường xoá hội thoại không thuộc sở hữu sẽ ném NotFoundException")
    void delete_userDoesNotOwnConversation_throwsNotFound() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();

        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> conversationService.delete(userId, false, convId))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Không tìm thấy");

        verify(conversationRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Admin có thể xoá bất kỳ cuộc hội thoại nào")
    void delete_adminCanDeleteAnyConversation() {
        UUID adminId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiConversation conv = new AiConversation();

        when(conversationRepository.findById(convId)).thenReturn(Optional.of(conv));

        conversationService.delete(adminId, true, convId);

        verify(conversationRepository).delete(conv);
    }

    @Test
    @DisplayName("clearAll xoá tất cả hội thoại của user")
    void clearAll_deletesAllUserConversations() {
        UUID userId = UUID.randomUUID();
        AiConversation conv1 = new AiConversation();
        conv1.setUserId(userId);
        AiConversation conv2 = new AiConversation();
        conv2.setUserId(userId);

        when(conversationRepository.findByUserId(userId)).thenReturn(List.of(conv1, conv2));

        conversationService.clearAll(userId);

        verify(conversationRepository).deleteAll(List.of(conv1, conv2));
    }

    private AiMessage assistantMessage(UUID conversationId) {
        AiMessage message = new AiMessage();
        message.setId(UUID.randomUUID());
        message.setConversationId(conversationId);
        message.setRole(AiMessageRole.ASSISTANT);
        return message;
    }

    @Test
    @DisplayName("setFeedback LIKE lưu feedback trên message sở hữu")
    void setFeedback_likeSavedOnOwnedAssistantMessage() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiMessage message = assistantMessage(convId);
        AiConversation conv = new AiConversation();
        conv.setUserId(userId);

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.of(conv));

        conversationService.setFeedback(userId, message.getId(), "LIKE");

        assertThat(message.getFeedback()).isEqualTo("LIKE");
        verify(messageRepository).save(message);
    }

    @Test
    @DisplayName("setFeedback trống xoá feedback trước đó")
    void setFeedback_blankClearsPreviousValue() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiMessage message = assistantMessage(convId);
        message.setFeedback("LIKE");
        AiConversation conv = new AiConversation();
        conv.setUserId(userId);

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.of(conv));

        conversationService.setFeedback(userId, message.getId(), "  ");

        assertThat(message.getFeedback()).isNull();
    }

    @Test
    @DisplayName("setFeedback từ chối message của người dùng")
    void setFeedback_rejectsUserMessage() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiMessage message = new AiMessage();
        message.setId(UUID.randomUUID());
        message.setConversationId(convId);
        message.setRole(AiMessageRole.USER);

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));

        assertThatThrownBy(() -> conversationService.setFeedback(userId, message.getId(), "LIKE"))
                .isInstanceOf(BadRequestException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("setFeedback từ chối giá trị không hợp lệ")
    void setFeedback_rejectsInvalidValue() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiMessage message = assistantMessage(convId);
        AiConversation conv = new AiConversation();
        conv.setUserId(userId);

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.of(conv));

        assertThatThrownBy(() -> conversationService.setFeedback(userId, message.getId(), "MEH"))
                .isInstanceOf(BadRequestException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("setFeedback từ chối tin nhắn không thuộc sở hữu")
    void setFeedback_rejectsForeignConversation() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiMessage message = assistantMessage(convId);

        when(messageRepository.findById(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> conversationService.setFeedback(userId, message.getId(), "LIKE"))
                .isInstanceOf(NotFoundException.class);
        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("setFeedback từ chối tin nhắn không tồn tại")
    void setFeedback_throwsWhenMessageMissing() {
        UUID userId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> conversationService.setFeedback(userId, messageId, "LIKE"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("recordAdvisorTurn lưu nội dung tệp đính kèm vào meta tin nhắn USER")
    void recordAdvisorTurn_attachmentSavedInUserMeta() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiConversation conversation = new AiConversation();
        conversation.setId(convId);
        when(conversationRepository.save(any(AiConversation.class))).thenReturn(conversation);
        AiAdvisorResponse response = new AiAdvisorResponse(
                "CHAT_OTHER", null, List.of(), "Trả lời từ tệp", false, null, null);

        conversationService.recordAdvisorTurn(userId, null, "Có gì trong file?", response, "NOVERA_TEST_TOKEN_42");

        ArgumentCaptor<AiMessage> captor = ArgumentCaptor.forClass(AiMessage.class);
        verify(messageRepository, times(2)).save(captor.capture());
        AiMessage userMessage = captor.getAllValues().get(0);
        assertThat(userMessage.getRole()).isEqualTo(AiMessageRole.USER);
        assertThat(userMessage.getMeta()).contains("NOVERA_TEST_TOKEN_42");
    }

    @Test
    @DisplayName("recentTurns đưa nội dung tệp đính kèm vào ngữ cảnh các lượt sau")
    void recentTurns_includesAttachmentText() {
        UUID userId = UUID.randomUUID();
        UUID convId = UUID.randomUUID();
        AiConversation conversation = new AiConversation();
        conversation.setId(convId);
        conversation.setUserId(userId);
        AiMessage userMessage = new AiMessage();
        userMessage.setConversationId(convId);
        userMessage.setRole(AiMessageRole.USER);
        userMessage.setContent("Có gì trong file?");
        userMessage.setMeta("{\"attachmentText\":\"NOVERA_TEST_TOKEN_42\"}");
        when(conversationRepository.findByIdAndUserId(convId, userId)).thenReturn(Optional.of(conversation));
        when(messageRepository.findByConversationIdOrderByCreatedAtAsc(convId)).thenReturn(List.of(userMessage));

        List<String> history = conversationService.recentTurns(userId, convId, 4);

        assertThat(history).hasSize(1);
        assertThat(history.get(0)).contains("NOVERA_TEST_TOKEN_42");
    }
}
