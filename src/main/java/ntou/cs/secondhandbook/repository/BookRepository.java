package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.Book;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BookRepository extends MongoRepository<Book, String>, BookRepositoryCustom {

    // Spring Data 會依方法名稱自動產生查詢，不用自己寫 SQL / Mongo 語法
    // 排序與書況篩選在 BookService 處理（書況要照等級順序排，資料庫只會照字排）
    // 列表只顯示某個狀態的書（T06：只顯示「上架中」），所以每個查詢都帶狀態
    List<Book> findByStatus(String status);

    // 統計用（T29）
    long countByStatus(String status);

    List<Book> findByStatusAndTitleContainingIgnoreCase(String status, String keyword);

    List<Book> findByStatusAndSubject(String status, String subject);

    List<Book> findByStatusAndTitleContainingIgnoreCaseAndSubject(String status, String keyword, String subject);

    // 我的刊登（T06）：賣家自己所有狀態的書
    List<Book> findBySellerId(String sellerId);

    // 條件更新（T14）：資料庫裡的狀態還是 expected 才改成 next，檢查和寫入是同一個動作，中間不會被插隊。
    // 回傳改到幾筆：1 是成功，0 代表狀態已經被別人改掉。只動 status，不會蓋掉其他欄位
    @Query("{ '_id': ?0, 'status': ?1 }")
    @Update("{ '$set': { 'status': ?2 } }")
    long changeStatusIf(String id, String expected, String next);

    // 管理員核准或退回用（US07）：同時寫上退回原因（核准時是 null）和審核時間
    @Query("{ '_id': ?0, 'status': ?1 }")
    @Update("{ '$set': { 'status': ?2, 'rejectReason': ?3, 'reviewedAt': ?4 } }")
    long reviewIf(String id, String expected, String next, String rejectReason, LocalDateTime reviewedAt);
}
