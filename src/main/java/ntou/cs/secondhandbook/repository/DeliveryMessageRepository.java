package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.DeliveryMessage;
import ntou.cs.secondhandbook.model.DeliveryMessage.RefType;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface DeliveryMessageRepository extends MongoRepository<DeliveryMessage, String> {

    List<DeliveryMessage> findByRefTypeAndRefIdOrderByCreatedAtAsc(RefType refType, String refId);

    long countByReceiverIdAndReadFalse(String receiverId);

    List<DeliveryMessage> findByRefTypeAndRefIdAndReceiverIdAndReadFalse(
            RefType refType, String refId, String receiverId
    );
}