package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends MongoRepository<User, String> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    // 統計用（T29）：role 是 null 的一般使用者也算「不是」這個角色
    long countByRoleNot(String role);

    // ===== US08 停用帳號 =====

    boolean existsByIdAndDisabledTrue(String id);

    List<User> findByDisabledTrue();

    // 條件更新：不是管理員、而且還沒停用才改，回傳改到幾筆
    @Query("{ '_id': ?0, 'role': { '$ne': 'ADMIN' }, 'disabled': { '$ne': true } }")
    @Update("{ '$set': { 'disabled': true, 'disabledReason': ?1, 'disabledAt': ?2 } }")
    long disableIf(String id, String reason, LocalDateTime disabledAt);

    @Query("{ '_id': ?0, 'disabled': true }")
    @Update("{ '$set': { 'disabled': false }, '$unset': { 'disabledReason': '', 'disabledAt': '' } }")
    long enableIf(String id);
}
