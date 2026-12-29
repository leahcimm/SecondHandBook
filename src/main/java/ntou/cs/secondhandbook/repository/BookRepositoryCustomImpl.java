package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.Book;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

// Spring Data 依類別名稱（介面名稱加 Impl）自動接到 BookRepository
class BookRepositoryCustomImpl implements BookRepositoryCustom {

    private final MongoTemplate mongo;

    BookRepositoryCustomImpl(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public Book updateContentIf(Book book, String expected) {
        Query query = Query.query(Criteria.where("id").is(book.getId()).and("status").is(expected));
        // 只寫賣家能改的欄位和審核結果；賣家、刊登時間不動
        Update update = new Update()
                .set("title", book.getTitle())
                .set("author", book.getAuthor())
                .set("edition", book.getEdition())
                .set("subject", book.getSubject())
                .set("conditionGrade", book.getConditionGrade())
                .set("condition", book.getCondition())
                .set("price", book.getPrice())
                .set("shippable", book.isShippable())
                .set("shippingFee", book.getShippingFee())
                .set("imageUrl", book.getImageUrl())
                .set("status", book.getStatus())
                .set("rejectReason", book.getRejectReason())
                .set("reviewedAt", book.getReviewedAt())
                .inc("version", 1); // 舊書沒有這個欄位，加完就是 1
        return mongo.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), Book.class);
    }
}
