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
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<PaperProcessing> processing;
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
                byte[] header=in.readNBytes(32);
                int start=0;
                while(start<header.length && (header[start]==32 || header[start]==9 || header[start]==10 || header[start]==13))start++;
                if(start+5>header.length || !Arrays.equals(Arrays.copyOfRange(header,start,start+5),new byte[]{37,80,68,70,45}))
                    throw error(415,41501,"PDF文件签名不合法");
            }
            Files.move(temp,destination);
            var now=LocalDateTime.now(ZoneOffset.UTC);
            papers.insert(new Paper(null,Long.valueOf(userId),title,authors,abstractText,keywords,name,key,size,
                    null,"PENDING",null,"PENDING",null,1,now,now));
            saved=true;
            Paper stored=papers.findSaved(key,Long.valueOf(userId));
            PaperProcessing worker=processing==null?null:processing.getIfAvailable();
            if(worker!=null) {
                try { worker.enqueue(stored.id(),stored.indexVersion(),true); }
                catch(RuntimeException failure) { papers.failSubmission(stored.id(),stored.indexVersion(),true); }
            }
            return PaperResponse.from(papers.findSaved(key,Long.valueOf(userId)));
        } catch (IOException ex) {
            throw error(500,50001,"文件保存失败");
        } finally {
            cleanup(temp);
            if (!saved) cleanup(destination);
        }
    }
    public com.paperreader.common.page.PageResult<PaperResponse> list(String userId,String q,String scope,int page,int pageSize) {
        auth.currentUser(userId);
        if (page<1 || pageSize<1 || pageSize>100 || !("all".equals(scope)||"owned".equals(scope)))
            throw error(400,40001,"分页或查询范围不合法");
        String search=q == null || q.isBlank() ? null : "%"+q.trim()+"%";
        long uid=Long.parseLong(userId);
        var items=papers.listAccessible(uid,scope,search,((long)page-1)*pageSize,pageSize)
                .stream().map(PaperResponse::from).toList();
        return new com.paperreader.common.page.PageResult<>(items,page,pageSize,papers.countAccessible(uid,scope,search));
    }
    public PaperResponse detail(String userId,String paperId) {
        return PaperResponse.from(accessible(userId,paperId));
    }
    public com.paperreader.paper.dto.response.PaperStatusResponse status(String userId,String paperId) {
        return com.paperreader.paper.dto.response.PaperStatusResponse.from(accessible(userId,paperId));
    }
    public PaperResponse update(String userId,String paperId,com.paperreader.paper.dto.request.UpdatePaperRequest body) {
        Paper paper=accessible(userId,paperId);
        long uid=Long.parseLong(userId);
        if (!paper.ownerId().equals(uid)) throw error(403,40301,"仅上传者可修改论文信息");
        // 同时在服务层约束，避免内部调用绕过 Controller 校验。
        if (body == null || (body.title()!=null && (body.title().isBlank() || body.title().length()>300))
                || tooLong(body.authors(),500) || tooLong(body.abstractText(),10000) || tooLong(body.keywords(),500))
            throw error(400,40001,"论文信息不合法");
        if (body.title()==null && body.authors()==null && body.abstractText()==null && body.keywords()==null)
            return PaperResponse.from(paper);
        papers.updateMetadata(paper.id(),uid,body,LocalDateTime.now(ZoneOffset.UTC));
        return detail(userId,paperId);
    }
    public record PdfFile(org.springframework.core.io.Resource resource,String filename,long size) {}
    public PdfFile file(String userId,String paperId) {
        Paper paper=accessible(userId,paperId);
        try {
            Path candidate=root.resolve(paper.storageKey()).normalize();
            if (!candidate.startsWith(root) || candidate.equals(root)) throw error(404,40401,"文件不存在");
            Path realRoot=root.toRealPath(), real=candidate.toRealPath();
            if (!real.startsWith(realRoot) || !Files.isRegularFile(real) || !Files.isReadable(real))
                throw error(404,40401,"文件不存在");
            return new PdfFile(new org.springframework.core.io.FileSystemResource(real),paper.originalFilename(),Files.size(real));
        } catch (IOException | InvalidPathException ex) { throw error(404,40401,"文件不存在"); }
    }
    Paper accessible(String userId,String paperId) {
        auth.currentUser(userId);
        long id;
        try { id=Long.parseLong(paperId); if (id<=0) throw new NumberFormatException(); }
        catch (NumberFormatException ex) { throw error(400,40001,"论文ID不合法"); }
        Paper paper=papers.findAccessible(id,Long.valueOf(userId));
        if (paper == null || deleting.contains(id)) throw error(404,40401,"论文不存在");
        return paper;
    }
    // 与删除前的 FOR UPDATE 互斥；调用方在同一短事务中完成授权检查和写入。
    public PaperResponse forRecord(long userId, long paperId) {
        Paper paper = papers.lockAccessible(paperId, userId);
        if (paper == null || deleting.contains(paperId)) throw error(404,40401,"论文不存在");
        return PaperResponse.from(paper);
    }

    // V1 单实例，删除期间阻止新的论文访问和重试。
    private final Set<Long> deleting = java.util.concurrent.ConcurrentHashMap.newKeySet();

    boolean beginDelete(long id) { return deleting.add(id); }
    void endDelete(long id) { deleting.remove(id); }

    Path storedPath(Paper paper) {
        String key = paper.storageKey();
        if (key == null || !key.matches("[a-zA-Z0-9_-]+[.]pdf"))
            throw error(500,50001,"论文存储信息异常");
        Path path = root.resolve(key);
        if (Files.isSymbolicLink(path) || Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
            throw error(500,50001,"论文存储信息异常");
        return path;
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
