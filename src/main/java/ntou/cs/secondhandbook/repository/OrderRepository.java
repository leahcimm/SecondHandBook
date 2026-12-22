package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.Order;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface OrderRepository extends MongoRepository<Order, String> {

    // 買家看自己送出的訂單、賣家看自己收到的訂單，新的在前
    // 用使用者編號查（T05），姓名可能重複
    List<Order> findByBuyerIdOrderByCreatedAtDesc(String buyerId);

    List<Order> findBySellerIdOrderByCreatedAtDesc(String sellerId);

    // 某個狀態、而且含有其中任一本書的訂單（查 items.bookId）。T11 接受訂單時用來找同一本書的其他訂單
    List<Order> findByStatusAndItemsBookIdIn(String status, Collection<String> bookIds);

    // 停用帳號時（US08）找這個人還在「待賣家回覆」的訂單，買的和賣的分開查
    List<Order> findByStatusAndBuyerId(String status, String buyerId);

    List<Order> findByStatusAndSellerId(String status, String sellerId);

    // 某位賣家所有已經有評價的訂單，只取評價欄位（T23，算平均分數用）
    @Query(value = "{ 'sellerId': ?0, 'review': { '$ne': null } }", fields = "{ 'review': 1 }")
    List<Order> findReviewedBySellerId(String sellerId);

    // ===== T29 統計、熱門推薦：只取計算需要的欄位，不讀出買家資料 =====

    long countByStatus(String status);

    @Query(value = "{ 'status': ?0 }", fields = "{ 'totalAmount': 1 }")
    List<Order> findAmountsByStatus(String status);

    // since 以後（含）成立、狀態不是 excludedStatus 的訂單
    @Query(value = "{ 'createdAt': { '$gte': ?0 }, 'status': { '$ne': ?1 } }", fields = "{ 'items.bookId': 1 }")
    List<Order> findOrderedBookIdsSince(LocalDateTime since, String excludedStatus);

    // ===== 條件更新（T14）：訂單狀態還是 expected 才改，回傳改到幾筆（0 代表狀態已經被別人改掉） =====

    @Query("{ '_id': ?0, 'status': ?1 }")
    @Update("{ '$set': { 'status': ?2, 'updatedAt': ?3 } }")
    long changeStatusIf(String id, String expected, String next, LocalDateTime updatedAt);

    // 接受訂單用：同時記下接受時間（T23）和每本書被保留前的狀態，取消時才能還原
    @Query("{ '_id': ?0, 'status': ?1 }")
    @Update("{ '$set': { 'status': ?2, 'items.$[].bookStatusBefore': ?3, 'acceptedAt': ?4, 'updatedAt': ?4 } }")
    long acceptIf(String id, String expected, String next, String bookStatusBefore, LocalDateTime acceptedAt);

    // 評價用（T23）：還沒有評價才寫入（review 不存在也符合 null）
    @Query("{ '_id': ?0, 'status': ?1, 'review': null }")
    @Update("{ '$set': { 'review.rating': ?2, 'review.conditionMatched': ?3, 'review.comment': ?4, 'review.createdAt': ?5 } }")
    long addReviewIf(String id, String expected, int rating, boolean conditionMatched, String comment,
                     LocalDateTime createdAt);

    // 自動拒絕用：同時寫上拒絕原因
    @Query("{ '_id': ?0, 'status': ?1 }")
    @Update("{ '$set': { 'status': ?2, 'rejectReason': ?3, 'updatedAt': ?4 } }")
    long rejectIf(String id, String expected, String next, String rejectReason, LocalDateTime updatedAt);
}
