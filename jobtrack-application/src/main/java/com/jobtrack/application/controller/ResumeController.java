package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.vo.ResumeListVO;
import com.jobtrack.application.pojo.dto.ResumeUpdateDTO;
import com.jobtrack.application.pojo.vo.ResumeVO;
import com.jobtrack.application.pojo.po.Resume;
import com.jobtrack.application.service.ResumeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 简历库：文件上传、加密存储与在线预览。
 */
@Tag(name = "简历库", description = """
        简历文件的归档与管理：上传、列表与搜索、改名与打标签、置顶、删除、在线预览与下载。

        文件先用 AES-256-GCM 加密（密钥由 app.storage.secret 派生，存储格式为 12 字节 IV + 密文），
        再以 application/octet-stream 写入 S3 兼容对象存储，未配置对象存储时落到本地 data 目录；
        数据库只保存元信息，因此响应中不会出现文件内容。

        支持 pdf / docx / pptx / html / png / jpg / jpeg / md，单文件上限由
        app.storage.max-file-size-mb（默认 50 MB）决定。受授权码 resumes 数据范围约束。""")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class ResumeController {

    private final ResumeService resumeService;

    @Operation(summary = "查询简历列表", operationId = "listResumes", description = """
            返回当前工作区的简历元信息列表（名称、原始文件名、类型、大小、标签、是否置顶、上传时间），
            置顶优先、其余按上传时间倒序。search 同时模糊匹配名称与标签。列表结果走缓存，简历变更后失效。""")
    @GetMapping("/resumes")
    public Result<ResumeListVO> list(
            @Parameter(description = "关键字：匹配简历名称或标签")
            @RequestParam(required = false) String search) {
        return Result.success(resumeService.list(search));
    }

    @Operation(summary = "上传简历", operationId = "uploadResume", description = """
            以 multipart/form-data 上传一份简历。name 必填（≤255 字符，留空返回 400），
            tags 为逗号分隔的标签串；文件不能为空、不能超过配置的体积上限，
            扩展名必须在支持列表内，否则返回 400 并给出具体的类型或体积提示。
            数据库写入失败时会自动清理刚上传的孤儿文件。""")
    @PostMapping("/resumes")
    public Result<ResumeVO> upload(
            @Parameter(description = "简历名称，必填，最长 255 字符", example = "2027 秋招 · 后端通用版")
            @RequestParam(required = false) String name,
            @Parameter(description = "标签，逗号分隔，例如「后端,可实习半年」", example = "后端,可实习半年")
            @RequestParam(required = false) String tags,
            @Parameter(description = "简历文件：pdf / docx / pptx / html / png / jpg / jpeg / md",
                    required = true)
            @RequestParam("file") MultipartFile file) {
        return Result.success(resumeService.create(name, tags, file));
    }

    @Operation(summary = "查询简历详情", operationId = "getResume", description = """
            读取单份简历的元信息（不含文件内容），用于预览弹窗与编辑抽屉；不存在返回 404。""")
    @GetMapping("/resume/{id}")
    public Result<ResumeVO> get(
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String id) {
        return Result.success(resumeService.get(id));
    }

    @Operation(summary = "修改简历信息", operationId = "updateResume", description = """
            修改简历名称、标签与置顶状态（文件本身不可替换，需重新上传）。
            名称会做长度与非空校验，标签会被去空白、去重后规范化存储。""")
    @PutMapping("/resume/{id}")
    public Result<ResumeVO> update(
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody ResumeUpdateDTO request) {
        return Result.success(resumeService.update(id, request));
    }

    @Operation(summary = "删除简历", operationId = "deleteResume", description = """
            删除简历元信息并移除加密文件对象，操作不可恢复；投递记录中对该简历的引用不受影响。""")
    @DeleteMapping("/resume/{id}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String id) {
        resumeService.delete(id);
        return Result.success(Map.of("deleted", 1));
    }

    @Operation(summary = "预览或下载简历文件", operationId = "downloadResumeFile", description = """
            服务端解密后直接返回文件二进制流（不包裹统一响应结构）。

            download=0（默认）时 PDF / 图片等保持 inline 供前端 blob 预览；
            download=1 强制下载。HTML 等可执行内容一律降级为 attachment，
            并附加 nosniff、Content-Security-Policy: default-src 'none'; sandbox 与
            X-Frame-Options: DENY，且 Cache-Control: no-store，避免同源直接打开时执行脚本。
            文件名以 UTF-8 编码放在 Content-Disposition 的 filename* 中。""")
    @ApiResponse(responseCode = "200", description = "简历文件二进制流")
    @GetMapping("/resume/{id}/file")
    public void download(
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "是否强制下载：0 预览（默认）/ 1 下载", example = "0")
            @RequestParam(defaultValue = "0") String download,
            HttpServletResponse response) throws IOException {
        Resume resume = resumeService.entity(id);
        byte[] content = resumeService.readFile(resume);
        String storedType = resumeService.contentType(resume);
        // HTML 等可执行内容强制下载，避免同源直接打开时执行脚本；
        // 其余格式保持 inline，前端仍通过 blob 独立预览。
        boolean executable = storedType.toLowerCase().startsWith("text/html");
        String mode = ("1".equals(download) || executable) ? "attachment" : "inline";

        response.setContentType(storedType);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                contentDisposition(mode, resume.getFileName()));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        // 禁止浏览器猜测内容类型，并对直接打开的文件响应启用沙箱。
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
        response.setHeader("X-Frame-Options", "DENY");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    private String contentDisposition(String mode, String fileName) {
        String ascii = fileName.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        if (ascii.isBlank()) {
            ascii = "resume";
        }
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return mode + "; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }
}
