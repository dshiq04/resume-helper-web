package com.jobtrack.application.service.impl;

import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.vo.ImportResultVO;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationImportServiceImplTest {

    private final ApplicationImportServiceImpl service =
            new ApplicationImportServiceImpl(null, null);

    @Test
    void templateCanBeImportedAsIs() {
        byte[] template = service.template();
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume-trail-import-template.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", template);

        ImportResultVO result = service.importFile(file);

        // 模板没有数据行，能通过文件校验与解析即视为成功。
        assertEquals(0, result.getTotal());
        assertEquals(0, result.getImported());
    }

    @Test
    void exportedWorkbookCanBeImportedBack() {
        ApplicationRecord record = new ApplicationRecord();
        record.setApplyYear(2026);
        record.setCategory("spring");
        record.setCompanyName("示例公司");
        record.setLink("https://example.com/job");
        record.setAppliedAt(LocalDateTime.of(2026, 12, 13, 10, 30));

        ApplicationRecordMapper recordMapper = mock(ApplicationRecordMapper.class);
        when(recordMapper.selectList(any())).thenReturn(List.of(record));
        ApplicationImportServiceImpl exporter = new ApplicationImportServiceImpl(null, recordMapper);

        byte[] workbook = exporter.exportApplications(null, null, null);
        ApplicationService applicationService = mock(ApplicationService.class);
        ApplicationImportServiceImpl importer =
                new ApplicationImportServiceImpl(applicationService, null);

        MockMultipartFile file = new MockMultipartFile(
                "file", "applications.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", workbook);
        ImportResultVO result = importer.importFile(file);

        assertEquals(1, result.getImported());
        assertEquals(0, result.getSkipped());
        verify(applicationService).create(any(), isNull());
    }

    @Test
    void plainZipIsRejectedAsExcel() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.write("not an excel workbook".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        MockMultipartFile file = new MockMultipartFile(
                "file", "fake.xlsx", "application/octet-stream", output.toByteArray());

        assertThrows(BusinessException.class, () -> service.importFile(file));
    }
}
