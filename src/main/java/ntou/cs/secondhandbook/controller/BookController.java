package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.BookForm;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.service.BookService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/books")
public class BookController {

    @Autowired
    private BookService bookService;

    @Autowired
    private CurrentUser currentUser;

    // US03：GET /api/books?keyword=資料&subject=資料結構&conditionGrade=良好&sort=price（參數都可省略）
    // sort：price 價格低到高（預設）、newest 最新刊登、condition 書況由新到舊
    @GetMapping
    public List<Book> getBooks(@RequestParam(value = "keyword", required = false) String keyword,
                               @RequestParam(value = "subject", required = false) String subject,
                               @RequestParam(value = "conditionGrade", required = false) String conditionGrade,
                               @RequestParam(value = "sort", required = false) String sort) {
        List<Book> books = bookService.findBooks(keyword, subject, conditionGrade, sort);
        books.forEach(this::hideContactFromGuest);
        return books;
    }

    // 我的刊登（T06）：GET /api/books/mine，要登入（SecurityConfig），回自己所有狀態的書和退回原因
    @GetMapping("/mine")
    public List<Book> getMyBooks() {
        return bookService.findMyBooks(currentUser.get());
    }

    // T29 熱門推薦：GET /api/books/popular，不用登入，最多 4 本，熱門的在前；沒有符合的書回空陣列
    @GetMapping("/popular")
    public List<Book> getPopularBooks() {
        List<Book> books = bookService.findPopularBooks();
        books.forEach(this::hideContactFromGuest);
        return books;
    }

    // 待審核、已退回、已下架的書只有賣家本人和管理員看得到，其他人回 404（T06）
    @GetMapping("/{id}")
    public ResponseEntity<Book> getBookById(@PathVariable String id) {
        Book book = bookService.getBookById(id, currentUser.getOrNull());
        hideContactFromGuest(book);
        return ResponseEntity.ok(book);
    }

    // US09：GET /api/books/{id}/similar，其他賣家正在賣的同一本書（書名、作者、版次都相同），便宜的在前
    @GetMapping("/{id}/similar")
    public List<Book> getSimilarBooks(@PathVariable String id) {
        List<Book> books = bookService.findSimilarBooks(id, currentUser.getOrNull());
        books.forEach(this::hideContactFromGuest);
        return books;
    }

    // US02：POST /api/books，用 multipart/form-data 送出表單與照片，欄位對應 BookForm。要登入，賣家就是登入者
    @PostMapping
    public ResponseEntity<Book> addBook(@ModelAttribute BookForm form) throws IOException {
        Book newBook = bookService.addBook(form, currentUser.get());
        return ResponseEntity.status(HttpStatus.CREATED).body(newBook);
    }

    // FR-BK-06：PUT /api/books/{id}，欄位和刊登相同，照片沒選就沿用原本的。只有賣家本人（其他人 403），改完回「待審核」
    @PutMapping("/{id}")
    public Book updateBook(@PathVariable String id, @ModelAttribute BookForm form) throws IOException {
        return bookService.updateBook(id, form, currentUser.get());
    }

    // US10：POST /api/books/{id}/delist，上架中 → 已下架。只有賣家本人（其他人 403）
    @PostMapping("/{id}/delist")
    public Book delistBook(@PathVariable String id) {
        return bookService.delistBook(id, currentUser.get());
    }

    // 賣家的聯絡方式只給登入的人看（2026-12-22 Michael 決定，T13）。只改這次的回應，不會寫回資料庫
    private void hideContactFromGuest(Book book) {
        LoginUser viewer = currentUser.getOrNull();
        if (viewer == null) {
            book.setSellerContact(null);
        }
    }
}
