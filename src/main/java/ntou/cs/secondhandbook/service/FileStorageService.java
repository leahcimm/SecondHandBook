package ntou.cs.secondhandbook.service;

import com.mongodb.client.gridfs.model.GridFSFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// 書籍照片的存放（T13）：新照片存在 MongoDB 的 GridFS（fs.files、fs.chunks），
// 因為上線的免費主機重啟會清掉硬碟上的檔案。T13 以前的照片還在本機 upload/，讀取時資料庫沒有就找那裡。
@Service
public class FileStorageService {

    // 接受的照片格式和副檔名，BookService 也用這份檢查
    static final Map<String, String> IMAGE_EXTENSIONS =
            Map.of("image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp");

    public record StoredFile(Resource resource, MediaType contentType) {
    }

    @Value("${upload.path}")
    private String uploadPath;

    @Autowired
    private GridFsTemplate gridFs;

    // 檔名用亂數加副檔名，不用原本的檔名：避免重複，也避免 #、? 這類字元讓網址壞掉
    public String storeFile(MultipartFile file) throws IOException {
        String fileName = UUID.randomUUID() + IMAGE_EXTENSIONS.getOrDefault(file.getContentType(), "");
        try (InputStream in = file.getInputStream()) {
            gridFs.store(in, fileName, file.getContentType());
        }
        return fileName;
    }

    public Optional<StoredFile> loadFile(String fileName) {
        GridFSFile file = gridFs.findOne(byName(fileName));
        if (file != null) {
            Resource resource = gridFs.getResource(file);
            return Optional.of(new StoredFile(resource, contentType(fileName)));
        }
        return loadLocalFile(fileName);
    }

    // 只刪資料庫裡的照片；本機的舊照片不動
    public void deleteFile(String fileName) {
        gridFs.delete(byName(fileName));
    }

    private Optional<StoredFile> loadLocalFile(String fileName) {
        Path uploadDir = Paths.get(uploadPath).toAbsolutePath().normalize();
        Path path = uploadDir.resolve(fileName).normalize();
        // 檔名帶 ../ 時不能讀到 upload/ 以外的檔案
        if (!uploadDir.equals(path.getParent()) || !Files.isRegularFile(path)) {
            return Optional.empty();
        }
        return Optional.of(new StoredFile(new FileSystemResource(path), contentType(fileName)));
    }

    private static MediaType contentType(String fileName) {
        return MediaTypeFactory.getMediaType(fileName).orElse(MediaType.APPLICATION_OCTET_STREAM);
    }

    private static Query byName(String fileName) {
        return Query.query(Criteria.where("filename").is(fileName));
    }
}
