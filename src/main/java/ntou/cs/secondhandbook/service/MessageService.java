package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.exception.InvalidMessageException;
import ntou.cs.secondhandbook.model.Conversation;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Message;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.UnreadCount;
import ntou.cs.secondhandbook.repository.MessageRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

// US06 買賣雙方訊息（FR-MS-01）。訊息綁定訂單，只有該訂單的買家和賣家能看、能傳。
// 每個方法都先呼叫 orderService.getOrder：訂單不存在回 404，不是買賣雙方回 403。
@Service
public class MessageService {

    // 訂單還在進行才能傳新訊息；已完成、已拒絕、已取消只能看舊訊息
    private static final Set<String> SENDABLE_ORDER_STATUSES =
            Set.of(Order.STATUS_WAITING_SELLER, Order.STATUS_TO_DELIVER);

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private OrderService orderService;

    public Conversation getConversation(LoginUser user, String orderId) {
        Order order = orderService.getOrder(user, orderId);
        return new Conversation(order.getStatus(), canSend(order),
                messageRepository.findByOrderIdOrderByCreatedAtAscIdAsc(orderId));
    }

    public Message send(LoginUser user, String orderId, String content) {
        Order order = orderService.getOrder(user, orderId);
        String text = content == null ? "" : content.strip();
        if (text.isEmpty()) {
            throw new InvalidMessageException("內容不可為空白");
        }
        if (text.length() > Message.MAX_LENGTH) {
            throw new InvalidMessageException("訊息不可超過 " + Message.MAX_LENGTH + " 字");
        }
        if (!canSend(order)) {
            throw new InvalidMessageException("訂單" + order.getStatus() + "，不能再傳訊息");
        }

        Message message = new Message();
        message.setOrderId(orderId);
        message.setSenderId(user.id());
        message.setSenderName(user.name());
        message.setReceiverId(user.id().equals(order.getBuyerId()) ? order.getSellerId() : order.getBuyerId());
        message.setContent(text);
        message.setCreatedAt(LocalDateTime.now());
        return messageRepository.save(message);
    }

    // 把別人傳給我的這幾則標成已讀，回傳更新後的未讀數
    public UnreadCount markRead(LoginUser user, String orderId, List<String> messageIds) {
        orderService.getOrder(user, orderId);
        List<String> ids = messageIds == null ? List.of() : messageIds.stream().filter(Objects::nonNull).toList();
        if (!ids.isEmpty()) {
            messageRepository.markRead(ids, orderId, user.id());
        }
        return countUnread(user);
    }

    public UnreadCount countUnread(LoginUser user) {
        Map<String, Long> orders = messageRepository.findByReceiverIdAndReadFalse(user.id()).stream()
                .collect(Collectors.groupingBy(Message::getOrderId, Collectors.counting()));
        return new UnreadCount(orders.values().stream().mapToLong(Long::longValue).sum(), orders);
    }

    private static boolean canSend(Order order) {
        return SENDABLE_ORDER_STATUSES.contains(order.getStatus());
    }
}
