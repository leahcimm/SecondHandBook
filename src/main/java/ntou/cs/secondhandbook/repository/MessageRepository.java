package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.Message;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MessageRepository extends MongoRepository<Message, String> {

    // 一筆訂單的對話，舊的在前
    List<Message> findByOrderIdOrderByCreatedAtAscIdAsc(String orderId);

    List<Message> findByReceiverIdAndReadFalse(String receiverId);

    // 標成已讀。條件含訂單和收訊者，所以不會動到別人的訊息
    @Query("{ '_id': { '$in': ?0 }, 'orderId': ?1, 'receiverId': ?2, 'read': false }")
    @Update("{ '$set': { 'read': true } }")
    long markRead(Collection<String> ids, String orderId, String receiverId);
}
