package ntou.cs.secondhandbook.repository;

import ntou.cs.secondhandbook.model.Book;

// 欄位太多、不適合寫成 @Update 字串的更新，實作在 BookRepositoryCustomImpl
public interface BookRepositoryCustom {

    // 修改書籍（FR-BK-06）：資料庫裡的狀態還是 expected 才寫入 book 的內容，並改成 book 的狀態。
    // 內容的版本在同一次更新裡加 1（T32）。
    // 回傳更新後的書，null 代表狀態已經被別人改掉（例如訂單剛被接受，書變「保留中」）
    Book updateContentIf(Book book, String expected);
}
