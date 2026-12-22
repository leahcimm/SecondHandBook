package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.exception.ForbiddenOperationException;
import ntou.cs.secondhandbook.exception.InvalidOrderException;
import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.Review;
import ntou.cs.secondhandbook.model.ReviewForm;
import ntou.cs.secondhandbook.model.SellerRating;
import ntou.cs.secondhandbook.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

// 評價（T23）：書況是賣家自己填的，買家收到書後的評價讓其他人判斷賣家可不可信
@Service
public class ReviewService {

    static final String ALREADY_REVIEWED_MESSAGE = "這筆訂單已經評價過了，送出後不能修改";

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderService orderService;

    @Autowired
    private BookService bookService;

    // 買家評價已完成的訂單。訂單不存在回 404，不是這筆訂單的買家回 403
    public Order review(LoginUser user, String orderId, ReviewForm form) {
        Order order = orderService.getOrder(user, orderId);
        if (user.id().equals(order.getSellerId())) {
            throw new ForbiddenOperationException("賣家不能評價自己，只有買家可以評價");
        }
        if (!Order.STATUS_COMPLETED.equals(order.getStatus())) {
            throw new InvalidOrderException("只有「已完成」的訂單可以評價");
        }
        if (order.getReview() != null) {
            throw new InvalidOrderException(ALREADY_REVIEWED_MESSAGE);
        }
        Review review = toReview(form);
        // 條件更新：還沒有評價才寫入，連按兩次或兩個分頁同時送出也只有一次成功
        if (orderRepository.addReviewIf(orderId, Order.STATUS_COMPLETED, review.rating(),
                review.conditionMatched(), review.comment(), review.createdAt()) == 0) {
            throw new InvalidOrderException(ALREADY_REVIEWED_MESSAGE);
        }
        order.setReview(review);
        return order;
    }

    private static Review toReview(ReviewForm form) {
        Integer rating = form.rating();
        if (rating == null || rating < Review.MIN_RATING || rating > Review.MAX_RATING) {
            throw new InvalidOrderException("請選擇 1～5 分");
        }
        if (form.conditionMatched() == null) {
            throw new InvalidOrderException("請選擇書況是否與描述相符");
        }
        String comment = form.comment() == null ? "" : form.comment().strip();
        if (comment.length() > Review.MAX_COMMENT_LENGTH) {
            throw new InvalidOrderException("留言不可超過 " + Review.MAX_COMMENT_LENGTH + " 字");
        }
        return new Review(rating, form.conditionMatched(), comment.isEmpty() ? null : comment, LocalDateTime.now());
    }

    // 這本書的賣家的評價統計。看不到這本書的人也查不到（404）。viewer 是 null 代表沒登入
    public SellerRating sellerRatingOfBook(String bookId, LoginUser viewer) {
        Book book = bookService.getBookById(bookId, viewer);
        // 很舊的書可能沒有賣家編號
        List<Review> reviews = book.getSellerId() == null ? List.of()
                : orderRepository.findReviewedBySellerId(book.getSellerId()).stream().map(Order::getReview).toList();
        if (reviews.isEmpty()) {
            return new SellerRating(0, null, null);
        }
        double average = reviews.stream().mapToInt(Review::rating).average().orElseThrow();
        long matched = reviews.stream().filter(Review::conditionMatched).count();
        return new SellerRating(reviews.size(), Math.round(average * 10) / 10.0,
                (int) Math.round(matched * 100.0 / reviews.size()));
    }
}
