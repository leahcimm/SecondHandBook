package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.Statistics;
import ntou.cs.secondhandbook.model.StatusCount;
import ntou.cs.secondhandbook.model.User;
import ntou.cs.secondhandbook.repository.BookRepository;
import ntou.cs.secondhandbook.repository.OrderRepository;
import ntou.cs.secondhandbook.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

// 管理後台的統計（T29）。每次打開時直接計算，不另外存
@Service
public class StatisticsService {

    private static final List<String> BOOK_STATUSES = List.of(
            Book.STATUS_PENDING, Book.STATUS_ON_SALE, Book.STATUS_RESERVED,
            Book.STATUS_SOLD, Book.STATUS_REJECTED, Book.STATUS_DELISTED);

    private static final List<String> ORDER_STATUSES = List.of(
            Order.STATUS_WAITING_SELLER, Order.STATUS_TO_DELIVER, Order.STATUS_COMPLETED,
            Order.STATUS_REJECTED, Order.STATUS_CANCELLED);

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    public Statistics getStatistics() {
        List<StatusCount> books = BOOK_STATUSES.stream()
                .map(status -> new StatusCount(status, bookRepository.countByStatus(status)))
                .toList();
        List<StatusCount> orders = ORDER_STATUSES.stream()
                .map(status -> new StatusCount(status, orderRepository.countByStatus(status)))
                .toList();
        List<Order> completed = orderRepository.findAmountsByStatus(Order.STATUS_COMPLETED);
        long amount = completed.stream().mapToLong(Order::getTotalAmount).sum();
        return new Statistics(books, orders, completed.size(), amount,
                userRepository.countByRoleNot(User.ROLE_ADMIN));
    }
}
