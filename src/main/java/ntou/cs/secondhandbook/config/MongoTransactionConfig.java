package ntou.cs.secondhandbook.config;

import com.mongodb.ReadConcern;
import com.mongodb.TransactionOptions;
import com.mongodb.WriteConcern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;

// T18：app.mongodb.transactions=true 時才啟用 Transaction，@Transactional 才會生效。
// MongoDB 的 Transaction 只能在 replica set 上用：Atlas 可以，本機單機模式不行，所以預設關閉。
@Configuration
@ConditionalOnProperty(name = "app.mongodb.transactions", havingValue = "true")
public class MongoTransactionConfig {

    @Bean
    MongoTransactionManager transactionManager(MongoDatabaseFactory factory) {
        // snapshot：整個 Transaction 讀到同一個時間點的資料；majority：寫入多數節點才算完成
        TransactionOptions options = TransactionOptions.builder()
                .readConcern(ReadConcern.SNAPSHOT)
                .writeConcern(WriteConcern.MAJORITY)
                .build();
        return new MongoTransactionManager(factory, options);
    }
}
