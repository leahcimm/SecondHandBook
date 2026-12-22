package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.ReviewForm;
import ntou.cs.secondhandbook.model.SellerRating;
import ntou.cs.secondhandbook.service.ReviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

// 評價 API（T23）
@RestController
@RequestMapping("/api")
public class ReviewController {

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private CurrentUser currentUser;

    // 買家評價已完成的訂單，回傳更新後的訂單。要登入
    @PostMapping("/orders/{id}/review")
    public Order review(@PathVariable String id, @RequestBody ReviewForm form) {
        return reviewService.review(currentUser.get(), id, form);
    }

    // 書籍詳細頁用的賣家評價統計。不用登入（SecurityConfig 的 GET /api/books/**）
    @GetMapping("/books/{id}/seller-rating")
    public SellerRating getSellerRating(@PathVariable String id) {
        return reviewService.sellerRatingOfBook(id, currentUser.getOrNull());
    }
}
