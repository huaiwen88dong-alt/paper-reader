package com.paperreader.paper.service;
import com.paperreader.auth.service.AuthService;
import com.paperreader.paper.mapper.PaperMapper;
import com.paperreader.paper.entity.Paper;
import com.paperreader.paper.dto.response.PaperResponse;
import com.paperreader.common.exception.BusinessException;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
@Service
public class PaperService {
    private static final long MAX_BYTES=20L*1024*1024;
    private final PaperMapper papers;
    private final AuthService auth;
    private final Path root;
    public PaperService(PaperMapper papers, AuthService auth, @Value("${app.storage.paper-dir}") String directory) {
        this.papers=papers; this.auth=auth; this.root=Path.of(directory).toAbsolutePath().normalize();
    }
    public PaperResponse upload(String userId, MultipartFile file, String title, String authors, String abstractText, String keywords) {
        auth.currentUser(userId);
        if (title == null || title.isBlank() || title.length()>300 || tooLong(authors,500)
                || tooLong(abstractText,10000) || tooLong(keywords,500)) throw error(400,40001,"论文信息不合法");
        if (file == null || file.isEmpty()) throw error(400,40001,"请选择PDF文件");
        if (file.getSize()>MAX_BYTES) throw error(413,41301,"文件超过20 MiB");
        String name=file.getOriginalFilename();
        if (name == null) throw error(415,41501,"仅支持PDF文件");
        name=name.replace('\\','/'); name=name.substring(name.lastIndexOf('/')+1);
        if (name.length()>255 || !name.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || !"application/pdf".equalsIgnoreCase(file.getContentType())) throw error(415,41501,"仅支持PDF文件");
        String key=UUID.randomUUID()+".pdf";
        Path temp=null, destination=root.resolve(key);
        boolean saved=false;
        try {
            Files.createDirectories(root);
            temp=Files.createTempFile(root,"upload-",".tmp");
            long size=0;
            try (InputStream in=file.getInputStream(); OutputStream out=Files.newOutputStream(temp)) {
                byte[] buffer=new byte[8192]; int count;
                while ((count=in.read(buffer))!=-1) {
                    size+=count;
                    if (size>MAX_BYTES) throw error(413,41301,"文件超过20 MiB");
                    out.write(buffer,0,count);
                }
            }
            try (InputStream in=Files.newInputStream(temp)) {
                if (!Arrays.equals(in.readNBytes(5),new byte[]{37,80,68,70,45})) throw error(415,41501,"PDF文件签名不合法");
            }
            Files.move(temp,destination);
            var now=LocalDateTime.now(ZoneOffset.UTC);
            papers.insert(new Paper(null,Long.valueOf(userId),title,authors,abstractText,keywords,name,key,size,
                    null,"PENDING",null,"PENDING",null,1,now,now));
            saved=true;
            return PaperResponse.from(papers.findSaved(key,Long.valueOf(userId)));
        } catch (IOException ex) {
            throw error(500,50001,"文件保存失败");
        } finally {
            cleanup(temp);
            if (!saved) cleanup(destination);
        }
    }
    private boolean tooLong(String value,int max) { return value != null && value.length()>max; }
    private void cleanup(Path path) {
        if (path == null) return;
        try { Files.deleteIfExists(path); }
        catch (IOException ex) { org.slf4j.LoggerFactory.getLogger(PaperService.class).error("uploadCleanupFailed key={}",path.getFileName()); }
    }
    private BusinessException error(int http,int code,String message) {
        return new BusinessException(HttpStatus.valueOf(http),code,message);
    }
}
