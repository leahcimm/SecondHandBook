package ntou.cs.secondhandbook;

import ntou.cs.secondhandbook.model.DeliveryMessage;
import ntou.cs.secondhandbook.model.DeliveryMessage.RefType;
import ntou.cs.secondhandbook.model.SendMessageRequest;
import ntou.cs.secondhandbook.repository.DeliveryMessageRepository;
import ntou.cs.secondhandbook.service.DeliveryMessageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeliveryMessageServiceTest {

    @Mock
    private DeliveryMessageRepository repository;

    @InjectMocks
    private DeliveryMessageService service;

    @Test
    void sendMessage_success() {
        SendMessageRequest req = new SendMessageRequest();
        req.setRefType(RefType.ORDER);
        req.setRefId("ORDER_001");
        req.setReceiverId("SELLER_001");
        req.setContent("  建議在圖書館門口面交  ");

        when(repository.save(any(DeliveryMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        DeliveryMessage saved = service.sendMessage("BUYER_001", req);

        assertEquals(RefType.ORDER, saved.getRefType());
        assertEquals("ORDER_001", saved.getRefId());
        assertEquals("BUYER_001", saved.getSenderId());
        assertEquals("SELLER_001", saved.getReceiverId());
        assertEquals("建議在圖書館門口面交", saved.getContent());
        assertFalse(saved.isRead());
        verify(repository, times(1)).save(any(DeliveryMessage.class));
    }

    @Test
    void sendMessage_blankContent_throwsException() {
        SendMessageRequest req = new SendMessageRequest();
        req.setRefType(RefType.ORDER);
        req.setRefId("ORDER_001");
        req.setReceiverId("SELLER_001");
        req.setContent("   ");

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> service.sendMessage("BUYER_001", req)
        );
        assertEquals("訊息內容不可為空", ex.getMessage());
        verify(repository, never()).save(any());
    }

    @Test
    void sendMessage_toSelf_throwsException() {
        SendMessageRequest req = new SendMessageRequest();
        req.setRefType(RefType.LISTING);
        req.setRefId("BOOK_001");
        req.setReceiverId("BUYER_001");
        req.setContent("測試訊息");

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> service.sendMessage("BUYER_001", req)
        );
        assertEquals("不可傳送訊息給自己", ex.getMessage());
        verify(repository, never()).save(any());
    }

    @Test
    void markConversationAsRead_marksUnreadMessages() {
        DeliveryMessage m1 = new DeliveryMessage();
        m1.setRead(false);
        DeliveryMessage m2 = new DeliveryMessage();
        m2.setRead(false);

        when(repository.findByRefTypeAndRefIdAndReceiverIdAndReadFalse(
                RefType.ORDER, "ORDER_001", "SELLER_001"))
                .thenReturn(List.of(m1, m2));

        int count = service.markConversationAsRead(RefType.ORDER, "ORDER_001", "SELLER_001");

        assertEquals(2, count);
        assertTrue(m1.isRead());
        assertTrue(m2.isRead());
        verify(repository).saveAll(List.of(m1, m2));
    }

    @Test
    void getUnreadCount_returnsRepositoryCount() {
        when(repository.countByReceiverIdAndReadFalse("SELLER_001")).thenReturn(3L);
        assertEquals(3L, service.getUnreadCount("SELLER_001"));
    }
}