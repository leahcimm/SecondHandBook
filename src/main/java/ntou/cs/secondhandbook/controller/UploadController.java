package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.service.FileStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

// 書籍照片：GET /uploads/{檔名}，不用登入。先找資料庫，再找本機 upload/ 的舊照片（T13）
@RestController
public class UploadController {

    @Autowired
    private FileStorageService fileStorageService;

    @GetMapping("/uploads/{fileName}")
    public ResponseEntity<Resource> getImage(@PathVariable String fileName) {
        return fileStorageService.loadFile(fileName)
                .map(file -> ResponseEntity.ok()
                        .contentType(file.contentType())
                        // 每張照片的檔名都不同，換照片會換網址，所以瀏覽器可以放心暫存
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                        .body(file.resource()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
